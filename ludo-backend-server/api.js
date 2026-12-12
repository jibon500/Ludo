const crypto = require('crypto');
const jwt = require('jsonwebtoken');
const bcrypt = require('bcryptjs');
const SECRET = require('./secret');
const { pool, bus, round2, getSettings, adjust, tx, newRefCode, createNotification, distributeReferralRewards } = require('./db');
const { isMailerConfigured, sendPasswordResetCode } = require('./mailer');
const { forwardUserSupportToTelegram } = require('./telegram');

const num = v => {
  const n = Number(v);
  return Number.isFinite(n) ? round2(n) : NaN;
};
const PHONE = /^[0-9+]{8,15}$/;
const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
const sha256Hex = s => crypto.createHash('sha256').update(String(s)).digest('hex');

const sign = u => ({
  token: jwt.sign({ id: u.id, username: u.username }, SECRET, { expiresIn: '30d' }),
  user: {
    username: u.username,
    email: u.email || null,
    coins: Number(u.coins),
    balance: Number(u.coins),
    referralCode: u.referral_code
  }
});

async function userAuth(req, res, next) {
  try {
    const d = jwt.verify((req.headers.authorization || '').replace('Bearer ', ''), SECRET);
    if (!d.id) throw new Error('not a user token');
    const [[u]] = await pool.query(
      'SELECT id,username,email,coins,banned,referral_code FROM users WHERE id=?',
      [d.id]
    );
    if (!u) return res.status(401).json({ error: 'No user' });
    if (u.banned) return res.status(403).json({ error: 'Account blocked' });
    req.user = u;
    next();
  } catch (_) {
    res.status(401).json({ error: 'Invalid token' });
  }
}

// In-memory rate limit for forgot/reset password
const resetRateMap = new Map();
function checkResetRate(key, maxAttempts = 5, windowMs = 15 * 60 * 1000) {
  const now = Date.now();
  const entry = resetRateMap.get(key);
  if (!entry || now > entry.resetAt) {
    resetRateMap.set(key, { count: 1, resetAt: now + windowMs });
    return true;
  }
  if (entry.count >= maxAttempts) return false;
  entry.count += 1;
  return true;
}

module.exports = function (app, { io } = {}) {
  app.use('/api', (req, res, next) => {
    if (req.path.startsWith('/admin')) return next();
    res.set({
      'Access-Control-Allow-Origin': '*',
      'Access-Control-Allow-Headers': 'Content-Type, Authorization',
      'Access-Control-Allow-Methods': 'GET,POST,OPTIONS'
    });
    if (req.method === 'OPTIONS') return res.sendStatus(204);
    next();
  });

  // ---------- Auth ----------
  app.post('/api/register', async (req, res) => {
    try {
      const body = req.body || {};
      const username = String(body.username || '').trim();
      const email = String(body.email || '').trim().toLowerCase();
      const password = body.password;
      const confirmPassword = body.confirmPassword ?? body.confirm_password;
      const referral = String(body.referral ?? body.referralCode ?? '').trim().toUpperCase();

      if (!/^[A-Za-z0-9_]{3,20}$/.test(username)) {
        return res.status(400).json({ error: 'Username must be 3-20 letters, numbers or _' });
      }
      if (!email || email.length > 120 || !EMAIL_RE.test(email)) {
        return res.status(400).json({ error: 'Please enter a valid email address' });
      }
      if (typeof password !== 'string' || password.length < 6 || password.length > 72) {
        return res.status(400).json({ error: 'Password must be 6-72 characters' });
      }
      if (typeof confirmPassword !== 'string' || confirmPassword !== password) {
        return res.status(400).json({ error: 'Passwords do not match' });
      }

      let refId = null;
      if (referral) {
        const [[ru]] = await pool.query('SELECT id FROM users WHERE referral_code=?', [referral]);
        if (!ru) return res.status(400).json({ error: 'Invalid referral code' });
        refId = ru.id;
      }

      const [[dupUser]] = await pool.query('SELECT id FROM users WHERE username=?', [username]);
      if (dupUser) return res.status(409).json({ error: 'Username already taken' });
      const [[dupEmail]] = await pool.query('SELECT id FROM users WHERE LOWER(email)=?', [email]);
      if (dupEmail) return res.status(409).json({ error: 'Email already registered' });

      const S = await getSettings();
      const hash = await bcrypt.hash(password, 10);
      let refPayouts = [];
      const out = await tx(async c => {
        const code = await newRefCode(c);
        const [r] = await c.query(
          'INSERT INTO users(username,email,password_hash,coins,referral_code,referred_by) VALUES(?,?,?,0,?,?)',
          [username, email, hash, code, refId]
        );
        let bal = 0;
        if (S.signup_bonus > 0) {
          bal = await adjust(c, r.insertId, S.signup_bonus, 'signup_bonus', '', 'Signup bonus');
        }
        if (refId && S.referral_on === 'signup') {
          refPayouts = await distributeReferralRewards(c, {
            triggerUserId: r.insertId,
            triggerUsername: username,
            source: 'signup',
            baseAmount: 0,
            settings: S
          });
        }
        return { id: r.insertId, username, email, coins: bal, referral_code: code };
      });
      if (S.signup_bonus > 0) {
        await createNotification(
          out.id,
          'Signup Bonus Credited!',
          `Welcome to Ludo Arena! You received ৳${S.signup_bonus} signup bonus.`,
          'bonus',
          '/wallet',
          io
        ).catch(() => {});
      }
      for (const p of refPayouts) {
        bus.emit('wallet', p.earnerId);
        await createNotification(
          p.earnerId,
          `Level ${p.level} Referral Commission!`,
          `You earned ৳${p.amount} because ${username} joined with your referral network.`,
          'referral',
          '/invite',
          io
        ).catch(() => {});
      }
      res.json(sign(out));
    } catch (e) {
      if (e.code === 'ER_DUP_ENTRY') {
        const msg = String(e.message || '').toLowerCase();
        return res.status(409).json({
          error: msg.includes('email') ? 'Email already registered' : 'Username already taken'
        });
      }
      console.error('register', e);
      res.status(500).json({ error: 'Server error' });
    }
  });

  app.post('/api/login', async (req, res) => {
    try {
      const { username, password } = req.body || {};
      const [[u]] = await pool.query('SELECT * FROM users WHERE username=?', [String(username || '').trim()]);
      if (!u || !(await bcrypt.compare(String(password || ''), u.password_hash))) {
        return res.status(401).json({ error: 'Wrong username or password' });
      }
      if (u.banned) return res.status(403).json({ error: 'Account blocked' });
      res.json(sign(u));
    } catch (e) {
      console.error('login', e);
      res.status(500).json({ error: 'Server error' });
    }
  });

  app.post('/api/forgot-password', async (req, res) => {
    try {
      const body = req.body || {};
      const email = String(body.email || body.identifier || '').trim().toLowerCase();
      if (!email || !EMAIL_RE.test(email)) {
        return res.status(400).json({ error: 'Please enter a valid email address' });
      }

      const ip = req.headers['cf-connecting-ip'] || req.ip || 'unknown';
      if (!checkResetRate(`fp:ip:${ip}`, 8) || !checkResetRate(`fp:email:${email}`, 5)) {
        return res.status(429).json({ error: 'Too many reset requests. Please wait 15 minutes and try again.' });
      }

      if (!isMailerConfigured()) {
        return res.status(503).json({
          error: 'Email service is not configured on the server yet. Set SMTP_USER and SMTP_PASS in .env.'
        });
      }

      const [[u]] = await pool.query(
        'SELECT id,username,email,banned FROM users WHERE LOWER(email)=? LIMIT 1',
        [email]
      );
      if (u && !u.banned) {
        const code = String(crypto.randomInt(100000, 1000000));
        const codeHash = sha256Hex(code);
        await pool.query('UPDATE password_resets SET used_at=NOW() WHERE user_id=? AND used_at IS NULL', [u.id]);
        await pool.query(
          'INSERT INTO password_resets(user_id,email,code_hash,expires_at) VALUES(?,?,?,DATE_ADD(NOW(), INTERVAL 15 MINUTE))',
          [u.id, u.email, codeHash]
        );
        await sendPasswordResetCode({ to: u.email, username: u.username, code });
      }

      res.json({
        ok: true,
        message: 'If an account exists for that email, a 6-digit verification code has been sent.'
      });
    } catch (e) {
      console.error('forgot-password', e);
      res.status(500).json({ error: 'Unable to send reset email right now. Check SMTP configuration.' });
    }
  });

  app.post('/api/reset-password', async (req, res) => {
    try {
      const body = req.body || {};
      const email = String(body.email || body.identifier || '').trim().toLowerCase();
      const code = String(body.code ?? body.otp ?? body.token ?? '').trim();
      const newPassword = body.newPassword ?? body.password;
      const confirmPassword = body.confirmPassword ?? body.confirm_password;

      if (!email || !EMAIL_RE.test(email)) {
        return res.status(400).json({ error: 'Please enter a valid email address' });
      }
      if (!/^\d{6}$/.test(code)) {
        return res.status(400).json({ error: 'Please enter the 6-digit verification code from your email' });
      }
      if (typeof newPassword !== 'string' || newPassword.length < 6 || newPassword.length > 72) {
        return res.status(400).json({ error: 'New password must be 6-72 characters' });
      }
      if (confirmPassword !== undefined && confirmPassword !== newPassword) {
        return res.status(400).json({ error: 'Passwords do not match' });
      }

      const ip = req.headers['cf-connecting-ip'] || req.ip || 'unknown';
      if (!checkResetRate(`rp:ip:${ip}`, 10)) {
        return res.status(429).json({ error: 'Too many verification attempts. Please try again later.' });
      }

      const [[row]] = await pool.query(
        'SELECT * FROM password_resets WHERE LOWER(email)=? AND used_at IS NULL AND expires_at > NOW() ORDER BY id DESC LIMIT 1',
        [email]
      );
      if (!row) {
        return res.status(400).json({ error: 'Invalid or expired reset code. Request a new code.' });
      }
      if (row.attempts >= 5) {
        await pool.query('UPDATE password_resets SET used_at=NOW() WHERE id=?', [row.id]);
        return res.status(400).json({ error: 'Too many wrong attempts. Please request a new reset code.' });
      }

      const incomingBuf = Buffer.from(sha256Hex(code), 'utf8');
      const expectedBuf = Buffer.from(String(row.code_hash), 'utf8');
      const matches = incomingBuf.length === expectedBuf.length && crypto.timingSafeEqual(incomingBuf, expectedBuf);
      if (!matches) {
        await pool.query('UPDATE password_resets SET attempts=attempts+1 WHERE id=?', [row.id]);
        return res.status(400).json({ error: 'Incorrect verification code.' });
      }

      const newHash = await bcrypt.hash(newPassword, 10);
      await tx(async c => {
        await c.query('UPDATE users SET password_hash=? WHERE id=?', [newHash, row.user_id]);
        await c.query('UPDATE password_resets SET used_at=NOW() WHERE user_id=? AND used_at IS NULL', [row.user_id]);
        await c.query(
          'INSERT INTO notifications(user_id,title,body,type) VALUES(?,?,?,?)',
          [row.user_id, 'Password Changed', 'Your password was successfully reset via email verification.', 'system']
        );
      });

      res.json({ ok: true, message: 'Password updated successfully. You can now sign in.' });
    } catch (e) {
      console.error('reset-password', e);
      res.status(500).json({ error: 'Server error' });
    }
  });

  app.get('/api/me', userAuth, (req, res) => {
    const u = req.user;
    res.json({
      username: u.username,
      email: u.email || null,
      coins: Number(u.coins),
      balance: Number(u.coins),
      referralCode: u.referral_code
    });
  });

  // ---------- Public lists ----------
  app.get('/api/gifts', async (req, res) => {
    const [g] = await pool.query('SELECT * FROM gifts ORDER BY price');
    res.json(g);
  });

  // Strict: only active tiers with entry fee > 0 and mandatory admin commission percentage > 0
  app.get('/api/tiers', async (req, res) => {
    const [t] = await pool.query(
      "SELECT id,name,fee,commission_type,commission_value FROM tiers WHERE active=1 AND fee > 0 AND commission_type='percent' AND commission_value > 0 ORDER BY sort,fee"
    );
    res.json(
      t.map(x => {
        const fee = Number(x.fee);
        const pct = Number(x.commission_value);
        const per = round2((fee * pct) / 100);
        return {
          id: x.id,
          name: x.name,
          fee,
          commissionType: 'percent',
          commissionPercent: pct,
          commissionPerPlayer: per
        };
      })
    );
  });

  // ---------- Notifications ----------
  app.get('/api/notifications', userAuth, async (req, res) => {
    try {
      const [rows] = await pool.query(
        'SELECT id,title,body,type,link,read_at AS readAt,created_at AS createdAt FROM notifications WHERE user_id=? ORDER BY id DESC LIMIT 100',
        [req.user.id]
      );
      res.json({ notifications: rows, unread: rows.filter(x => !x.readAt).length });
    } catch (e) {
      console.error('notifications', e);
      res.status(500).json({ error: 'Server error' });
    }
  });
  app.post('/api/notifications/:id/read', userAuth, async (req, res) => {
    try {
      await pool.query('UPDATE notifications SET read_at=NOW() WHERE id=? AND user_id=?', [req.params.id, req.user.id]);
      res.json({ ok: true });
    } catch (_) {
      res.status(500).json({ error: 'Server error' });
    }
  });
  app.post('/api/notifications/read-all', userAuth, async (req, res) => {
    try {
      await pool.query('UPDATE notifications SET read_at=NOW() WHERE user_id=? AND read_at IS NULL', [req.user.id]);
      res.json({ ok: true });
    } catch (_) {
      res.status(500).json({ error: 'Server error' });
    }
  });

  // ---------- Support chat ----------
  app.get('/api/support/threads', userAuth, async (req, res) => {
    try {
      const [rows] = await pool.query(
        `SELECT t.id,t.subject,t.status,t.last_message_at AS lastMessageAt,t.created_at AS createdAt,
        (SELECT message FROM support_messages m WHERE m.thread_id=t.id ORDER BY m.id DESC LIMIT 1) AS lastMessage,
        (SELECT COUNT(*) FROM support_messages m WHERE m.thread_id=t.id AND m.sender_type='admin' AND m.read_at IS NULL) AS unread
        FROM support_threads t WHERE t.user_id=? ORDER BY t.id DESC LIMIT 50`,
        [req.user.id]
      );
      res.json({ threads: rows });
    } catch (e) {
      console.error('support threads', e);
      res.status(500).json({ error: 'Server error' });
    }
  });
  app.post('/api/support/threads', userAuth, async (req, res) => {
    try {
      const subject = String((req.body && req.body.subject) || 'Support request').trim().slice(0, 120) || 'Support request';
      const initialMessage = String((req.body && req.body.message) || '').trim().slice(0, 2000);
      const [r] = await pool.query('INSERT INTO support_threads(user_id,subject) VALUES(?,?)', [req.user.id, subject]);
      const thread = { id: r.insertId, userId: req.user.id, username: req.user.username, subject, status: 'open' };
      if (io) io.to('support-admins').emit('support_thread_created', thread);
      if (initialMessage) {
        const [mr] = await pool.query(
          'INSERT INTO support_messages(thread_id,sender_type,sender_id,sender_name,message) VALUES(?,?,?,?,?)',
          [r.insertId, 'user', req.user.id, req.user.username, initialMessage]
        );
        const out = {
          id: mr.insertId,
          threadId: Number(r.insertId),
          senderType: 'user',
          senderName: req.user.username,
          message: initialMessage,
          createdAt: new Date().toISOString()
        };
        if (io) {
          io.to('support-thread-' + r.insertId).emit('support_message', out);
          io.to('support-admins').emit('support_message', { ...out, userId: req.user.id, username: req.user.username });
        }
        forwardUserSupportToTelegram({
          threadId: r.insertId,
          userId: req.user.id,
          username: req.user.username,
          subject,
          message: initialMessage
        }).catch(() => {});
      }
      res.json({ ok: true, thread });
    } catch (e) {
      console.error('support create', e);
      res.status(500).json({ error: 'Server error' });
    }
  });
  app.get('/api/support/threads/:id/messages', userAuth, async (req, res) => {
    try {
      const [[t]] = await pool.query('SELECT id FROM support_threads WHERE id=? AND user_id=?', [req.params.id, req.user.id]);
      if (!t) return res.status(404).json({ error: 'Support conversation not found' });
      const [rows] = await pool.query(
        'SELECT id,thread_id AS threadId,sender_type AS senderType,sender_name AS senderName,message,created_at AS createdAt FROM support_messages WHERE thread_id=? ORDER BY id ASC LIMIT 500',
        [t.id]
      );
      await pool.query("UPDATE support_messages SET read_at=NOW() WHERE thread_id=? AND sender_type='admin' AND read_at IS NULL", [t.id]);
      res.json({ messages: rows });
    } catch (e) {
      console.error('support messages', e);
      res.status(500).json({ error: 'Server error' });
    }
  });
  app.post('/api/support/threads/:id/messages', userAuth, async (req, res) => {
    try {
      const message = String((req.body && req.body.message) || '').trim();
      if (!message || message.length > 2000) {
        return res.status(400).json({ error: 'Message must be between 1 and 2000 characters' });
      }
      const [[t]] = await pool.query('SELECT id,status,subject FROM support_threads WHERE id=? AND user_id=?', [req.params.id, req.user.id]);
      if (!t) return res.status(404).json({ error: 'Support conversation not found' });
      if (t.status === 'closed') return res.status(409).json({ error: 'This support conversation is closed' });
      const [r] = await pool.query(
        'INSERT INTO support_messages(thread_id,sender_type,sender_id,sender_name,message) VALUES(?,?,?,?,?)',
        [t.id, 'user', req.user.id, req.user.username, message]
      );
      await pool.query('UPDATE support_threads SET last_message_at=NOW() WHERE id=?', [t.id]);
      const out = {
        id: r.insertId,
        threadId: Number(t.id),
        senderType: 'user',
        senderName: req.user.username,
        message,
        createdAt: new Date().toISOString()
      };
      if (io) {
        io.to('support-thread-' + t.id).emit('support_message', out);
        io.to('support-admins').emit('support_message', { ...out, userId: req.user.id, username: req.user.username });
      }
      forwardUserSupportToTelegram({
        threadId: t.id,
        userId: req.user.id,
        username: req.user.username,
        subject: t.subject,
        message
      }).catch(() => {});
      res.json({ ok: true, message: out });
    } catch (e) {
      console.error('support send', e);
      res.status(500).json({ error: 'Server error' });
    }
  });
  app.post('/api/support/threads/:id/read', userAuth, async (req, res) => {
    try {
      const [[t]] = await pool.query('SELECT id FROM support_threads WHERE id=? AND user_id=?', [req.params.id, req.user.id]);
      if (!t) return res.status(404).json({ error: 'Support conversation not found' });
      await pool.query("UPDATE support_messages SET read_at=NOW() WHERE thread_id=? AND sender_type='admin' AND read_at IS NULL", [t.id]);
      res.json({ ok: true });
    } catch (_) {
      res.status(500).json({ error: 'Server error' });
    }
  });

  // ---------- Referral / Invite Dashboard ----------
  app.get('/api/referral', userAuth, async (req, res) => {
    try {
      const S = await getSettings();
      const levels = S.referral_mode === 'multi'
        ? S.referral_levels
        : [{ level: 1, bonus: S.referral_bonus }];

      const [directRows] = await pool.query(
        'SELECT id,username,referral_paid AS firstDepositPaid,created_at AS createdAt FROM users WHERE referred_by=? ORDER BY id DESC LIMIT 50',
        [req.user.id]
      );

      // Compute level-by-level network counts up to 5 levels safely
      const levelCounts = [];
      let frontier = [req.user.id];
      const seen = new Set([req.user.id]);
      let teamCount = 0;
      const maxDepth = Math.max(levels.length, 1);
      for (let lvl = 1; lvl <= maxDepth; lvl++) {
        if (!frontier.length) {
          levelCounts.push({ level: lvl, count: 0 });
          continue;
        }
        const [children] = await pool.query(
          'SELECT id FROM users WHERE referred_by IN (?)',
          [frontier]
        );
        const nextFrontier = [];
        for (const row of children) {
          if (!seen.has(row.id)) {
            seen.add(row.id);
            nextFrontier.push(row.id);
          }
        }
        levelCounts.push({ level: lvl, count: nextFrontier.length });
        teamCount += nextFrontier.length;
        frontier = nextFrontier;
      }

      const [[{ earned }]] = await pool.query(
        'SELECT COALESCE(SUM(amount),0) AS earned FROM referral_commissions WHERE earner_id=?',
        [req.user.id]
      );
      const [recentCommissions] = await pool.query(
        `SELECT rc.id,rc.level,rc.amount,rc.source,rc.created_at AS createdAt,u.username AS fromUsername
         FROM referral_commissions rc
         LEFT JOIN users u ON u.id=rc.from_user_id
         WHERE rc.earner_id=?
         ORDER BY rc.id DESC LIMIT 30`,
        [req.user.id]
      );

      const bonusText = S.signup_bonus > 0 ? `Get ৳${S.signup_bonus} signup bonus! ` : '';
      res.json({
        referralCode: req.user.referral_code,
        inviteMessage: `Join Ludo Arena with my referral code ${req.user.referral_code}! ${bonusText}Play Ludo & win real prizes.`,
        referralMode: S.referral_mode,
        referralOn: S.referral_on,
        referralBonusType: S.referral_bonus_type,
        signupBonus: S.signup_bonus,
        referralBonus: S.referral_bonus,
        levels,
        directCount: directRows.length,
        teamCount,
        levelCounts,
        totalEarned: round2(earned || 0),
        recentReferrals: directRows.map(x => ({
          id: x.id,
          username: x.username,
          firstDepositPaid: Boolean(x.firstDepositPaid),
          createdAt: x.createdAt
        })),
        recentCommissions: recentCommissions.map(x => ({
          id: x.id,
          level: Number(x.level),
          amount: Number(x.amount),
          source: x.source,
          fromUsername: x.fromUsername || 'Player',
          createdAt: x.createdAt
        }))
      });
    } catch (e) {
      console.error('referral', e);
      res.status(500).json({ error: 'Server error' });
    }
  });

  // ---------- Wallet ----------
  app.get('/api/wallet', userAuth, async (req, res) => {
    try {
      const S = await getSettings();
      const [[{ n }]] = await pool.query("SELECT COUNT(*) n FROM deposits WHERE user_id=? AND status='approved'", [req.user.id]);
      const [[{ refs }]] = await pool.query('SELECT COUNT(*) refs FROM users WHERE referred_by=?', [req.user.id]);
      const [[{ earned }]] = await pool.query(
        'SELECT COALESCE(SUM(amount),0) AS earned FROM referral_commissions WHERE earner_id=?',
        [req.user.id]
      );
      const levels = S.referral_mode === 'multi' ? S.referral_levels : [{ level: 1, bonus: S.referral_bonus }];
      res.json({
        balance: Number(req.user.coins),
        coins: Number(req.user.coins),
        signupBonus: S.signup_bonus,
        referralCode: req.user.referral_code,
        referralBonus: S.referral_bonus,
        referralCount: refs,
        referralOn: S.referral_on,
        referralMode: S.referral_mode,
        referralBonusType: S.referral_bonus_type,
        referralLevels: levels,
        referralTotalEarned: round2(earned || 0),
        minDeposit: S.min_deposit,
        maxDeposit: S.max_deposit,
        minWithdraw: S.min_withdraw,
        maxWithdraw: S.max_withdraw,
        payAccounts: S.pay_accounts,
        withdrawMethods: S.withdraw_methods,
        withdrawMethodItems: S.withdraw_method_items,
        canWithdraw: !S.withdraw_requires_deposit || n > 0,
        withdrawRequiresDeposit: !!S.withdraw_requires_deposit,
        notice: S.notice
      });
    } catch (e) {
      console.error('wallet', e);
      res.status(500).json({ error: 'Server error' });
    }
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
      const amt = num(body.amount);
      if (!configuredAccount) return res.status(400).json({ error: 'Invalid payment method' });
      if (!PHONE.test(String(senderNumber || '').trim())) return res.status(400).json({ error: 'Invalid sender number' });
      if (!/^[A-Za-z0-9]{6,20}$/.test(String(trxId || '').trim())) return res.status(400).json({ error: 'Invalid TrxID' });
      if (!(amt >= S.min_deposit && amt <= S.max_deposit)) {
        return res.status(400).json({ error: `Amount must be between ${S.min_deposit} and ${S.max_deposit}` });
      }
      const [[{ p }]] = await pool.query("SELECT COUNT(*) p FROM deposits WHERE user_id=? AND status='pending'", [req.user.id]);
      if (p >= 5) return res.status(429).json({ error: 'Too many pending deposits, please wait for approval' });
      const [r] = await pool.query(
        'INSERT INTO deposits(user_id,method,sender,trx_id,amount) VALUES(?,?,?,?,?)',
        [req.user.id, method, String(senderNumber).trim(), String(trxId).trim().toUpperCase(), amt]
      );
      res.json({ ok: true, id: r.insertId, status: 'pending' });
    } catch (e) {
      if (e.code === 'ER_DUP_ENTRY') return res.status(409).json({ error: 'This TrxID was already submitted' });
      console.error('deposit', e);
      res.status(500).json({ error: 'Server error' });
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
      if (!(amt >= S.min_withdraw && amt <= S.max_withdraw)) {
        return res.status(400).json({ error: `Amount must be between ${S.min_withdraw} and ${S.max_withdraw}` });
      }
      if (S.withdraw_requires_deposit) {
        const [[{ n }]] = await pool.query("SELECT COUNT(*) n FROM deposits WHERE user_id=? AND status='approved'", [req.user.id]);
        if (!n) return res.status(403).json({ error: 'You need at least one approved deposit before withdrawing' });
      }
      const [[{ p }]] = await pool.query("SELECT COUNT(*) p FROM withdrawals WHERE user_id=? AND status='pending'", [req.user.id]);
      if (p >= 3) return res.status(429).json({ error: 'You already have pending withdrawals' });
      const out = await tx(async c => {
        const [r] = await c.query(
          'INSERT INTO withdrawals(user_id,method,number,amount) VALUES(?,?,?,?)',
          [req.user.id, method, String(number).trim(), amt]
        );
        const bal = await adjust(c, req.user.id, -amt, 'withdraw', 'w' + r.insertId, `Withdraw request ${method}`);
        return { id: r.insertId, balance: bal };
      });
      bus.emit('wallet', req.user.id);
      res.json({ ok: true, id: out.id, status: 'pending', balance: out.balance, coins: out.balance });
    } catch (e) {
      if (e.message === 'Insufficient balance') return res.status(400).json({ error: 'Not enough balance' });
      console.error('withdraw', e);
      res.status(500).json({ error: 'Server error' });
    }
  });

  app.get(['/api/history', '/api/wallet/history'], userAuth, async (req, res) => {
    try {
      const id = req.user.id;
      const [transactions] = await pool.query(
        'SELECT id,type,amount,balance_after AS balanceAfter,note,created_at AS createdAt FROM wallet_tx WHERE user_id=? ORDER BY id DESC LIMIT 50',
        [id]
      );
      const [deposits] = await pool.query(
        'SELECT id,method,trx_id AS trxId,amount,status,admin_note AS note,created_at AS createdAt FROM deposits WHERE user_id=? ORDER BY id DESC LIMIT 20',
        [id]
      );
      const [withdrawals] = await pool.query(
        'SELECT id,method,number,amount,status,admin_note AS note,created_at AS createdAt FROM withdrawals WHERE user_id=? ORDER BY id DESC LIMIT 20',
        [id]
      );
      res.json({ transactions, deposits, withdrawals });
    } catch (e) {
      console.error('history', e);
      res.status(500).json({ error: 'Server error' });
    }
  });

  return { SECRET };
};
