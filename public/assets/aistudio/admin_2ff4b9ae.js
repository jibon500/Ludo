const jwt = require('jsonwebtoken'), crypto = require('crypto');
const { pool, bus, round2, getSettings, saveSettings, adjust, tx } = require('./db');
const SECRET = process.env.JWT_SECRET || 'change-me';
const sha = s => crypto.createHash('sha256').update(String(s)).digest();
const same = (a, b) => crypto.timingSafeEqual(sha(a), sha(b));
const num = v => { const n = Number(v); return Number.isFinite(n) ? round2(n) : NaN; };
const clip = (s, n) => String(s || '').slice(0, n);

module.exports = function (app, { activeRooms, io } = {}) {
  const fails = new Map();            // ip -> {n, until}
  const ipOf = req => req.headers['cf-connecting-ip'] || req.ip;

  app.post('/api/admin/login', (req, res) => {
    if (!process.env.ADMIN_USER || !process.env.ADMIN_PASS) return res.status(503).json({ error: 'Admin is disabled: set ADMIN_USER and ADMIN_PASS in .env' });
    const ip = ipOf(req), f = fails.get(ip);
    if (f && f.n >= 5 && Date.now() < f.until) return res.status(429).json({ error: 'Too many attempts, try again later' });
    const { username, password } = req.body || {};
    if (same(username, process.env.ADMIN_USER) && same(password, process.env.ADMIN_PASS)) {
      fails.delete(ip);
      return res.json({ token: jwt.sign({ role: 'admin' }, SECRET, { expiresIn: '12h' }) });
    }
    fails.set(ip, { n: (f && Date.now() < f.until ? f.n : 0) + 1, until: Date.now() + 15 * 60 * 1000 });
    res.status(401).json({ error: 'Wrong username or password' });
  });

  const auth = (req, res, next) => {
    try {
      const d = jwt.verify((req.headers.authorization || '').replace('Bearer ', ''), SECRET);
      if (d.role !== 'admin') throw new Error('no');
      next();
    } catch (e) { res.status(401).json({ error: 'Unauthorized' }); }
  };
  const wrap = fn => async (req, res) => { try { await fn(req, res); } catch (e) { console.error('admin', e); res.status(500).json({ error: e.message || 'Server error' }); } };
  const A = '/api/admin';

  // ---------- Dashboard ----------
  app.get(A + '/stats', auth, wrap(async (req, res) => {
    const q = async sql => (await pool.query(sql))[0][0];
    const u = await q('SELECT COUNT(*) users, SUM(banned) banned, COALESCE(SUM(coins),0) balances FROM users');
    const d = await q("SELECT COALESCE(SUM(CASE WHEN status='approved' THEN amount END),0) approved, COALESCE(SUM(CASE WHEN status='pending' THEN amount END),0) pendingAmt, SUM(status='pending') pending FROM deposits");
    const w = await q("SELECT COALESCE(SUM(CASE WHEN status='paid' THEN amount END),0) paid, COALESCE(SUM(CASE WHEN status='pending' THEN amount END),0) pendingAmt, SUM(status='pending') pending FROM withdrawals");
    const m = await q('SELECT COUNT(*) matches, COALESCE(SUM(commission),0) commission FROM matches');
    const mt = await q('SELECT COALESCE(SUM(commission),0) commission, COUNT(*) matches FROM matches WHERE DATE(created_at)=CURDATE()');
    res.json({
      users: u.users, banned: Number(u.banned || 0), balances: Number(u.balances),
      depositsApproved: Number(d.approved), depositsPending: Number(d.pending || 0), depositsPendingAmount: Number(d.pendingAmt),
      withdrawPaid: Number(w.paid), withdrawPending: Number(w.pending || 0), withdrawPendingAmount: Number(w.pendingAmt),
      matches: m.matches, commissionTotal: Number(m.commission), commissionToday: Number(mt.commission), matchesToday: mt.matches,
      activeRooms: activeRooms()
    });
  }));

  // ---------- Deposits ----------
  app.get(A + '/deposits', auth, wrap(async (req, res) => {
    const st = req.query.status;
    const [rows] = await pool.query(`SELECT d.*, u.username FROM deposits d JOIN users u ON u.id=d.user_id ${st ? 'WHERE d.status=?' : ''} ORDER BY d.id DESC LIMIT 200`, st ? [st] : []);
    res.json(rows);
  }));
  app.post(A + '/deposits/:id/approve', auth, wrap(async (req, res) => {
    const S = await getSettings();
    let uid, refId = null;
    await tx(async c => {
      const [[d]] = await c.query('SELECT * FROM deposits WHERE id=? FOR UPDATE', [req.params.id]);
      if (!d) throw new Error('Not found');
      if (d.status !== 'pending') throw new Error('Already ' + d.status);
      uid = d.user_id;
      await c.query("UPDATE deposits SET status='approved', updated_at=NOW(), admin_note=? WHERE id=?", [clip(req.body && req.body.note, 200), d.id]);
      await adjust(c, uid, Number(d.amount), 'deposit', 'd' + d.id, `Deposit ${d.method} ${d.trx_id}`);
      // referral bonus on the referred user's first approved deposit
      const [[u]] = await c.query('SELECT referred_by, referral_paid, username FROM users WHERE id=? FOR UPDATE', [uid]);
      if (S.referral_on === 'first_deposit' && S.referral_bonus > 0 && u.referred_by && !u.referral_paid) {
        await adjust(c, u.referred_by, S.referral_bonus, 'referral_bonus', 'u' + uid, 'Referral: ' + u.username);
        await c.query('UPDATE users SET referral_paid=1 WHERE id=?', [uid]);
        refId = u.referred_by;
      }
    });
    bus.emit('wallet', uid); if (refId) bus.emit('wallet', refId);
    res.json({ ok: true });
  }));
  app.post(A + '/deposits/:id/reject', auth, wrap(async (req, res) => {
    const [r] = await pool.query("UPDATE deposits SET status='rejected', updated_at=NOW(), admin_note=? WHERE id=? AND status='pending'", [clip(req.body && req.body.note, 200), req.params.id]);
    if (!r.affectedRows) return res.status(400).json({ error: 'Not pending' });
    res.json({ ok: true });
  }));

  // ---------- Withdrawals ----------
  app.get(A + '/withdrawals', auth, wrap(async (req, res) => {
    const st = req.query.status;
    const [rows] = await pool.query(`SELECT w.*, u.username FROM withdrawals w JOIN users u ON u.id=w.user_id ${st ? 'WHERE w.status=?' : ''} ORDER BY w.id DESC LIMIT 200`, st ? [st] : []);
    res.json(rows);
  }));
  app.post(A + '/withdrawals/:id/paid', auth, wrap(async (req, res) => {
    const [r] = await pool.query("UPDATE withdrawals SET status='paid', updated_at=NOW(), admin_note=? WHERE id=? AND status='pending'", [clip(req.body && req.body.note, 200), req.params.id]);
    if (!r.affectedRows) return res.status(400).json({ error: 'Not pending' });
    res.json({ ok: true });
  }));
  app.post(A + '/withdrawals/:id/reject', auth, wrap(async (req, res) => {
    let uid;
    await tx(async c => {
      const [[w]] = await c.query('SELECT * FROM withdrawals WHERE id=? FOR UPDATE', [req.params.id]);
      if (!w) throw new Error('Not found');
      if (w.status !== 'pending') throw new Error('Already ' + w.status);
      uid = w.user_id;
      await c.query("UPDATE withdrawals SET status='rejected', updated_at=NOW(), admin_note=? WHERE id=?", [clip(req.body && req.body.note, 200), w.id]);
      await adjust(c, uid, Number(w.amount), 'withdraw_refund', 'w' + w.id, 'Withdraw rejected');
    });
    bus.emit('wallet', uid);
    res.json({ ok: true });
  }));

  // ---------- Users ----------
  app.get(A + '/users', auth, wrap(async (req, res) => {
    const q = '%' + String(req.query.q || '').replace(/[%_]/g, '') + '%';
    const [rows] = await pool.query(`SELECT u.id,u.username,u.coins,u.banned,u.referral_code,u.created_at,
      (SELECT COUNT(*) FROM users r WHERE r.referred_by=u.id) AS referrals,
      (SELECT COALESCE(SUM(amount),0) FROM deposits d WHERE d.user_id=u.id AND d.status='approved') AS deposited,
      (SELECT COALESCE(SUM(amount),0) FROM withdrawals w WHERE w.user_id=u.id AND w.status='paid') AS withdrawn
      FROM users u WHERE u.username LIKE ? ORDER BY u.id DESC LIMIT 100`, [q]);
    res.json(rows);
  }));
  app.post(A + '/users/:id/ban', auth, wrap(async (req, res) => {
    await pool.query('UPDATE users SET banned=? WHERE id=?', [req.body && req.body.banned ? 1 : 0, req.params.id]);
    res.json({ ok: true });
  }));
  app.post(A + '/users/:id/adjust', auth, wrap(async (req, res) => {
    const amt = num(req.body && req.body.amount), note = clip(req.body && req.body.note, 150);
    if (!amt || !note) return res.status(400).json({ error: 'Amount and note are required' });
    let bal;
    try { bal = await tx(c => adjust(c, Number(req.params.id), amt, 'admin_adjust', 'admin', note)); }
    catch (e) { return res.status(400).json({ error: e.message }); }
    bus.emit('wallet', Number(req.params.id));
    res.json({ ok: true, balance: bal });
  }));

  // ---------- Live support inbox ----------
  app.get(A + '/support/threads', auth, wrap(async (req, res) => {
    const status = ['open','closed'].includes(String(req.query.status)) ? String(req.query.status) : null;
    const [rows] = await pool.query(`SELECT t.id,t.user_id AS userId,u.username,t.subject,t.status,t.last_message_at AS lastMessageAt,t.created_at AS createdAt,
      (SELECT message FROM support_messages m WHERE m.thread_id=t.id ORDER BY m.id DESC LIMIT 1) AS lastMessage,
      (SELECT COUNT(*) FROM support_messages m WHERE m.thread_id=t.id AND m.sender_type='user' AND m.read_at IS NULL) AS unread
      FROM support_threads t JOIN users u ON u.id=t.user_id ${status ? 'WHERE t.status=?' : ''} ORDER BY t.last_message_at DESC LIMIT 200`, status ? [status] : []);
    res.json({ threads: rows });
  }));
  app.get(A + '/support/threads/:id/messages', auth, wrap(async (req, res) => {
    const [[t]] = await pool.query('SELECT id FROM support_threads WHERE id=?', [req.params.id]);
    if (!t) return res.status(404).json({ error: 'Support conversation not found' });
    const [rows] = await pool.query('SELECT id,thread_id AS threadId,sender_type AS senderType,sender_id AS senderId,sender_name AS senderName,message,created_at AS createdAt FROM support_messages WHERE thread_id=? ORDER BY id ASC LIMIT 500', [t.id]);
    await pool.query("UPDATE support_messages SET read_at=NOW() WHERE thread_id=? AND sender_type='user' AND read_at IS NULL", [t.id]);
    res.json({ messages: rows });
  }));
  app.post(A + '/support/threads/:id/messages', auth, wrap(async (req, res) => {
    const message = clip(req.body && req.body.message, 2000).trim();
    if (!message) return res.status(400).json({ error: 'Message is required' });
    const [[t]] = await pool.query('SELECT t.id,t.user_id,u.username,t.status FROM support_threads t JOIN users u ON u.id=t.user_id WHERE t.id=?', [req.params.id]);
    if (!t) return res.status(404).json({ error: 'Support conversation not found' });
    if (t.status === 'closed') return res.status(409).json({ error: 'This support conversation is closed' });
    const [r] = await pool.query("INSERT INTO support_messages(thread_id,sender_type,sender_id,sender_name,message) VALUES(?, 'admin', NULL, 'Support', ?)", [t.id, message]);
    await pool.query('UPDATE support_threads SET last_message_at=NOW() WHERE id=?', [t.id]);
    const out = { id: r.insertId, threadId: Number(t.id), senderType: 'admin', senderName: 'Support', message, createdAt: new Date().toISOString() };
    const [nr] = await pool.query("INSERT INTO notifications(user_id,title,body,type,link) VALUES(?,?,?,?,?)", [t.user_id, 'Support replied', message.slice(0,450), 'support', '/support/' + t.id]);
    const notification = { id: nr.insertId, title: 'Support replied', body: message.slice(0,450), type: 'support', link: '/support/' + t.id, readAt: null, createdAt: out.createdAt };
    if (io) { io.to('support-thread-' + t.id).emit('support_message', out); io.to('u' + t.user_id).emit('notification', notification); }
    res.json({ ok: true, message: out });
  }));
  app.post(A + '/support/threads/:id/close', auth, wrap(async (req, res) => {
    const [r] = await pool.query("UPDATE support_threads SET status='closed' WHERE id=? AND status='open'", [req.params.id]);
    if (!r.affectedRows) return res.status(400).json({ error: 'Conversation is not open' });
    const [[t]] = await pool.query('SELECT user_id FROM support_threads WHERE id=?', [req.params.id]);
    if (io && t) io.to('support-thread-' + req.params.id).emit('support_closed', { threadId: Number(req.params.id) });
    res.json({ ok: true });
  }));

  // ---------- Settings ----------
  app.get(A + '/settings', auth, wrap(async (req, res) => res.json(await getSettings())));
  app.put(A + '/settings', auth, wrap(async (req, res) => {
    const b = req.body || {}, out = {};
    for (const k of ['signup_bonus', 'referral_bonus', 'min_deposit', 'max_deposit', 'min_withdraw', 'max_withdraw']) {
      if (k in b) { const n = num(b[k]); if (!(n >= 0)) return res.status(400).json({ error: k + ' must be 0 or more' }); out[k] = n; }
    }
    if ('referral_on' in b) { if (!['signup', 'first_deposit'].includes(b.referral_on)) return res.status(400).json({ error: 'Bad referral_on' }); out.referral_on = b.referral_on; }
    if ('withdraw_requires_deposit' in b) out.withdraw_requires_deposit = b.withdraw_requires_deposit ? 1 : 0;
    if ('notice' in b) out.notice = clip(b.notice, 300);
    if ('pay_accounts' in b) {
      if (!Array.isArray(b.pay_accounts)) return res.status(400).json({ error: 'pay_accounts must be a list' });
      out.pay_accounts = b.pay_accounts.slice(0, 10).map(a => ({ method: clip(a.method, 16).trim(), number: clip(a.number, 20).trim(), note: clip(a.note, 60).trim() })).filter(a => a.method && a.number);
    }
    if ('withdraw_methods' in b) {
      if (!Array.isArray(b.withdraw_methods)) return res.status(400).json({ error: 'withdraw_methods must be a list' });
      out.withdraw_methods = b.withdraw_methods.slice(0, 10).map(x => clip(x, 16).trim()).filter(Boolean);
    }
    await saveSettings(out);
    res.json(await getSettings());
  }));

  // ---------- Game types (entry fee + commission) ----------
  const tierBody = b => {
    const t = { name: clip(b.name, 32).trim(), fee: num(b.fee), commission_type: b.commission_type, commission_value: num(b.commission_value), active: b.active ? 1 : 0, sort: parseInt(b.sort) || 0 };
    if (!t.name) return 'Name is required';
    if (!(t.fee >= 0)) return 'Entry fee must be 0 or more';
    if (!['percent', 'fixed'].includes(t.commission_type)) return 'Commission type must be percent or fixed';
    if (!(t.commission_value >= 0)) return 'Commission must be 0 or more';
    if (t.commission_type === 'percent' && t.commission_value > 50) return 'Percent commission cannot be above 50';
    if (t.commission_type === 'fixed' && t.commission_value > t.fee) return 'Fixed commission cannot be more than the entry fee';
    return t;
  };
  app.get(A + '/tiers', auth, wrap(async (req, res) => res.json((await pool.query('SELECT * FROM tiers ORDER BY sort,fee'))[0])));
  app.post(A + '/tiers', auth, wrap(async (req, res) => {
    const t = tierBody(req.body || {}); if (typeof t === 'string') return res.status(400).json({ error: t });
    const [r] = await pool.query('INSERT INTO tiers(name,fee,commission_type,commission_value,active,sort) VALUES(?,?,?,?,?,?)', [t.name, t.fee, t.commission_type, t.commission_value, t.active, t.sort]);
    res.json({ ok: true, id: r.insertId });
  }));
  app.put(A + '/tiers/:id', auth, wrap(async (req, res) => {
    const t = tierBody(req.body || {}); if (typeof t === 'string') return res.status(400).json({ error: t });
    await pool.query('UPDATE tiers SET name=?,fee=?,commission_type=?,commission_value=?,active=?,sort=? WHERE id=?', [t.name, t.fee, t.commission_type, t.commission_value, t.active, t.sort, req.params.id]);
    res.json({ ok: true });
  }));
  app.delete(A + '/tiers/:id', auth, wrap(async (req, res) => { await pool.query('DELETE FROM tiers WHERE id=?', [req.params.id]); res.json({ ok: true }); }));

  // ---------- Reports ----------
  app.get(A + '/matches', auth, wrap(async (req, res) => res.json((await pool.query('SELECT * FROM matches ORDER BY id DESC LIMIT 200'))[0])));
  app.get(A + '/transactions', auth, wrap(async (req, res) => {
    const where = [], args = [];
    if (req.query.user) { where.push('u.username=?'); args.push(String(req.query.user)); }
    if (req.query.type) { where.push('t.type=?'); args.push(String(req.query.type)); }
    const [rows] = await pool.query(`SELECT t.*, u.username FROM wallet_tx t JOIN users u ON u.id=t.user_id ${where.length ? 'WHERE ' + where.join(' AND ') : ''} ORDER BY t.id DESC LIMIT 200`, args);
    res.json(rows);
  }));
};
