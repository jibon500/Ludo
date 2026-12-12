const fs = require('fs');
const path = require('path');
const jwt = require('jsonwebtoken');
const crypto = require('crypto');
const SECRET = require('./secret');
const { pool, bus, round2, getSettings, saveSettings, adjust, tx, distributeReferralRewards } = require('./db');
const {
  verifyAndConnectTelegram,
  disconnectTelegram,
  sendTelegramTestMessage,
  getTelegramStatus
} = require('./telegram');

const sha = s => crypto.createHash('sha256').update(String(s)).digest();
const same = (a, b) => crypto.timingSafeEqual(sha(a), sha(b));
const num = v => {
  const n = Number(v);
  return Number.isFinite(n) ? round2(n) : NaN;
};
const clip = (s, n) => String(s || '').slice(0, n);

module.exports = function (app, { activeRooms, activeRoomsList, io } = {}) {
  const fails = new Map();
  const ipOf = req => req.headers['cf-connecting-ip'] || req.ip;

  app.post('/api/admin/login', (req, res) => {
    if (!process.env.ADMIN_USER || !process.env.ADMIN_PASS) {
      return res.status(503).json({ error: 'Admin is disabled: set ADMIN_USER and ADMIN_PASS in .env' });
    }
    const ip = ipOf(req);
    const f = fails.get(ip);
    if (f && f.n >= 5 && Date.now() < f.until) {
      return res.status(429).json({ error: 'Too many attempts, try again later' });
    }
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
    } catch (_) {
      res.status(401).json({ error: 'Unauthorized' });
    }
  };

  const wrap = fn => async (req, res) => {
    try {
      await fn(req, res);
    } catch (e) {
      console.error('admin', e);
      res.status(500).json({ error: e.message || 'Server error' });
    }
  };
  const A = '/api/admin';

  async function notifyUser(uid, title, body, type = 'info', link = null) {
    const [nr] = await pool.query(
      'INSERT INTO notifications(user_id,title,body,type,link) VALUES(?,?,?,?,?)',
      [uid, clip(title, 120), clip(body, 500), clip(type, 32), link ? clip(link, 200) : null]
    );
    const notification = {
      id: nr.insertId,
      title: clip(title, 120),
      body: clip(body, 500),
      type: clip(type, 32),
      link,
      readAt: null,
      createdAt: new Date().toISOString()
    };
    if (io) io.to('u' + uid).emit('notification', notification);
    return notification;
  }

  // ---------- Dashboard ----------
  app.get(A + '/stats', auth, wrap(async (req, res) => {
    const q = async sql => (await pool.query(sql))[0][0];
    const u = await q('SELECT COUNT(*) users, SUM(banned) banned, COALESCE(SUM(coins),0) balances FROM users');
    const d = await q("SELECT COALESCE(SUM(CASE WHEN status='approved' THEN amount END),0) approved, COALESCE(SUM(CASE WHEN status='pending' THEN amount END),0) pendingAmt, SUM(status='pending') pending FROM deposits");
    const w = await q("SELECT COALESCE(SUM(CASE WHEN status='paid' THEN amount END),0) paid, COALESCE(SUM(CASE WHEN status='pending' THEN amount END),0) pendingAmt, SUM(status='pending') pending FROM withdrawals");
    const m = await q('SELECT COUNT(*) matches, COALESCE(SUM(commission),0) commission FROM matches');
    const mt = await q('SELECT COALESCE(SUM(commission),0) commission, COUNT(*) matches FROM matches WHERE DATE(created_at)=CURDATE()');
    const sup = await q("SELECT SUM(status='open') openThreads FROM support_threads");
    const supUnread = await q("SELECT COUNT(*) unread FROM support_messages WHERE sender_type='user' AND read_at IS NULL");
    const tierStats = await q("SELECT COUNT(*) activeTiers FROM tiers WHERE active=1 AND fee > 0 AND commission_type='percent' AND commission_value > 0");
    res.json({
      users: Number(u.users || 0),
      banned: Number(u.banned || 0),
      balances: Number(u.balances || 0),
      depositsApproved: Number(d.approved || 0),
      depositsPending: Number(d.pending || 0),
      depositsPendingAmount: Number(d.pendingAmt || 0),
      withdrawPaid: Number(w.paid || 0),
      withdrawPending: Number(w.pending || 0),
      withdrawPendingAmount: Number(w.pendingAmt || 0),
      matches: Number(m.matches || 0),
      commissionTotal: Number(m.commission || 0),
      commissionToday: Number(mt.commission || 0),
      matchesToday: Number(mt.matches || 0),
      activeRooms: activeRooms ? activeRooms() : 0,
      openSupportThreads: Number(sup.openThreads || 0),
      unreadSupportMessages: Number(supUnread.unread || 0),
      activeTiers: Number(tierStats.activeTiers || 0)
    });
  }));

  app.get(A + '/rooms', auth, wrap(async (req, res) => {
    res.json(activeRoomsList ? activeRoomsList() : []);
  }));

  // ---------- Deposits ----------
  app.get(A + '/deposits', auth, wrap(async (req, res) => {
    const st = ['pending', 'approved', 'rejected'].includes(String(req.query.status)) ? String(req.query.status) : null;
    const [rows] = await pool.query(
      `SELECT d.*, u.username FROM deposits d JOIN users u ON u.id=d.user_id ${st ? 'WHERE d.status=?' : ''} ORDER BY d.id DESC LIMIT 250`,
      st ? [st] : []
    );
    res.json(rows);
  }));

  app.post(A + '/deposits/:id/approve', auth, wrap(async (req, res) => {
    const S = await getSettings();
    let uid, amt, method, depositorName = '';
    let refPayouts = [];
    await tx(async c => {
      const [[d]] = await c.query('SELECT * FROM deposits WHERE id=? FOR UPDATE', [req.params.id]);
      if (!d) throw new Error('Not found');
      if (d.status !== 'pending') throw new Error('Already ' + d.status);
      uid = d.user_id;
      amt = Number(d.amount);
      method = d.method;
      await c.query("UPDATE deposits SET status='approved', updated_at=NOW(), admin_note=? WHERE id=?", [
        clip(req.body && req.body.note, 200),
        d.id
      ]);
      await adjust(c, uid, amt, 'deposit', 'd' + d.id, `Deposit ${d.method} ${d.trx_id}`);
      const [[u]] = await c.query('SELECT referred_by, referral_paid, username FROM users WHERE id=? FOR UPDATE', [uid]);
      depositorName = (u && u.username) || 'Player';
      if (S.referral_on === 'first_deposit' && u && u.referred_by && !u.referral_paid) {
        refPayouts = await distributeReferralRewards(c, {
          triggerUserId: uid,
          triggerUsername: depositorName,
          source: 'first_deposit',
          baseAmount: amt,
          settings: S
        });
      }
    });
    bus.emit('wallet', uid);
    await notifyUser(uid, 'Deposit Approved', `৳${amt} via ${method} has been credited to your wallet.`, 'deposit', '/wallet');
    for (const p of refPayouts) {
      bus.emit('wallet', p.earnerId);
      await notifyUser(
        p.earnerId,
        `Level ${p.level} Referral Commission!`,
        `You earned ৳${p.amount} from ${depositorName}'s first deposit!`,
        'referral',
        '/invite'
      );
    }
    res.json({ ok: true });
  }));

  app.post(A + '/deposits/:id/reject', auth, wrap(async (req, res) => {
    const note = clip(req.body && req.body.note, 200);
    const [[d]] = await pool.query("SELECT id,user_id,amount,method FROM deposits WHERE id=? AND status='pending'", [req.params.id]);
    if (!d) return res.status(400).json({ error: 'Not pending' });
    await pool.query("UPDATE deposits SET status='rejected', updated_at=NOW(), admin_note=? WHERE id=?", [note, d.id]);
    await notifyUser(
      d.user_id,
      'Deposit Rejected',
      `Your ৳${Number(d.amount)} ${d.method} deposit was rejected.${note ? ' Reason: ' + note : ''}`,
      'deposit',
      '/wallet'
    );
    res.json({ ok: true });
  }));

  // ---------- Withdrawals ----------
  app.get(A + '/withdrawals', auth, wrap(async (req, res) => {
    const st = ['pending', 'paid', 'rejected'].includes(String(req.query.status)) ? String(req.query.status) : null;
    const [rows] = await pool.query(
      `SELECT w.*, u.username FROM withdrawals w JOIN users u ON u.id=w.user_id ${st ? 'WHERE w.status=?' : ''} ORDER BY w.id DESC LIMIT 250`,
      st ? [st] : []
    );
    res.json(rows);
  }));

  app.post(A + '/withdrawals/:id/paid', auth, wrap(async (req, res) => {
    const note = clip(req.body && req.body.note, 200);
    const [[w]] = await pool.query("SELECT id,user_id,amount,method FROM withdrawals WHERE id=? AND status='pending'", [req.params.id]);
    if (!w) return res.status(400).json({ error: 'Not pending' });
    await pool.query("UPDATE withdrawals SET status='paid', updated_at=NOW(), admin_note=? WHERE id=?", [note, w.id]);
    await notifyUser(
      w.user_id,
      'Withdrawal Paid',
      `Your withdrawal of ৳${Number(w.amount)} via ${w.method} has been paid.${note ? ' Ref: ' + note : ''}`,
      'withdraw',
      '/wallet'
    );
    res.json({ ok: true });
  }));

  app.post(A + '/withdrawals/:id/reject', auth, wrap(async (req, res) => {
    const note = clip(req.body && req.body.note, 200);
    let uid, amt, method;
    await tx(async c => {
      const [[w]] = await c.query('SELECT * FROM withdrawals WHERE id=? FOR UPDATE', [req.params.id]);
      if (!w) throw new Error('Not found');
      if (w.status !== 'pending') throw new Error('Already ' + w.status);
      uid = w.user_id;
      amt = Number(w.amount);
      method = w.method;
      await c.query("UPDATE withdrawals SET status='rejected', updated_at=NOW(), admin_note=? WHERE id=?", [note, w.id]);
      await adjust(c, uid, amt, 'withdraw_refund', 'w' + w.id, 'Withdraw rejected');
    });
    bus.emit('wallet', uid);
    await notifyUser(
      uid,
      'Withdrawal Rejected & Refunded',
      `৳${amt} (${method}) was refunded to your wallet.${note ? ' Reason: ' + note : ''}`,
      'withdraw',
      '/wallet'
    );
    res.json({ ok: true });
  }));

  // ---------- Users (Search, Balance Adjust, Ban, Delete) ----------
  app.get(A + '/users', auth, wrap(async (req, res) => {
    const q = '%' + String(req.query.q || '').replace(/[%_]/g, '') + '%';
    const [rows] = await pool.query(
      `SELECT u.id,u.username,u.email,u.coins,u.banned,u.referral_code,u.created_at,
      (SELECT COUNT(*) FROM users r WHERE r.referred_by=u.id) AS referrals,
      (SELECT COALESCE(SUM(amount),0) FROM deposits d WHERE d.user_id=u.id AND d.status='approved') AS deposited,
      (SELECT COALESCE(SUM(amount),0) FROM withdrawals w WHERE w.user_id=u.id AND w.status='paid') AS withdrawn
      FROM users u WHERE u.username LIKE ? OR COALESCE(u.email,'') LIKE ? ORDER BY u.id DESC LIMIT 150`,
      [q, q]
    );
    res.json(rows);
  }));

  app.post(A + '/users/:id/ban', auth, wrap(async (req, res) => {
    const banned = req.body && req.body.banned ? 1 : 0;
    const uid = Number(req.params.id);
    await pool.query('UPDATE users SET banned=? WHERE id=?', [banned, uid]);
    if (banned && io) io.in('u' + uid).disconnectSockets(true);
    res.json({ ok: true });
  }));

  app.post(A + '/users/:id/adjust', auth, wrap(async (req, res) => {
    const uid = Number(req.params.id);
    const amt = num(req.body && req.body.amount);
    const note = clip(req.body && req.body.note, 150);
    if (!amt || !note) return res.status(400).json({ error: 'Amount and note are required' });
    let bal;
    try {
      bal = await tx(c => adjust(c, uid, amt, 'admin_adjust', 'admin', note));
    } catch (e) {
      return res.status(400).json({ error: e.message });
    }
    bus.emit('wallet', uid);
    await notifyUser(uid, 'Wallet Adjusted', `Admin ${amt >= 0 ? 'added' : 'deducted'} ৳${Math.abs(amt)}. Note: ${note}`, 'system', '/wallet');
    res.json({ ok: true, balance: bal });
  }));

  app.delete(A + '/users/:id', auth, wrap(async (req, res) => {
    const uid = Number(req.params.id);
    if (!Number.isInteger(uid) || uid <= 0) return res.status(400).json({ error: 'Invalid user ID' });

    const [[held]] = await pool.query("SELECT COUNT(*) n FROM holds WHERE user_id=? AND status='held'", [uid]);
    if (Number(held.n) > 0) {
      return res.status(409).json({ error: 'Cannot delete user while they have an active held match.' });
    }

    const deleted = await tx(async c => {
      const [[u]] = await c.query('SELECT id FROM users WHERE id=? FOR UPDATE', [uid]);
      if (!u) return false;
      await c.query('UPDATE users SET referred_by=NULL WHERE referred_by=?', [uid]);
      await c.query('DELETE FROM referral_commissions WHERE earner_id=? OR from_user_id=?', [uid, uid]);
      await c.query('DELETE FROM password_resets WHERE user_id=?', [uid]);
      await c.query('DELETE FROM notifications WHERE user_id=?', [uid]);
      await c.query('DELETE m FROM support_messages m JOIN support_threads t ON t.id=m.thread_id WHERE t.user_id=?', [uid]);
      await c.query('DELETE FROM support_threads WHERE user_id=?', [uid]);
      await c.query('DELETE FROM gift_transactions WHERE sender_id=?', [uid]);
      await c.query('DELETE FROM wallet_tx WHERE user_id=?', [uid]);
      await c.query('DELETE FROM deposits WHERE user_id=?', [uid]);
      await c.query('DELETE FROM withdrawals WHERE user_id=?', [uid]);
      await c.query('DELETE FROM holds WHERE user_id=?', [uid]);
      await c.query('DELETE FROM users WHERE id=?', [uid]);
      return true;
    });
    if (!deleted) return res.status(404).json({ error: 'User not found' });
    if (io) io.in('u' + uid).disconnectSockets(true);
    res.json({ ok: true });
  }));

  // ---------- Notifications (Broadcast + History + Delete) ----------
  app.get(A + '/notifications', auth, wrap(async (req, res) => {
    const q = '%' + String(req.query.q || '').replace(/[%_]/g, '') + '%';
    const type = String(req.query.type || '').trim();
    const where = ['(u.username LIKE ? OR n.title LIKE ? OR n.body LIKE ?)'];
    const args = [q, q, q];
    if (type) {
      where.push('n.type=?');
      args.push(type);
    }
    const [rows] = await pool.query(
      `SELECT n.*, u.username FROM notifications n JOIN users u ON u.id=n.user_id WHERE ${where.join(' AND ')} ORDER BY n.id DESC LIMIT 250`,
      args
    );
    res.json(rows);
  }));

  app.post(A + '/notifications/broadcast', auth, wrap(async (req, res) => {
    const b = req.body || {};
    const target = String(b.target || 'all').toLowerCase();
    const usernameOrId = String(b.username || b.userId || '').trim();
    const title = clip(b.title, 120).trim();
    const body = clip(b.body, 500).trim();
    const type = clip(b.type || 'info', 32).trim() || 'info';
    if (!title || !body) return res.status(400).json({ error: 'Title and message body are required' });

    let recipients = [];
    if (target === 'user') {
      if (!usernameOrId) return res.status(400).json({ error: 'Enter a username or user ID' });
      const [rows] = await pool.query(
        'SELECT id FROM users WHERE username=? OR id=? LIMIT 1',
        [usernameOrId, Number(usernameOrId) || -1]
      );
      if (!rows.length) return res.status(404).json({ error: 'Target user not found' });
      recipients = rows;
    } else {
      const [rows] = await pool.query('SELECT id FROM users WHERE banned=0');
      recipients = rows;
    }

    for (const u of recipients) {
      await notifyUser(u.id, title, body, type, null);
    }
    res.json({ ok: true, sentCount: recipients.length });
  }));

  app.delete(A + '/notifications/:id', auth, wrap(async (req, res) => {
    await pool.query('DELETE FROM notifications WHERE id=?', [req.params.id]);
    res.json({ ok: true });
  }));

  // ---------- Live support inbox ----------
  app.get(A + '/support/threads', auth, wrap(async (req, res) => {
    const status = ['open', 'closed'].includes(String(req.query.status)) ? String(req.query.status) : null;
    const [rows] = await pool.query(
      `SELECT t.id,t.user_id AS userId,u.username,t.subject,t.status,t.last_message_at AS lastMessageAt,t.created_at AS createdAt,
      (SELECT message FROM support_messages m WHERE m.thread_id=t.id ORDER BY m.id DESC LIMIT 1) AS lastMessage,
      (SELECT COUNT(*) FROM support_messages m WHERE m.thread_id=t.id AND m.sender_type='user' AND m.read_at IS NULL) AS unread
      FROM support_threads t JOIN users u ON u.id=t.user_id ${status ? 'WHERE t.status=?' : ''} ORDER BY t.last_message_at DESC LIMIT 200`,
      status ? [status] : []
    );
    res.json({ threads: rows });
  }));

  app.get(A + '/support/threads/:id/messages', auth, wrap(async (req, res) => {
    const [[t]] = await pool.query('SELECT id FROM support_threads WHERE id=?', [req.params.id]);
    if (!t) return res.status(404).json({ error: 'Support conversation not found' });
    const [rows] = await pool.query(
      'SELECT id,thread_id AS threadId,sender_type AS senderType,sender_id AS senderId,sender_name AS senderName,message,created_at AS createdAt FROM support_messages WHERE thread_id=? ORDER BY id ASC LIMIT 500',
      [t.id]
    );
    await pool.query("UPDATE support_messages SET read_at=NOW() WHERE thread_id=? AND sender_type='user' AND read_at IS NULL", [t.id]);
    res.json({ messages: rows });
  }));

  app.post(A + '/support/threads/:id/messages', auth, wrap(async (req, res) => {
    const message = clip(req.body && req.body.message, 2000).trim();
    if (!message) return res.status(400).json({ error: 'Message is required' });
    const [[t]] = await pool.query(
      'SELECT t.id,t.user_id,u.username,t.status FROM support_threads t JOIN users u ON u.id=t.user_id WHERE t.id=?',
      [req.params.id]
    );
    if (!t) return res.status(404).json({ error: 'Support conversation not found' });
    if (t.status === 'closed') return res.status(409).json({ error: 'This support conversation is closed' });
    const [r] = await pool.query(
      "INSERT INTO support_messages(thread_id,sender_type,sender_id,sender_name,message) VALUES(?, 'admin', NULL, 'Support', ?)",
      [t.id, message]
    );
    await pool.query('UPDATE support_threads SET last_message_at=NOW() WHERE id=?', [t.id]);
    const out = {
      id: r.insertId,
      threadId: Number(t.id),
      senderType: 'admin',
      senderName: 'Support',
      message,
      createdAt: new Date().toISOString()
    };
    const notification = await notifyUser(t.user_id, 'Support replied', message.slice(0, 450), 'support', '/support/' + t.id);
    if (io) {
      io.to('support-thread-' + t.id).emit('support_message', out);
      io.to('u' + t.user_id).emit('support_message', out);
      io.to('u' + t.user_id).emit('notification', notification);
    }
    res.json({ ok: true, message: out });
  }));

  app.post(A + '/support/threads/:id/close', auth, wrap(async (req, res) => {
    const [r] = await pool.query("UPDATE support_threads SET status='closed' WHERE id=? AND status='open'", [req.params.id]);
    if (!r.affectedRows) return res.status(400).json({ error: 'Conversation is not open' });
    const [[t]] = await pool.query('SELECT user_id FROM support_threads WHERE id=?', [req.params.id]);
    if (io && t) io.to('support-thread-' + req.params.id).emit('support_closed', { threadId: Number(req.params.id) });
    res.json({ ok: true });
  }));

  app.post(A + '/support/threads/:id/reopen', auth, wrap(async (req, res) => {
    const [r] = await pool.query("UPDATE support_threads SET status='open' WHERE id=? AND status='closed'", [req.params.id]);
    if (!r.affectedRows) return res.status(400).json({ error: 'Conversation is already open' });
    res.json({ ok: true });
  }));

  // ---------- Payment Method Image Upload ----------
  app.post(A + '/upload-payment-image', auth, wrap(async (req, res) => {
    const dataUrl = String((req.body && req.body.dataUrl) || '').trim();
    const match = dataUrl.match(/^data:image\/(png|jpeg|jpg|webp|gif);base64,([A-Za-z0-9+/=]+)$/i);
    if (!match) {
      return res.status(400).json({ error: 'Please select a valid PNG, JPG, WEBP, or GIF image.' });
    }
    const ext = match[1].toLowerCase() === 'jpeg' ? 'jpg' : match[1].toLowerCase();
    const buf = Buffer.from(match[2], 'base64');
    if (!buf.length || buf.length > 3 * 1024 * 1024) {
      return res.status(400).json({ error: 'Image size must be under 3 MB.' });
    }
    const dir = path.join(__dirname, 'uploads', 'payments');
    fs.mkdirSync(dir, { recursive: true });
    const filename = `pay_${Date.now()}_${crypto.randomBytes(4).toString('hex')}.${ext}`;
    fs.writeFileSync(path.join(dir, filename), buf);
    res.json({ ok: true, imageUrl: `/uploads/payments/${filename}` });
  }));

  // ---------- Telegram Support Bot Integration ----------
  app.get(A + '/telegram', auth, wrap(async (req, res) => {
    res.json(await getTelegramStatus());
  }));
  app.post(A + '/telegram/connect', auth, wrap(async (req, res) => {
    const b = req.body || {};
    const status = await verifyAndConnectTelegram({
      botToken: b.botToken,
      botUsername: b.botUsername,
      adminChatId: b.adminChatId
    });
    res.json({ ok: true, telegram: status });
  }));
  app.post(A + '/telegram/test', auth, wrap(async (req, res) => {
    await sendTelegramTestMessage();
    res.json({ ok: true });
  }));
  app.post(A + '/telegram/disconnect', auth, wrap(async (req, res) => {
    const status = await disconnectTelegram();
    res.json({ ok: true, telegram: status });
  }));

  // ---------- Settings ----------
  app.get(A + '/settings', auth, wrap(async (req, res) => res.json(await getSettings())));
  app.put(A + '/settings', auth, wrap(async (req, res) => {
    const b = req.body || {};
    const out = {};
    for (const k of ['signup_bonus', 'referral_bonus', 'min_deposit', 'max_deposit', 'min_withdraw', 'max_withdraw']) {
      if (k in b) {
        const n = num(b[k]);
        if (!(n >= 0)) return res.status(400).json({ error: k + ' must be 0 or more' });
        out[k] = n;
      }
    }
    if ('min_commission_percent' in b) {
      const pct = num(b.min_commission_percent);
      if (!(pct > 0 && pct <= 50)) {
        return res.status(400).json({ error: 'Minimum admin commission % must be between 0.5% and 50%' });
      }
      out.min_commission_percent = pct;
    }
    if ('referral_on' in b) {
      if (!['signup', 'first_deposit'].includes(b.referral_on)) return res.status(400).json({ error: 'Bad referral_on' });
      out.referral_on = b.referral_on;
    }
    if ('referral_mode' in b) {
      if (!['single', 'multi'].includes(b.referral_mode)) return res.status(400).json({ error: 'referral_mode must be single or multi' });
      out.referral_mode = b.referral_mode;
    }
    if ('referral_bonus_type' in b) {
      if (!['fixed', 'percent'].includes(b.referral_bonus_type)) return res.status(400).json({ error: 'referral_bonus_type must be fixed or percent' });
      out.referral_bonus_type = b.referral_bonus_type;
    }
    if ('referral_levels' in b) {
      if (!Array.isArray(b.referral_levels)) return res.status(400).json({ error: 'referral_levels must be a list' });
      const lvls = b.referral_levels
        .slice(0, 5)
        .map((x, idx) => ({
          level: idx + 1,
          bonus: Math.max(0, round2(Number(x && x.bonus) || 0))
        }));
      if (lvls.length) {
        out.referral_levels = lvls;
        if (!('referral_bonus' in out)) out.referral_bonus = lvls[0].bonus;
      }
    }
    if ('withdraw_requires_deposit' in b) out.withdraw_requires_deposit = b.withdraw_requires_deposit ? 1 : 0;
    if ('notice' in b) out.notice = clip(b.notice, 300);
    if ('pay_accounts' in b) {
      if (!Array.isArray(b.pay_accounts)) return res.status(400).json({ error: 'pay_accounts must be a list' });
      out.pay_accounts = b.pay_accounts
        .slice(0, 10)
        .map(a => ({
          method: clip(a.method, 24).trim(),
          number: clip(a.number, 24).trim(),
          note: clip(a.note, 80).trim(),
          imageUrl: clip(a.imageUrl, 300).trim()
        }))
        .filter(a => a.method && a.number);
    }
    if ('withdraw_method_items' in b) {
      if (!Array.isArray(b.withdraw_method_items)) return res.status(400).json({ error: 'withdraw_method_items must be a list' });
      const items = b.withdraw_method_items
        .slice(0, 10)
        .map(x => ({
          method: clip(x && x.method, 24).trim(),
          note: clip(x && x.note, 80).trim(),
          imageUrl: clip(x && x.imageUrl, 300).trim()
        }))
        .filter(x => x.method);
      out.withdraw_method_items = items;
      out.withdraw_methods = items.map(x => x.method);
    } else if ('withdraw_methods' in b) {
      if (!Array.isArray(b.withdraw_methods)) return res.status(400).json({ error: 'withdraw_methods must be a list' });
      const prev = (await getSettings()).withdraw_method_items || [];
      const prevMap = new Map(prev.map(x => [String(x.method || '').toLowerCase(), x]));
      const names = b.withdraw_methods.slice(0, 10).map(x => clip(x, 24).trim()).filter(Boolean);
      out.withdraw_methods = names;
      out.withdraw_method_items = names.map(name => {
        const old = prevMap.get(name.toLowerCase());
        return old ? { ...old, method: name } : { method: name, note: '', imageUrl: '' };
      });
    }
    await saveSettings(out);
    res.json(await getSettings());
  }));

  // ---------- Game types (mandatory admin commission % on every tier) ----------
  const tierBody = (b, minPct) => {
    const t = {
      name: clip(b.name, 32).trim(),
      fee: num(b.fee),
      commission_type: 'percent',
      commission_value: num(b.commission_value),
      active: b.active ? 1 : 0,
      sort: parseInt(b.sort, 10) || 0
    };
    if (!t.name) return 'Name is required';
    if (!(t.fee > 0)) return 'Entry fee must be greater than 0 (free games are disabled)';
    if (!(t.commission_value >= minPct && t.commission_value <= 50)) {
      return `Admin commission % must be between ${minPct}% and 50%`;
    }
    return t;
  };

  app.get(A + '/tiers', auth, wrap(async (req, res) => res.json((await pool.query('SELECT * FROM tiers ORDER BY sort,fee'))[0])));
  app.post(A + '/tiers', auth, wrap(async (req, res) => {
    const S = await getSettings();
    const minPct = Math.max(0.5, Number(S.min_commission_percent) || 1);
    const t = tierBody(req.body || {}, minPct);
    if (typeof t === 'string') return res.status(400).json({ error: t });
    const [r] = await pool.query(
      'INSERT INTO tiers(name,fee,commission_type,commission_value,active,sort) VALUES(?,?,?,?,?,?)',
      [t.name, t.fee, t.commission_type, t.commission_value, t.active, t.sort]
    );
    res.json({ ok: true, id: r.insertId });
  }));
  app.put(A + '/tiers/:id', auth, wrap(async (req, res) => {
    const S = await getSettings();
    const minPct = Math.max(0.5, Number(S.min_commission_percent) || 1);
    const t = tierBody(req.body || {}, minPct);
    if (typeof t === 'string') return res.status(400).json({ error: t });
    await pool.query(
      'UPDATE tiers SET name=?,fee=?,commission_type=?,commission_value=?,active=?,sort=? WHERE id=?',
      [t.name, t.fee, t.commission_type, t.commission_value, t.active, t.sort, req.params.id]
    );
    res.json({ ok: true });
  }));
  app.delete(A + '/tiers/:id', auth, wrap(async (req, res) => {
    const [[{ cnt }]] = await pool.query('SELECT COUNT(*) cnt FROM tiers WHERE active=1');
    if (cnt <= 1) return res.status(400).json({ error: 'Keep at least one active tier.' });
    await pool.query('DELETE FROM tiers WHERE id=?', [req.params.id]);
    res.json({ ok: true });
  }));

  // ---------- Gifts catalog & history ----------
  app.get(A + '/gifts', auth, wrap(async (req, res) => res.json((await pool.query('SELECT * FROM gifts ORDER BY price,id'))[0])));
  app.post(A + '/gifts', auth, wrap(async (req, res) => {
    const name = clip(req.body && req.body.name, 32).trim();
    const icon = clip(req.body && req.body.icon, 16).trim() || '🎁';
    const price = num(req.body && req.body.price);
    if (!name || !(price > 0)) return res.status(400).json({ error: 'Gift name and price > 0 required' });
    const [r] = await pool.query('INSERT INTO gifts(name,icon,price) VALUES(?,?,?)', [name, icon, price]);
    res.json({ ok: true, id: r.insertId });
  }));
  app.put(A + '/gifts/:id', auth, wrap(async (req, res) => {
    const name = clip(req.body && req.body.name, 32).trim();
    const icon = clip(req.body && req.body.icon, 16).trim() || '🎁';
    const price = num(req.body && req.body.price);
    if (!name || !(price > 0)) return res.status(400).json({ error: 'Gift name and price > 0 required' });
    await pool.query('UPDATE gifts SET name=?,icon=?,price=? WHERE id=?', [name, icon, price, req.params.id]);
    res.json({ ok: true });
  }));
  app.delete(A + '/gifts/:id', auth, wrap(async (req, res) => {
    await pool.query('DELETE FROM gifts WHERE id=?', [req.params.id]);
    res.json({ ok: true });
  }));

  // ---------- Full Reports & History ----------
  app.get(A + '/matches', auth, wrap(async (req, res) => {
    const q = '%' + String(req.query.q || '').replace(/[%_]/g, '') + '%';
    const [rows] = await pool.query(
      'SELECT * FROM matches WHERE room_code LIKE ? OR tier_name LIKE ? OR COALESCE(winner_name,"") LIKE ? ORDER BY id DESC LIMIT 250',
      [q, q, q]
    );
    res.json(rows);
  }));

  app.get(A + '/gifts-history', auth, wrap(async (req, res) => {
    const [rows] = await pool.query(
      `SELECT gt.id,gt.room_code,gt.price,gt.created_at,u.username AS sender,g.name AS gift_name,g.icon AS gift_icon
       FROM gift_transactions gt
       JOIN users u ON u.id=gt.sender_id
       LEFT JOIN gifts g ON g.id=gt.gift_id
       ORDER BY gt.id DESC LIMIT 250`
    );
    res.json(rows);
  }));

  app.get(A + '/transactions', auth, wrap(async (req, res) => {
    const where = [];
    const args = [];
    if (req.query.user) {
      where.push('u.username LIKE ?');
      args.push('%' + String(req.query.user).replace(/[%_]/g, '') + '%');
    }
    if (req.query.type) {
      where.push('t.type=?');
      args.push(String(req.query.type));
    }
    const [rows] = await pool.query(
      `SELECT t.*, u.username FROM wallet_tx t JOIN users u ON u.id=t.user_id ${where.length ? 'WHERE ' + where.join(' AND ') : ''} ORDER BY t.id DESC LIMIT 300`,
      args
    );
    res.json(rows);
  }));
};
