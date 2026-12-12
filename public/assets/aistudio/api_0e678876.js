const jwt = require('jsonwebtoken'), bcrypt = require('bcryptjs');
const { pool, bus, round2, getSettings, adjust, tx, newRefCode } = require('./db');

const SECRET = process.env.JWT_SECRET || 'change-me';
const num = v => { const n = Number(v); return Number.isFinite(n) ? round2(n) : NaN; };
const PHONE = /^[0-9+]{8,15}$/;

const sign = u => ({
  token: jwt.sign({ id: u.id, username: u.username }, SECRET, { expiresIn: '30d' }),
  user: { username: u.username, coins: Number(u.coins), balance: Number(u.coins), referralCode: u.referral_code }
});

async function userAuth(req, res, next) {
  try {
    const d = jwt.verify((req.headers.authorization || '').replace('Bearer ', ''), SECRET);
    if (!d.id) throw new Error('not a user token');
    const [[u]] = await pool.query('SELECT id,username,coins,banned,referral_code FROM users WHERE id=?', [d.id]);
    if (!u) return res.status(401).json({ error: 'No user' });
    if (u.banned) return res.status(403).json({ error: 'Account blocked' });
    req.user = u; next();
  } catch (e) { res.status(401).json({ error: 'Invalid token' }); }
}

module.exports = function (app, { io } = {}) {
  // The game app (served from another domain) calls these routes, so allow CORS on everything except /api/admin.
  app.use('/api', (req, res, next) => {
    if (req.path.startsWith('/admin')) return next();
    res.set({ 'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Headers': 'Content-Type, Authorization', 'Access-Control-Allow-Methods': 'GET,POST,OPTIONS' });
    if (req.method === 'OPTIONS') return res.sendStatus(204);
    next();
  });

  // ---------- Auth ----------
  app.post('/api/register', async (req, res) => {
    try {
      const { username, password, referral } = req.body || {};
      if (!/^[A-Za-z0-9_]{3,20}$/.test(username || '')) return res.status(400).json({ error: 'Username must be 3-20 letters, numbers or _' });
      if (typeof password !== 'string' || password.length < 6 || password.length > 72) return res.status(400).json({ error: 'Password must be 6-72 characters' });
      let refId = null;
      if (referral) {
        const [[ru]] = await pool.query('SELECT id FROM users WHERE referral_code=?', [String(referral).trim().toUpperCase()]);
        if (!ru) return res.status(400).json({ error: 'Invalid referral code' });
        refId = ru.id;
      }
      const S = await getSettings();
      const hash = await bcrypt.hash(password, 10);
      let paidRef = false;
      const out = await tx(async c => {
        const code = await newRefCode(c);
        const [r] = await c.query('INSERT INTO users(username,password_hash,coins,referral_code,referred_by) VALUES(?,?,0,?,?)', [username, hash, code, refId]);
        let bal = 0;
        if (S.signup_bonus > 0) bal = await adjust(c, r.insertId, S.signup_bonus, 'signup_bonus', '', 'Signup bonus');
        if (refId && S.referral_on === 'signup' && S.referral_bonus > 0) {
          await adjust(c, refId, S.referral_bonus, 'referral_bonus', 'u' + r.insertId, 'Referral: ' + username);
          await c.query('UPDATE users SET referral_paid=1 WHERE id=?', [r.insertId]);
          paidRef = true;
        }
        return { id: r.insertId, username, coins: bal, referral_code: code };
      });
      if (paidRef) bus.emit('wallet', refId);
      res.json(sign(out));
    } catch (e) {
      const dup = e.code === 'ER_DUP_ENTRY';
      if (!dup) console.error('register', e);
      res.status(dup ? 409 : 500).json({ error: dup ? 'Username already taken' : 'Server error' });
    }
  });
  app.post('/api/login', async (req, res) => {
    try {
      const { username, password } = req.body || {};
      const [[u]] = await pool.query('SELECT * FROM users WHERE username=?', [String(username || '')]);
      if (!u || !(await bcrypt.compare(String(password || ''), u.password_hash))) return res.status(401).json({ error: 'Wrong username or password' });
      if (u.banned) return res.status(403).json({ error: 'Account blocked' });
      res.json(sign(u));
    } catch (e) { console.error('login', e); res.status(500).json({ error: 'Server error' }); }
  });
  app.get('/api/me', userAuth, (req, res) => {
    const u = req.user;
    res.json({ username: u.username, coins: Number(u.coins), balance: Number(u.coins), referralCode: u.referral_code });
  });

  // ---------- Public lists ----------
  app.get('/api/gifts', async (req, res) => { const [g] = await pool.query('SELECT * FROM gifts ORDER BY price'); res.json(g); });
  app.get('/api/tiers', async (req, res) => {
    const [t] = await pool.query('SELECT id,name,fee,commission_type,commission_value FROM tiers WHERE active=1 ORDER BY sort,fee');
    res.json(t.map(x => {
      const fee = Number(x.fee), v = Number(x.commission_value);
      const per = x.commission_type === 'fixed' ? Math.min(v, fee) : round2(fee * v / 100);
      return { id: x.id, name: x.name, fee, commissionPerPlayer: per };
    }));
  });

  // ---------- Notifications ----------
  app.get('/api/notifications', userAuth, async (req, res) => {
    try {
      const [rows] = await pool.query('SELECT id,title,body,type,link,read_at AS readAt,created_at AS createdAt FROM notifications WHERE user_id=? ORDER BY id DESC LIMIT 100', [req.user.id]);
      res.json({ notifications: rows, unread: rows.filter(x => !x.readAt).length });
    } catch (e) { console.error('notifications', e); res.status(500).json({ error: 'Server error' }); }
  });
  app.post('/api/notifications/:id/read', userAuth, async (req, res) => {
    try { await pool.query('UPDATE notifications SET read_at=NOW() WHERE id=? AND user_id=?', [req.params.id, req.user.id]); res.json({ ok: true }); }
    catch (e) { res.status(500).json({ error: 'Server error' }); }
  });
  app.post('/api/notifications/read-all', userAuth, async (req, res) => {
    try { await pool.query('UPDATE notifications SET read_at=NOW() WHERE user_id=? AND read_at IS NULL', [req.user.id]); res.json({ ok: true }); }
    catch (e) { res.status(500).json({ error: 'Server error' }); }
  });

  // ---------- User support chat (REST fallback + Socket.IO live events) ----------
  app.get('/api/support/threads', userAuth, async (req, res) => {
    try {
      const [rows] = await pool.query(`SELECT t.id,t.subject,t.status,t.last_message_at AS lastMessageAt,t.created_at AS createdAt,
        (SELECT message FROM support_messages m WHERE m.thread_id=t.id ORDER BY m.id DESC LIMIT 1) AS lastMessage,
        (SELECT COUNT(*) FROM support_messages m WHERE m.thread_id=t.id AND m.sender_type='admin' AND m.read_at IS NULL) AS unread
        FROM support_threads t WHERE t.user_id=? ORDER BY t.id DESC LIMIT 50`, [req.user.id]);
      res.json({ threads: rows });
    } catch (e) { console.error('support threads', e); res.status(500).json({ error: 'Server error' }); }
  });
  app.post('/api/support/threads', userAuth, async (req, res) => {
    try {
      const subject = String((req.body && req.body.subject) || 'Support request').trim().slice(0,120) || 'Support request';
      const [r] = await pool.query('INSERT INTO support_threads(user_id,subject) VALUES(?,?)', [req.user.id, subject]);
      const thread = { id: r.insertId, userId: req.user.id, username: req.user.username, subject, status: 'open' };
      if (io) io.to('support-admins').emit('support_thread_created', thread);
      res.json({ ok: true, thread });
    } catch (e) { console.error('support create', e); res.status(500).json({ error: 'Server error' }); }
  });
  app.get('/api/support/threads/:id/messages', userAuth, async (req, res) => {
    try {
      const [[t]] = await pool.query('SELECT id FROM support_threads WHERE id=? AND user_id=?', [req.params.id, req.user.id]);
      if (!t) return res.status(404).json({ error: 'Support conversation not found' });
      const [rows] = await pool.query('SELECT id,thread_id AS threadId,sender_type AS senderType,sender_name AS senderName,message,created_at AS createdAt FROM support_messages WHERE thread_id=? ORDER BY id ASC LIMIT 500', [t.id]);
      await pool.query("UPDATE support_messages SET read_at=NOW() WHERE thread_id=? AND sender_type='admin' AND read_at IS NULL", [t.id]);
      res.json({ messages: rows });
    } catch (e) { console.error('support messages', e); res.status(500).json({ error: 'Server error' }); }
  });
  app.post('/api/support/threads/:id/messages', userAuth, async (req, res) => {
    try {
      const message = String((req.body && req.body.message) || '').trim();
      if (!message || message.length > 2000) return res.status(400).json({ error: 'Message must be between 1 and 2000 characters' });
      const [[t]] = await pool.query('SELECT id,status FROM support_threads WHERE id=? AND user_id=?', [req.params.id, req.user.id]);
      if (!t) return res.status(404).json({ error: 'Support conversation not found' });
      if (t.status === 'closed') return res.status(409).json({ error: 'This support conversation is closed' });
      const [r] = await pool.query('INSERT INTO support_messages(thread_id,sender_type,sender_id,sender_name,message) VALUES(?,?,?,?,?)', [t.id, 'user', req.user.id, req.user.username, message]);
      await pool.query('UPDATE support_threads SET last_message_at=NOW() WHERE id=?', [t.id]);
      const out = { id: r.insertId, threadId: Number(t.id), senderType: 'user', senderName: req.user.username, message, createdAt: new Date().toISOString() };
      if (io) { io.to('support-thread-' + t.id).emit('support_message', out); io.to('support-admins').emit('support_message', { ...out, userId: req.user.id, username: req.user.username }); }
      res.json({ ok: true, message: out });
    } catch (e) { console.error('support send', e); res.status(500).json({ error: 'Server error' }); }
  });
  app.post('/api/support/threads/:id/read', userAuth, async (req, res) => {
    try {
      const [[t]] = await pool.query('SELECT id FROM support_threads WHERE id=? AND user_id=?', [req.params.id, req.user.id]);
      if (!t) return res.status(404).json({ error: 'Support conversation not found' });
      await pool.query("UPDATE support_messages SET read_at=NOW() WHERE thread_id=? AND sender_type='admin' AND read_at IS NULL", [t.id]);
      res.json({ ok: true });
    } catch (e) { res.status(500).json({ error: 'Server error' }); }
  });

  // ---------- Wallet ----------
  app.get('/api/wallet', userAuth, async (req, res) => {
    try {
      const S = await getSettings();
      const [[{ n }]] = await pool.query("SELECT COUNT(*) n FROM deposits WHERE user_id=? AND status='approved'", [req.user.id]);
      const [[{ refs }]] = await pool.query('SELECT COUNT(*) refs FROM users WHERE referred_by=?', [req.user.id]);
      res.json({
        balance: Number(req.user.coins), coins: Number(req.user.coins), referralCode: req.user.referral_code,
        referralBonus: S.referral_bonus, referralCount: refs, referralOn: S.referral_on,
        minDeposit: S.min_deposit, maxDeposit: S.max_deposit, minWithdraw: S.min_withdraw, maxWithdraw: S.max_withdraw,
        payAccounts: S.pay_accounts, withdrawMethods: S.withdraw_methods,
        canWithdraw: !S.withdraw_requires_deposit || n > 0, withdrawRequiresDeposit: !!S.withdraw_requires_deposit,
        notice: S.notice
      });
    } catch (e) { console.error('wallet', e); res.status(500).json({ error: 'Server error' }); }
  });

  app.post(['/api/deposit', '/api/wallet/deposit'], userAuth, async (req, res) => {
    try {
      const S = await getSettings();
      const body = req.body || {};
      const requestedMethod = String(body.method ?? body.paymentMethod ?? '').trim();
      const configuredAccount = S.pay_accounts.find(a => String(a.method || '').toLowerCase() === requestedMethod.toLowerCase());
      const method = configuredAccount ? configuredAccount.method : requestedMethod;
      const senderNumber = body.senderNumber ?? body.sender_number ?? body.fromNumber;
      const trxId = body.trxId ?? body.transactionId ?? body.reference ?? body.trx_id;
      const amount = body.amount;
      const amt = num(amount);
      if (!configuredAccount) return res.status(400).json({ error: 'Invalid payment method' });
      if (!PHONE.test(String(senderNumber || '').trim())) return res.status(400).json({ error: 'Invalid sender number' });
      if (!/^[A-Za-z0-9]{6,20}$/.test(String(trxId || '').trim())) return res.status(400).json({ error: 'Invalid TrxID' });
      if (!(amt >= S.min_deposit && amt <= S.max_deposit)) return res.status(400).json({ error: `Amount must be between ${S.min_deposit} and ${S.max_deposit}` });
      const [[{ p }]] = await pool.query("SELECT COUNT(*) p FROM deposits WHERE user_id=? AND status='pending'", [req.user.id]);
      if (p >= 5) return res.status(429).json({ error: 'Too many pending deposits, please wait for approval' });
      const [r] = await pool.query('INSERT INTO deposits(user_id,method,sender,trx_id,amount) VALUES(?,?,?,?,?)',
        [req.user.id, method, String(senderNumber).trim(), String(trxId).trim().toUpperCase(), amt]);
      res.json({ ok: true, id: r.insertId, status: 'pending' });
    } catch (e) {
      if (e.code === 'ER_DUP_ENTRY') return res.status(409).json({ error: 'This TrxID was already submitted' });
      console.error('deposit', e); res.status(500).json({ error: 'Server error' });
    }
  });

  app.post(['/api/withdraw', '/api/wallet/withdraw'], userAuth, async (req, res) => {
    try {
      const S = await getSettings();
      const body = req.body || {};
      const requestedMethod = String(body.method ?? body.paymentMethod ?? '').trim();
      const method = S.withdraw_methods.find(m => String(m).toLowerCase() === requestedMethod.toLowerCase());
      const number = body.number ?? body.phone ?? body.accountNumber;
      const amt = num(body.amount);
      if (!method) return res.status(400).json({ error: 'Invalid payment method' });
      if (!PHONE.test(String(number || '').trim())) return res.status(400).json({ error: 'Invalid number' });
      if (!(amt >= S.min_withdraw && amt <= S.max_withdraw)) return res.status(400).json({ error: `Amount must be between ${S.min_withdraw} and ${S.max_withdraw}` });
      if (S.withdraw_requires_deposit) {
        const [[{ n }]] = await pool.query("SELECT COUNT(*) n FROM deposits WHERE user_id=? AND status='approved'", [req.user.id]);
        if (!n) return res.status(403).json({ error: 'You need at least one approved deposit before withdrawing' });
      }
      const [[{ p }]] = await pool.query("SELECT COUNT(*) p FROM withdrawals WHERE user_id=? AND status='pending'", [req.user.id]);
      if (p >= 3) return res.status(429).json({ error: 'You already have pending withdrawals' });
      const out = await tx(async c => {
        const [r] = await c.query('INSERT INTO withdrawals(user_id,method,number,amount) VALUES(?,?,?,?)', [req.user.id, method, String(number).trim(), amt]);
        const bal = await adjust(c, req.user.id, -amt, 'withdraw', 'w' + r.insertId, `Withdraw request ${method}`);
        return { id: r.insertId, balance: bal };
      });
      bus.emit('wallet', req.user.id);
      res.json({ ok: true, id: out.id, status: 'pending', balance: out.balance, coins: out.balance });
    } catch (e) {
      if (e.message === 'Insufficient balance') return res.status(400).json({ error: 'Not enough balance' });
      console.error('withdraw', e); res.status(500).json({ error: 'Server error' });
    }
  });

  app.get(['/api/history', '/api/wallet/history'], userAuth, async (req, res) => {
    try {
      const id = req.user.id;
      const [transactions] = await pool.query('SELECT id,type,amount,balance_after AS balanceAfter,note,created_at AS createdAt FROM wallet_tx WHERE user_id=? ORDER BY id DESC LIMIT 50', [id]);
      const [deposits] = await pool.query('SELECT id,method,trx_id AS trxId,amount,status,admin_note AS note,created_at AS createdAt FROM deposits WHERE user_id=? ORDER BY id DESC LIMIT 20', [id]);
      const [withdrawals] = await pool.query('SELECT id,method,number,amount,status,admin_note AS note,created_at AS createdAt FROM withdrawals WHERE user_id=? ORDER BY id DESC LIMIT 20', [id]);
      res.json({ transactions, deposits, withdrawals });
    } catch (e) { console.error('history', e); res.status(500).json({ error: 'Server error' }); }
  });

  return { SECRET };
};
