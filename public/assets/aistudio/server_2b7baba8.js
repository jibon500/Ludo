require('dotenv').config();
const path = require('path');
const express = require('express'), http = require('http'), { Server } = require('socket.io'), jwt = require('jsonwebtoken');
const { pool, bus, round2, initDb, adjust, tx } = require('./db');

const app = express();
app.set('trust proxy', true);
app.use(express.json({ limit: '20kb' }));
const server = http.createServer(app);
const io = new Server(server, { cors: { origin: '*' } });
const SECRET = process.env.JWT_SECRET || 'change-me';

// ---------- Game state ----------
// token pos: -1 = base, 0..50 = main track (relative), 51..55 = home column, 56 = home
const START = [0, 13, 26, 39], SAFE = [0, 8, 13, 21, 26, 34, 39, 47], TURN_MS = 15000;
const rooms = new Map();      // code -> room
const userRoom = new Map();   // userId -> code of the unfinished room the user is in
const queues = new Map();     // tierId -> queued socket/user entries
const userQueue = new Map(); // userId -> tierId; prevents duplicate queue entries
const queueLocks = new Set(); // serialize matching per tier in this process
const MATCH_MIN_PLAYERS = Math.max(2, Math.min(4, Number(process.env.MATCH_MIN_PLAYERS || 2)));
const MATCH_WAIT_MS = Math.max(5000, Math.min(60000, Number(process.env.MATCH_WAIT_MS || 20000)));
const queueTimers = new Map();
const abs = (seat, p) => (START[seat] + p) % 52;

// Commission is taken from EACH player's entry fee (fixed amount or % of the fee).
const commissionPer = r => r.ctype === 'fixed' ? Math.min(r.cval, r.fee) : round2(r.fee * r.cval / 100);
const potOf = r => round2(r.fee * r.players.length);
const commissionOf = r => round2(commissionPer(r) * r.players.length);
const prizeOf = r => round2(potOf(r) - commissionOf(r));

const view = r => ({
  code: r.code, status: r.status, turn: r.turn, dice: r.dice, winner: r.winner, deadline: r.deadline,
  tierName: r.tierName, fee: r.fee, pot: potOf(r), commission: commissionOf(r), prize: prizeOf(r),
  players: r.players.map(p => ({ seat: p.seat, name: p.name, tokens: p.tokens, online: !!p.sid }))
});
const push = r => io.to(r.code).emit('state', view(r));
const movable = (r, p) => r.dice == null ? [] : [0, 1, 2, 3].filter(i => p.tokens[i] === -1 ? r.dice === 6 : p.tokens[i] + r.dice <= 56);

function arm(r) {
  clearTimeout(r.timer);
  if (r.status !== 'playing') return;
  const anyOnline = r.players.some(p => p.sid);
  r.deadline = Date.now() + TURN_MS;
  // if everybody has left, finish the game quickly on auto-play so the prize is always paid out
  r.timer = setTimeout(() => auto(r), anyOnline ? TURN_MS : 400);
}
function next(r, extra) {
  if (!extra) { r.turn = (r.turn + 1) % r.players.length; r.sixes = 0; }
  r.dice = null; arm(r); push(r);
}
function auto(r) {
  if (r.status !== 'playing') return;
  const p = r.players[r.turn];
  if (r.dice == null) roll(r, p);
  if (r.status === 'playing' && r.players[r.turn] === p && r.dice != null) {
    const m = movable(r, p); if (m.length) move(r, p, m[0]);
  }
}
function roll(r, p) {
  r.dice = 1 + Math.floor(Math.random() * 6);
  r.sixes = r.dice === 6 ? r.sixes + 1 : 0;
  if (r.sixes === 3) { r.dice = null; return next(r, false); }
  if (!movable(r, p).length) {
    clearTimeout(r.timer); push(r);
    r.timer = setTimeout(() => next(r, false), 1200);
    return;
  }
  push(r);
}
function move(r, p, i) {
  const d = r.dice, t = p.tokens[i];
  const np = p.tokens[i] = t === -1 ? 0 : t + d;
  let extra = d === 6;
  if (np <= 50 && !SAFE.includes(abs(p.seat, np))) {
    const a = abs(p.seat, np);
    for (const o of r.players) if (o !== p) o.tokens.forEach((x, k) => {
      if (x >= 0 && x <= 50 && abs(o.seat, x) === a) { o.tokens[k] = -1; extra = true; }
    });
  }
  if (np === 56) extra = true;
  if (p.tokens.every(x => x === 56)) return finish(r, p);
  next(r, extra);
}
function finish(r, p) {
  r.status = 'finished'; r.winner = p.name; r.winnerUid = p.uid; r.dice = null; clearTimeout(r.timer);
  r.players.forEach(x => { if (userRoom.get(x.uid) === r.code) userRoom.delete(x.uid); });
  push(r);
  settle(r);
  setTimeout(() => rooms.delete(r.code), 30 * 60 * 1000);   // keep the result visible for a while
}
function makeCode() {
  const c = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'; let s;
  do { s = ''; for (let i = 0; i < 5; i++) s += c[Math.floor(Math.random() * c.length)]; } while (rooms.has(s));
  return s;
}

// ---------- Money: entry fee hold / refund / prize payout ----------
async function charge(uid, r) {
  await tx(async c => {
    await adjust(c, uid, -r.fee, 'entry', r.code, `Entry fee ${r.tierName}`);
    await c.query('INSERT INTO holds(user_id,room_code,amount) VALUES(?,?,?)', [uid, r.code, r.fee]);
  });
  bus.emit('wallet', uid);
}
async function refund(uid, code) {
  const did = await tx(async c => {
    const [[h]] = await c.query("SELECT id,amount FROM holds WHERE user_id=? AND room_code=? AND status='held' LIMIT 1 FOR UPDATE", [uid, code]);
    if (!h) return false;
    await c.query("UPDATE holds SET status='refunded' WHERE id=?", [h.id]);
    await adjust(c, uid, Number(h.amount), 'refund', code, 'Entry fee refunded');
    return true;
  });
  if (did) bus.emit('wallet', uid);
}
async function refundRoom(r) {
  for (const p of r.players) { try { await refund(p.uid, r.code); } catch (e) { console.error('refund failed', r.code, p.uid, e.message); } }
}
async function settle(r) {
  if (r.settled) return; r.settled = true;
  try {
    const n = r.players.length, pot = potOf(r), comm = commissionOf(r), prize = prizeOf(r);
    await tx(async c => {
      if (r.fee > 0) {
        await c.query("UPDATE holds SET status='settled' WHERE room_code=? AND status='held'", [r.code]);
        if (prize > 0) await adjust(c, r.winnerUid, prize, 'win', r.code, `Won ${r.tierName}`);
      }
      await c.query('INSERT INTO matches(room_code,tier_name,fee,players,pot,commission,prize,winner_id,winner_name) VALUES(?,?,?,?,?,?,?,?,?)',
        [r.code, r.tierName, r.fee, n, pot, comm, prize, r.winnerUid, r.winner]);
    });
    bus.emit('wallet', r.winnerUid);
  } catch (e) {
    console.error('settle failed, retrying in 10s', r.code, e.message);
    r.settled = false; setTimeout(() => settle(r), 10000);
  }
}
// If the server restarts, rooms in memory are lost: give every held entry fee back.
async function refundAllHeld() {
  const [rows] = await pool.query("SELECT DISTINCT user_id, room_code FROM holds WHERE status='held'");
  for (const h of rows) { try { await refund(h.user_id, h.room_code); } catch (e) { console.error('startup refund failed', h, e.message); } }
  if (rows.length) console.log('Refunded', rows.length, 'held entry fees from before the restart');
}

// ---------- Automatic matchmaking ----------
function queueNotice(entry, event, data) {
  if (entry && entry.sid) io.to(entry.sid).emit(event, data);
}
function removeQueued(uid) {
  const tierId = userQueue.get(String(uid));
  if (tierId == null) return null;
  const q = queues.get(String(tierId)) || [];
  const idx = q.findIndex(x => String(x.uid) === String(uid));
  const [entry] = idx >= 0 ? q.splice(idx, 1) : [null];
  if (!q.length) {
    queues.delete(String(tierId));
    clearTimeout(queueTimers.get(String(tierId)));
    queueTimers.delete(String(tierId));
  }
  userQueue.delete(String(uid));
  return entry;
}
async function runMatchmaking(tierId) {
  const key = String(tierId);
  if (queueLocks.has(key)) return;
  queueLocks.add(key);
  try {
    const q = queues.get(key) || [];
    // Drop stale sockets and users who entered another game.
    for (let i = q.length - 1; i >= 0; i--) {
      const e = q[i];
      if (!io.sockets.sockets.has(e.sid) || activeRoomOf(e.uid)) {
        q.splice(i, 1); userQueue.delete(String(e.uid));
        queueNotice(e, 'matchmaking_error', { error: 'Queue entry expired. Please try again.' });
      }
    }
    if (q.length < MATCH_MIN_PLAYERS) return;
    const [[tier]] = await pool.query('SELECT * FROM tiers WHERE id=? AND active=1', [Number(key)]);
    if (!tier) {
      q.splice(0).forEach(e => { userQueue.delete(String(e.uid)); queueNotice(e, 'matchmaking_error', { error: 'This game tier is no longer available.' }); });
      return;
    }
    const selected = q.splice(0, Math.min(4, q.length));
    selected.forEach(e => userQueue.delete(String(e.uid)));
    if (q.length) queues.set(key, q); else queues.delete(key);
    const r = {
      code: makeCode(), players: [], status: 'waiting', turn: 0, dice: null, sixes: 0, winner: null,
      reserved: selected.length, settled: false, tierName: tier.name, fee: Number(tier.fee),
      ctype: tier.commission_type, cval: Number(tier.commission_value), matchmaking: true
    };
    rooms.set(r.code, r);
    selected.forEach(e => userRoom.set(e.uid, r.code));
    try {
      // Charge each selected user once; each charge is protected by a DB transaction.
      for (const e of selected) if (r.fee > 0) await charge(e.uid, r);
      for (const e of selected) {
        const socket = io.sockets.sockets.get(e.sid);
        if (!socket) throw new Error('A matched player disconnected');
        addPlayer(socket, r);
        queueNotice(e, 'match_found', { code: r.code, tierId: Number(key), tierName: r.tierName, fee: r.fee, players: selected.length });
      }
      r.reserved = 0;
      if (r.players.length < MATCH_MIN_PLAYERS) throw new Error('Not enough players to start');
      r.status = 'playing'; r.turn = 0; arm(r); push(r);
      io.to(r.code).emit('game_started', { code: r.code, state: view(r) });
    } catch (e) {
      console.error('matchmaking allocation failed', e.message);
      r.players.forEach(p => { userRoom.delete(p.uid); });
      selected.forEach(e => { userRoom.delete(e.uid); });
      for (const e of selected) { try { await refund(e.uid, r.code); } catch (re) { console.error('matchmaking refund failed', e.uid, re.message); } }
      rooms.delete(r.code);
      selected.forEach(e => queueNotice(e, 'matchmaking_error', { error: 'Match could not start. Any held entry fee was refunded.' }));
    }
  } catch (e) {
    console.error('matchmaking error', e.message);
  } finally {
    queueLocks.delete(key);
    const q = queues.get(key) || [];
    if (q.length >= MATCH_MIN_PLAYERS) setImmediate(() => runMatchmaking(key));
  }
}

// ---------- REST routes ----------
require('./api')(app, { io });
require('./admin')(app, { activeRooms: () => rooms.size, io });
app.use('/admin', express.static(path.join(__dirname, 'admin')));
app.get('/', (req, res) => res.json({ name: 'Ludo server', ok: true }));

bus.on('wallet', async uid => {
  try {
    const [[u]] = await pool.query('SELECT coins FROM users WHERE id=?', [uid]);
    if (u) io.to('u' + uid).emit('wallet', { coins: Number(u.coins), balance: Number(u.coins) });
  } catch (e) { }
});

// ---------- Sockets ----------
io.use(async (s, next) => {
  try {
    const d = jwt.verify(s.handshake.auth.token, SECRET);
    if (!d.id) throw new Error('not a user token');
    const [[u]] = await pool.query('SELECT id,username,banned FROM users WHERE id=?', [d.id]);
    if (!u || u.banned) throw new Error('blocked');
    s.user = { id: u.id, username: u.username }; next();
  } catch (e) { next(new Error('auth')); }
});

function addPlayer(s, r) {
  const p = { uid: s.user.id, name: s.user.username, seat: r.players.length, tokens: [-1, -1, -1, -1], sid: s.id };
  r.players.push(p); s.join(r.code); s.room = r.code; clearTimeout(r.cleanup); push(r);
}
function reattach(s, r, p) {
  p.sid = s.id; s.join(r.code); s.room = r.code; clearTimeout(r.cleanup); push(r);
}
function closeIfIdle(r) {
  if (!r.players.every(x => !x.sid) || r.reserved > 0) return;
  if (r.status === 'waiting') {
    rooms.delete(r.code); r.players.forEach(x => userRoom.delete(x.uid)); refundRoom(r);
  } else if (r.status === 'finished') rooms.delete(r.code);
  // 'playing' rooms keep auto-playing and are removed after they finish
}
const errText = e => e.message === 'Insufficient balance' ? 'Not enough balance' : 'Server error';
const activeRoomOf = uid => { const c = userRoom.get(uid); const r = c && rooms.get(c); if (r && r.status !== 'finished') return r; userRoom.delete(uid); return null; };

io.on('connection', s => {
  const ack = cb => typeof cb === 'function' ? cb : () => {};
  s.join('u' + s.user.id);
  s.on('support_join_thread', async (d, cb) => {
    try { const threadId = Number(d && d.threadId); const [[t]] = await pool.query('SELECT id FROM support_threads WHERE id=? AND user_id=?', [threadId, s.user.id]);
      if (!t) return typeof cb === 'function' && cb({ ok: false, error: 'Support conversation not found' });
      s.join('support-thread-' + threadId); if (typeof cb === 'function') cb({ ok: true });
    } catch (e) { if (typeof cb === 'function') cb({ ok: false, error: 'Server error' }); }
  });
  bus.emit('wallet', s.user.id);

  s.on('matchmaking_join', async (d, cb) => {
    try {
      const uid = s.user.id;
      const reply = typeof cb === 'function' ? cb : () => {};
      if (activeRoomOf(uid)) return reply({ ok: false, error: 'You are already in a game' });
      if (userQueue.has(String(uid))) return reply({ ok: false, error: 'Already searching for a match' });
      const tierId = Number(d && d.tierId);
      if (!Number.isInteger(tierId) || tierId <= 0) return reply({ ok: false, error: 'Invalid game tier' });
      const [[tier]] = await pool.query('SELECT id,name,fee FROM tiers WHERE id=? AND active=1', [tierId]);
      if (!tier) return reply({ ok: false, error: 'This game tier is not available' });
      const [[user]] = await pool.query('SELECT coins,banned FROM users WHERE id=?', [uid]);
      if (!user || user.banned) return reply({ ok: false, error: 'Account blocked' });
      if (Number(user.coins) < Number(tier.fee)) return reply({ ok: false, error: 'Not enough balance' });
      const key = String(tierId);
      if (!queues.has(key)) queues.set(key, []);
      const entry = { uid, sid: s.id, username: s.user.username, tierId, joinedAt: Date.now() };
      queues.get(key).push(entry); userQueue.set(String(uid), tierId);
      s.data.matchmakingTierId = tierId;
      reply({ ok: true, status: 'searching', tierId, tierName: tier.name, fee: Number(tier.fee), queued: queues.get(key).length });
      io.to(s.id).emit('matchmaking_status', { status: 'searching', tierId, tierName: tier.name, queued: queues.get(key).length });
      // Start promptly when enough real authenticated users choose the same active tier.
      runMatchmaking(tierId);
      if (!queueTimers.has(key)) {
        queueTimers.set(key, setTimeout(() => {
          queueTimers.delete(key);
          // Do not fabricate opponents. If minimum real players did not arrive, leave the queue active.
          const current = queues.get(key) || [];
          current.forEach(e => queueNotice(e, 'matchmaking_status', { status: 'still_searching', tierId, queued: current.length }));
        }, MATCH_WAIT_MS));
      }
    } catch (e) { console.error('matchmaking_join', e.message); (typeof cb === 'function' ? cb : () => {})({ ok: false, error: 'Server error' }); }
  });

  s.on('matchmaking_cancel', (cb) => {
    const reply = typeof cb === 'function' ? cb : () => {};
    const entry = removeQueued(s.user.id);
    s.data.matchmakingTierId = null;
    reply({ ok: true, cancelled: !!entry, status: 'cancelled' });
    if (entry) queueNotice(entry, 'matchmaking_status', { status: 'cancelled' });
  });

  s.on('create_room' , async (d, cb) => {
    try {
      const uid = s.user.id;
      const cur = activeRoomOf(uid);
      if (cur) return ack(cb)({ ok: false, error: 'You are already in a room', code: cur.code });
      const [[t]] = await pool.query('SELECT * FROM tiers WHERE id=? AND active=1', [Number(d && d.tierId)]);
      if (!t) return ack(cb)({ ok: false, error: 'Invalid game type' });
      const [[b]] = await pool.query('SELECT banned FROM users WHERE id=?', [uid]);
      if (b.banned) return ack(cb)({ ok: false, error: 'Account blocked' });
      if (activeRoomOf(uid)) return ack(cb)({ ok: false, error: 'You are already in a room' });
      const r = {
        code: makeCode(), players: [], status: 'waiting', turn: 0, dice: null, sixes: 0, winner: null, reserved: 1, settled: false,
        tierName: t.name, fee: Number(t.fee), ctype: t.commission_type, cval: Number(t.commission_value)
      };
      rooms.set(r.code, r); userRoom.set(uid, r.code);
      try { if (r.fee > 0) await charge(uid, r); }
      catch (e) { rooms.delete(r.code); userRoom.delete(uid); return ack(cb)({ ok: false, error: errText(e) }); }
      r.reserved = 0; addPlayer(s, r);
      ack(cb)({ ok: true, code: r.code });
    } catch (e) { console.error('create_room', e); ack(cb)({ ok: false, error: 'Server error' }); }
  });

  s.on('join_room', async (d, cb) => {
    try {
      const uid = s.user.id;
      const r = rooms.get(String((d && d.code) || '').toUpperCase());
      if (!r) return ack(cb)({ ok: false, error: 'Room not found' });
      const me = r.players.find(x => x.uid === uid);
      if (me) { reattach(s, r, me); return ack(cb)({ ok: true }); }
      const cur = activeRoomOf(uid);
      if (cur) return ack(cb)({ ok: false, error: 'You are already in a room', code: cur.code });
      if (r.status !== 'waiting') return ack(cb)({ ok: false, error: 'Game already started' });
      if (r.players.length + r.reserved >= 4) return ack(cb)({ ok: false, error: 'Room is full' });
      const [[b]] = await pool.query('SELECT banned FROM users WHERE id=?', [uid]);
      if (b.banned) return ack(cb)({ ok: false, error: 'Account blocked' });
      r.reserved++; userRoom.set(uid, r.code);
      try { if (r.fee > 0) await charge(uid, r); }
      catch (e) { r.reserved--; userRoom.delete(uid); return ack(cb)({ ok: false, error: errText(e) }); }
      r.reserved--;
      if (rooms.get(r.code) !== r || r.status !== 'waiting') {     // room closed or started while we were charging
        userRoom.delete(uid);
        if (r.fee > 0) await refund(uid, r.code).catch(e => console.error('refund', e.message));
        return ack(cb)({ ok: false, error: 'Game already started' });
      }
      addPlayer(s, r);
      ack(cb)({ ok: true });
    } catch (e) { console.error('join_room', e); ack(cb)({ ok: false, error: 'Server error' }); }
  });

  s.on('leave_room', async (_, cb) => {
    const r = rooms.get(s.room);
    if (!r) return ack(cb)({ ok: true });
    const uid = s.user.id, i = r.players.findIndex(x => x.uid === uid);
    if (r.status === 'playing' && i >= 0) return ack(cb)({ ok: false, error: 'You cannot leave a running game' });
    s.leave(r.code); s.room = null;
    if (i >= 0 && r.status === 'waiting') {
      r.players.splice(i, 1); r.players.forEach((x, k) => x.seat = k);
      userRoom.delete(uid);
      if (!r.players.length && !r.reserved) { rooms.delete(r.code); clearTimeout(r.cleanup); } else push(r);
      if (r.fee > 0) await refund(uid, r.code).catch(e => console.error('refund', e.message));
    } else userRoom.delete(uid);
    ack(cb)({ ok: true });
  });

  s.on('start_game', () => {
    const r = rooms.get(s.room);
    if (!r || r.status !== 'waiting' || r.players.length < 2 || r.players[0].uid !== s.user.id) return;
    r.status = 'playing'; r.turn = 0; arm(r); push(r);
  });
  s.on('roll_dice', () => {
    const r = rooms.get(s.room);
    if (!r || r.status !== 'playing' || r.dice !== null) return;
    const p = r.players[r.turn]; if (p.uid !== s.user.id) return;
    roll(r, p);
  });
  s.on('move_token', i => {
    const r = rooms.get(s.room);
    if (!r || r.status !== 'playing' || r.dice === null) return;
    const p = r.players[r.turn];
    if (p.uid !== s.user.id || !movable(r, p).includes(i)) return;
    clearTimeout(r.timer); move(r, p, i);
  });
  s.on('chat', msg => {
    if (!s.room || typeof msg !== 'string' || !msg.trim()) return;
    io.to(s.room).emit('chat', { name: s.user.username, msg: msg.trim().slice(0, 200) });
  });
  s.on('send_gift', async (d, cb) => {
    if (!s.room) return ack(cb)({ ok: false, error: 'Join a room first' });
    try {
      const out = await tx(async c => {
        const [[g]] = await c.query('SELECT * FROM gifts WHERE id=?', [Number(d && d.giftId)]);
        if (!g) throw new Error('Gift not found');
        const bal = await adjust(c, s.user.id, -g.price, 'gift', s.room, 'Gift ' + g.name);
        await c.query('INSERT INTO gift_transactions(sender_id,room_code,gift_id,price) VALUES(?,?,?,?)', [s.user.id, s.room, g.id, g.price]);
        return { g, bal };
      });
      ack(cb)({ ok: true, coins: out.bal });
      io.to(s.room).emit('gift', { from: s.user.username, name: out.g.name, icon: out.g.icon });
    } catch (e) { ack(cb)({ ok: false, error: e.message === 'Insufficient balance' ? 'Not enough coins' : e.message }); }
  });
  s.on('disconnect', () => {
    const queued = removeQueued(s.user.id);
    if (queued) queueNotice(queued, 'matchmaking_status', { status: 'disconnected' });
    const r = rooms.get(s.room); if (!r) return;
    const p = r.players.find(x => x.sid === s.id);
    if (p) { p.sid = null; push(r); }
    if (r.players.every(x => !x.sid)) {
      if (r.status === 'playing') arm(r);                              // speed up auto-play, see arm()
      else r.cleanup = setTimeout(() => closeIfIdle(r), 5 * 60 * 1000);
    }
  });
});

initDb().then(refundAllHeld)
  .then(() => server.listen(process.env.PORT || 3000, () => console.log('Ludo server on', process.env.PORT || 3000)))
  .catch(e => { console.error('Startup error:', e.message); process.exit(1); });
