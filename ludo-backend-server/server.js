require('dotenv').config();
const fs = require('fs');
const path = require('path');
const express = require('express');
const http = require('http');
const { Server } = require('socket.io');
const jwt = require('jsonwebtoken');
const SECRET = require('./secret');
const { pool, bus, round2, initDb, adjust, tx, createNotification } = require('./db');
const { initTelegram } = require('./telegram');

const app = express();
app.set('trust proxy', true);
app.use(express.json({ limit: '5mb' }));
const uploadsDir = path.join(__dirname, 'uploads', 'payments');
try { fs.mkdirSync(uploadsDir, { recursive: true }); } catch (_) { }
app.use('/uploads', express.static(path.join(__dirname, 'uploads')));
const server = http.createServer(app);
const io = new Server(server, { cors: { origin: '*' } });

// ---------- Game state ----------
// token pos: -1 = base, 0..50 = main track (relative), 51..55 = home column, 56 = home
const START = [0, 13, 26, 39];
const SAFE = [0, 8, 13, 21, 26, 34, 39, 47];
const TURN_MS = 15000;
const rooms = new Map();      // code -> room
const userRoom = new Map();   // userId -> code of unfinished room
const queues = new Map();     // `${tierId}:${playerCount}` -> queued entries
const userQueue = new Map();  // String(userId) -> queueKey
const queueLocks = new Set(); // serialize matching per queueKey
const MATCH_WAIT_MS = Math.max(5000, Math.min(60000, Number(process.env.MATCH_WAIT_MS || 20000)));
const queueTimers = new Map();
const abs = (seat, p) => (START[seat] + p) % 52;

// Mandatory admin commission percentage from EACH player's entry fee
const commissionPer = r => round2((r.fee * r.cval) / 100);
const potOf = r => round2(r.fee * r.players.length);
const commissionOf = r => round2(commissionPer(r) * r.players.length);
const prizeOf = r => round2(potOf(r) - commissionOf(r));

const SEAT_LAYOUTS = {
  2: [0, 2],       // Opposite corners: Red (Top-Left) vs Yellow (Bottom-Right)
  3: [0, 1, 2],    // Clockwise: Red -> Green -> Yellow
  4: [0, 1, 2, 3]  // Full board: Red -> Green -> Yellow -> Blue
};

function assignSeat(r) {
  const layout = SEAT_LAYOUTS[r.playerCount] || [0, 1, 2, 3];
  const used = new Set(r.players.map(p => p.seat));
  return layout.find(seat => !used.has(seat)) ?? r.players.length;
}

const view = r => {
  const activePlayer = r.players[r.turn];
  return {
    code: r.code,
    status: r.status,
    turn: activePlayer ? activePlayer.seat : 0,
    dice: r.dice,
    lastRoll: r.lastRoll || null,
    winner: r.winner,
    deadline: r.deadline,
    tierName: r.tierName,
    fee: r.fee,
    entryFee: r.fee,
    pot: potOf(r),
    commission: commissionOf(r),
    prize: prizeOf(r),
    prizePool: prizeOf(r),
    players: r.players.map(p => ({
      seat: p.seat,
      name: p.name,
      tokens: p.tokens,
      online: !!p.sid && !p.left,
      left: !!p.left
    }))
  };
};
const push = r => io.to(r.code).emit('state', view(r));
const movable = (r, p) =>
  r.dice == null ? [] : [0, 1, 2, 3].filter(i => (p.tokens[i] === -1 ? r.dice === 6 : p.tokens[i] + r.dice <= 56));

function arm(r) {
  clearTimeout(r.timer);
  if (r.status !== 'playing') return;
  const anyOnline = r.players.some(p => p.sid && !p.left);
  r.deadline = Date.now() + TURN_MS;
  r.timer = setTimeout(() => auto(r), anyOnline ? TURN_MS : 400);
}

function next(r, extra) {
  if (!r.players.length || !r.players.some(x => !x.left)) return;
  const current = r.players[r.turn];
  if (!extra || !current || current.left) {
    let tries = 0;
    do {
      r.turn = (r.turn + 1) % r.players.length;
      tries++;
    } while (r.players[r.turn]?.left && tries < r.players.length);
    r.sixes = 0;
  }
  r.dice = null;
  arm(r);
  push(r);
}

function forfeitPlayer(r, p) {
  if (!r || !p || p.left || r.status !== 'playing') return;
  const wasTurn = r.players[r.turn] === p;
  p.left = true;
  p.sid = null;
  p.tokens = [-1, -1, -1, -1];
  if (userRoom.get(p.uid) === r.code) userRoom.delete(p.uid);

  const remaining = r.players.filter(x => !x.left);
  if (remaining.length <= 1) {
    if (remaining[0]) {
      return finish(r, remaining[0]);
    }
    r.status = 'finished';
    r.dice = null;
    clearTimeout(r.timer);
    rooms.delete(r.code);
    return;
  }

  if (wasTurn) {
    next(r, false);
  } else {
    push(r);
  }
}

function auto(r) {
  if (r.status !== 'playing') return;
  const p = r.players[r.turn];
  if (!p || p.left) return next(r, false);
  if (!p.sid) {
    p.offlineMisses = (p.offlineMisses || 0) + 1;
    if (p.offlineMisses >= 2) {
      return forfeitPlayer(r, p);
    }
  } else {
    p.offlineMisses = 0;
  }
  if (r.dice == null) roll(r, p);
  if (r.status === 'playing' && r.players[r.turn] === p && r.dice != null && r.sixes < 3) {
    const m = movable(r, p);
    if (m.length) move(r, p, m[0]);
  }
}

function roll(r, p) {
  r.dice = 1 + Math.floor(Math.random() * 6);
  r.rollSeq = (r.rollSeq || 0) + 1;
  r.lastRoll = { seat: p.seat, value: r.dice, seq: r.rollSeq };
  r.sixes = r.dice === 6 ? r.sixes + 1 : 0;
  if (r.sixes === 3) {
    clearTimeout(r.timer);
    push(r);
    r.timer = setTimeout(() => next(r, false), 900);
    return;
  }
  if (!movable(r, p).length) {
    clearTimeout(r.timer);
    push(r);
    r.timer = setTimeout(() => next(r, false), 1200);
    return;
  }
  push(r);
}

function move(r, p, i) {
  const d = r.dice;
  const t = p.tokens[i];
  const np = (p.tokens[i] = t === -1 ? 0 : t + d);
  let extra = d === 6;
  if (np <= 50 && !SAFE.includes(abs(p.seat, np))) {
    const a = abs(p.seat, np);
    for (const o of r.players) {
      if (o !== p && !o.left) {
        o.tokens.forEach((x, k) => {
          if (x >= 0 && x <= 50 && abs(o.seat, x) === a) {
            o.tokens[k] = -1;
            extra = true;
          }
        });
      }
    }
  }
  if (np === 56) extra = true;
  if (p.tokens.every(x => x === 56)) return finish(r, p);
  next(r, extra);
}

function finish(r, p) {
  r.status = 'finished';
  r.winner = p.name;
  r.winnerUid = p.uid;
  r.dice = null;
  clearTimeout(r.timer);
  r.players.forEach(x => {
    if (userRoom.get(x.uid) === r.code) userRoom.delete(x.uid);
  });
  push(r);
  settle(r);
  setTimeout(() => rooms.delete(r.code), 30 * 60 * 1000);
}

function makeCode() {
  const c = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let s;
  do {
    s = '';
    for (let i = 0; i < 5; i++) s += c[Math.floor(Math.random() * c.length)];
  } while (rooms.has(s));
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
    const [[h]] = await c.query(
      "SELECT id,amount FROM holds WHERE user_id=? AND room_code=? AND status='held' LIMIT 1 FOR UPDATE",
      [uid, code]
    );
    if (!h) return false;
    await c.query("UPDATE holds SET status='refunded' WHERE id=?", [h.id]);
    await adjust(c, uid, Number(h.amount), 'refund', code, 'Entry fee refunded');
    return true;
  });
  if (did) bus.emit('wallet', uid);
}

async function refundRoom(r) {
  for (const p of r.players) {
    try {
      await refund(p.uid, r.code);
    } catch (e) {
      console.error('refund failed', r.code, p.uid, e.message);
    }
  }
}

async function settle(r) {
  if (r.settled) return;
  r.settled = true;
  try {
    const n = r.players.length;
    const pot = potOf(r);
    const comm = commissionOf(r);
    const prize = prizeOf(r);
    await tx(async c => {
      if (r.fee > 0) {
        await c.query("UPDATE holds SET status='settled' WHERE room_code=? AND status='held'", [r.code]);
        if (prize > 0) await adjust(c, r.winnerUid, prize, 'win', r.code, `Won ${r.tierName}`);
      }
      await c.query(
        'INSERT INTO matches(room_code,tier_name,fee,players,pot,commission,prize,winner_id,winner_name) VALUES(?,?,?,?,?,?,?,?,?)',
        [r.code, r.tierName, r.fee, n, pot, comm, prize, r.winnerUid, r.winner]
      );
    });
    bus.emit('wallet', r.winnerUid);
    if (prize > 0 && r.winnerUid) {
      await createNotification(
        r.winnerUid,
        'Match Won!',
        `Congratulations! You won ৳${prize} in ${r.tierName}.`,
        'win',
        '/wallet',
        io
      ).catch(() => {});
    }
  } catch (e) {
    console.error('settle failed, retrying in 10s', r.code, e.message);
    r.settled = false;
    setTimeout(() => settle(r), 10000);
  }
}

async function refundAllHeld() {
  const [rows] = await pool.query("SELECT DISTINCT user_id, room_code FROM holds WHERE status='held'");
  for (const h of rows) {
    try {
      await refund(h.user_id, h.room_code);
    } catch (e) {
      console.error('startup refund failed', h, e.message);
    }
  }
  if (rows.length) console.log('Refunded', rows.length, 'held entry fees from before restart');
}

// ---------- Automatic matchmaking (2, 3, or 4 players) ----------
const lastMatchInviteAt = new Map(); // queueKey -> timestamp

async function notifyMatchInvite({ initiatorUid, initiatorUsername, tier, playerCount }) {
  try {
    const queueKey = `${tier.id}:${playerCount}`;
    const now = Date.now();
    if (now - (lastMatchInviteAt.get(queueKey) || 0) < 45000) return;
    lastMatchInviteAt.set(queueKey, now);

    const [candidates] = await pool.query(
      'SELECT id FROM users WHERE banned=0 AND id <> ? AND coins >= ? ORDER BY id DESC LIMIT 150',
      [initiatorUid, Number(tier.fee)]
    );
    if (!candidates.length) return;

    const title = `New ${playerCount}P Match Waiting (৳${Number(tier.fee)})`;
    const body = `${initiatorUsername} started ${tier.name} (৳${Number(tier.fee)}) for ${playerCount} players. Tap to join now!`;
    const link = `/match?tierId=${tier.id}&players=${playerCount}`;

    for (const row of candidates) {
      if (activeRoomOf(row.id) || userQueue.has(String(row.id))) continue;
      await createNotification(row.id, title, body, 'match_invite', link, io).catch(() => {});
    }
  } catch (e) {
    console.error('notifyMatchInvite error:', e.message);
  }
}

function queueNotice(entry, event, data) {
  if (entry && entry.sid) io.to(entry.sid).emit(event, data);
}

function broadcastQueueState(queueKey, status = 'searching') {
  const q = queues.get(queueKey) || [];
  if (!q.length) return;
  const { tierId, playerCount, tierName } = q[0];
  const players = q.map(e => e.username);
  q.forEach(e => {
    queueNotice(e, 'matchmaking_status', {
      status,
      tierId,
      tierName,
      queued: q.length,
      requiredPlayers: playerCount,
      players
    });
  });
}

function removeQueued(uid) {
  const queueKey = userQueue.get(String(uid));
  if (!queueKey) return null;
  const q = queues.get(queueKey) || [];
  const idx = q.findIndex(x => String(x.uid) === String(uid));
  const [entry] = idx >= 0 ? q.splice(idx, 1) : [null];
  if (!q.length) {
    queues.delete(queueKey);
    clearTimeout(queueTimers.get(queueKey));
    queueTimers.delete(queueKey);
  } else {
    broadcastQueueState(queueKey, 'searching');
  }
  userQueue.delete(String(uid));
  return entry;
}

const activeRoomOf = uid => {
  const c = userRoom.get(uid);
  const r = c && rooms.get(c);
  if (r && r.status !== 'finished') return r;
  userRoom.delete(uid);
  return null;
};

async function runMatchmaking(queueKey) {
  if (queueLocks.has(queueKey)) return;
  queueLocks.add(queueKey);
  try {
    const q = queues.get(queueKey) || [];
    for (let i = q.length - 1; i >= 0; i--) {
      const e = q[i];
      if (!io.sockets.sockets.has(e.sid) || activeRoomOf(e.uid)) {
        q.splice(i, 1);
        userQueue.delete(String(e.uid));
        queueNotice(e, 'matchmaking_error', { error: 'Queue entry expired. Please try again.' });
      }
    }
    if (!q.length) {
      queues.delete(queueKey);
      return;
    }

    const [tierIdStr, countStr] = queueKey.split(':');
    const tierId = Number(tierIdStr);
    const playerCount = Math.max(2, Math.min(4, Number(countStr) || 2));
    if (q.length < playerCount) return;

    const [[tier]] = await pool.query(
      "SELECT * FROM tiers WHERE id=? AND active=1 AND fee > 0 AND commission_type='percent' AND commission_value > 0",
      [tierId]
    );
    if (!tier) {
      q.splice(0).forEach(e => {
        userQueue.delete(String(e.uid));
        queueNotice(e, 'matchmaking_error', { error: 'This game tier is unavailable or missing admin commission.' });
      });
      queues.delete(queueKey);
      return;
    }

    const selected = q.splice(0, playerCount);
    selected.forEach(e => userQueue.delete(String(e.uid)));
    if (q.length) {
      queues.set(queueKey, q);
      broadcastQueueState(queueKey, 'searching');
    } else {
      queues.delete(queueKey);
      clearTimeout(queueTimers.get(queueKey));
      queueTimers.delete(queueKey);
    }

    const r = {
      code: makeCode(),
      players: [],
      status: 'waiting',
      turn: 0,
      dice: null,
      sixes: 0,
      winner: null,
      reserved: selected.length,
      settled: false,
      tierName: tier.name,
      fee: Number(tier.fee),
      ctype: 'percent',
      cval: Number(tier.commission_value),
      playerCount,
      matchmaking: true,
      createdAt: Date.now()
    };
    rooms.set(r.code, r);
    selected.forEach(e => userRoom.set(e.uid, r.code));

    try {
      for (const e of selected) {
        await charge(e.uid, r);
      }
      for (const e of selected) {
        const socket = io.sockets.sockets.get(e.sid);
        if (!socket) throw new Error('A matched player disconnected');
        addPlayer(socket, r);
        queueNotice(e, 'match_found', {
          code: r.code,
          tierId,
          tierName: r.tierName,
          fee: r.fee,
          players: selected.length
        });
      }
      r.reserved = 0;
      if (r.players.length < playerCount) throw new Error('Not enough players to start');
      r.status = 'playing';
      r.turn = 0;
      arm(r);
      push(r);
      io.to(r.code).emit('game_started', { code: r.code, state: view(r) });
    } catch (e) {
      console.error('matchmaking allocation failed', e.message);
      r.players.forEach(p => userRoom.delete(p.uid));
      selected.forEach(ent => userRoom.delete(ent.uid));
      for (const ent of selected) {
        try { await refund(ent.uid, r.code); } catch (re) { console.error('matchmaking refund failed', ent.uid, re.message); }
      }
      rooms.delete(r.code);
      selected.forEach(ent =>
        queueNotice(ent, 'matchmaking_error', { error: 'Match could not start. Any held entry fee was refunded.' })
      );
    }
  } catch (e) {
    console.error('matchmaking error', e.message);
  } finally {
    queueLocks.delete(queueKey);
    const q = queues.get(queueKey) || [];
    const reqCount = Number(queueKey.split(':')[1]) || 2;
    if (q.length >= reqCount) setImmediate(() => runMatchmaking(queueKey));
  }
}

// ---------- REST routes ----------
require('./api')(app, { io });
require('./admin')(app, {
  activeRooms: () => rooms.size,
  activeRoomsList: () =>
    [...rooms.values()].map(r => ({
      code: r.code,
      tierName: r.tierName,
      fee: r.fee,
      commissionPercent: r.cval,
      pot: potOf(r),
      commission: commissionOf(r),
      prize: prizeOf(r),
      status: r.status,
      players: r.players.map(p => ({ name: p.name, seat: p.seat, online: !!p.sid }))
    })),
  io
});
app.use('/admin', express.static(path.join(__dirname, 'admin')));
app.get('/', (req, res) => res.json({ name: 'Ludo server', ok: true }));

bus.on('wallet', async uid => {
  try {
    const [[u]] = await pool.query('SELECT coins FROM users WHERE id=?', [uid]);
    if (u) io.to('u' + uid).emit('wallet', { coins: Number(u.coins), balance: Number(u.coins) });
  } catch (_) { }
});

// ---------- Sockets ----------
io.use(async (s, next) => {
  try {
    const d = jwt.verify(s.handshake.auth.token, SECRET);
    if (!d.id) throw new Error('not a user token');
    const [[u]] = await pool.query('SELECT id,username,banned FROM users WHERE id=?', [d.id]);
    if (!u || u.banned) throw new Error('blocked');
    s.user = { id: u.id, username: u.username };
    next();
  } catch (_) {
    next(new Error('auth'));
  }
});

function addPlayer(s, r) {
  const p = {
    uid: s.user.id,
    name: s.user.username,
    seat: assignSeat(r),
    tokens: [-1, -1, -1, -1],
    sid: s.id,
    left: false,
    offlineMisses: 0
  };
  r.players.push(p);
  s.join(r.code);
  s.room = r.code;
  clearTimeout(r.cleanup);
  push(r);
}

function reattach(s, r, p) {
  if (p.left) return;
  p.sid = s.id;
  p.offlineMisses = 0;
  s.join(r.code);
  s.room = r.code;
  clearTimeout(r.cleanup);
  push(r);
}

function closeIfIdle(r) {
  if (!r.players.every(x => !x.sid) || r.reserved > 0) return;
  if (r.status === 'waiting') {
    rooms.delete(r.code);
    r.players.forEach(x => userRoom.delete(x.uid));
    refundRoom(r);
  } else if (r.status === 'finished') {
    rooms.delete(r.code);
  }
}

io.on('connection', s => {
  const ack = cb => (typeof cb === 'function' ? cb : () => {});
  s.join('u' + s.user.id);
  bus.emit('wallet', s.user.id);

  s.on('support_join_thread', async (d, cb) => {
    try {
      const threadId = Number(d && d.threadId);
      const [[t]] = await pool.query('SELECT id FROM support_threads WHERE id=? AND user_id=?', [threadId, s.user.id]);
      if (!t) return ack(cb)({ ok: false, error: 'Support conversation not found' });
      s.join('support-thread-' + threadId);
      ack(cb)({ ok: true });
    } catch (_) {
      ack(cb)({ ok: false, error: 'Server error' });
    }
  });

  s.on('matchmaking_join', async (d, cb) => {
    try {
      const uid = s.user.id;
      const reply = ack(cb);
      if (activeRoomOf(uid)) return reply({ ok: false, error: 'You are already in a game' });
      if (userQueue.has(String(uid))) return reply({ ok: false, error: 'Already searching for a match' });

      const tierId = Number(d && d.tierId);
      const rawCount = d && (d.playerCount ?? d.players ?? 2);
      const playerCount = Number(rawCount);
      if (!Number.isInteger(tierId) || tierId <= 0) return reply({ ok: false, error: 'Invalid game tier' });
      if (![2, 3, 4].includes(playerCount)) {
        return reply({ ok: false, error: 'Player count must be 2, 3, or 4' });
      }

      const [[tier]] = await pool.query(
        "SELECT id,name,fee,commission_type,commission_value FROM tiers WHERE id=? AND active=1 AND fee > 0 AND commission_type='percent' AND commission_value > 0",
        [tierId]
      );
      if (!tier) return reply({ ok: false, error: 'This game tier is unavailable or missing admin commission' });

      const [[user]] = await pool.query('SELECT coins,banned FROM users WHERE id=?', [uid]);
      if (!user || user.banned) return reply({ ok: false, error: 'Account blocked' });
      if (Number(user.coins) < Number(tier.fee)) return reply({ ok: false, error: 'Not enough balance' });

      const queueKey = `${tierId}:${playerCount}`;
      if (!queues.has(queueKey)) queues.set(queueKey, []);
      const entry = {
        uid,
        sid: s.id,
        username: s.user.username,
        tierId,
        tierName: tier.name,
        playerCount,
        joinedAt: Date.now()
      };
      const q = queues.get(queueKey);
      q.push(entry);
      userQueue.set(String(uid), queueKey);
      s.data.matchmakingQueueKey = queueKey;

      const players = q.map(x => x.username);
      reply({
        ok: true,
        status: 'searching',
        tierId,
        tierName: tier.name,
        fee: Number(tier.fee),
        queued: q.length,
        requiredPlayers: playerCount,
        players
      });
      broadcastQueueState(queueKey, 'searching');
      if (q.length < playerCount) {
        notifyMatchInvite({
          initiatorUid: uid,
          initiatorUsername: s.user.username,
          tier,
          playerCount
        });
      }
      runMatchmaking(queueKey);

      if (!queueTimers.has(queueKey)) {
        queueTimers.set(
          queueKey,
          setTimeout(() => {
            queueTimers.delete(queueKey);
            broadcastQueueState(queueKey, 'still_searching');
          }, MATCH_WAIT_MS)
        );
      }
    } catch (e) {
      console.error('matchmaking_join', e.message);
      ack(cb)({ ok: false, error: 'Server error' });
    }
  });

  s.on('matchmaking_cancel', cb => {
    const entry = removeQueued(s.user.id);
    s.data.matchmakingQueueKey = null;
    ack(cb)({ ok: true, cancelled: !!entry, status: 'cancelled' });
    if (entry) queueNotice(entry, 'matchmaking_status', { status: 'cancelled' });
  });

  // Disabled manual room creation so every match uses mandatory admin-commission tiers
  s.on('create_room', (_d, cb) => {
    ack(cb)({ ok: false, error: 'Manual room creation is disabled. Use automatic matchmaking.' });
  });

  // join_room supports reconnecting an already-matched player into their active room
  s.on('join_room', (d, cb) => {
    try {
      const uid = s.user.id;
      const r = rooms.get(String((d && d.code) || '').toUpperCase());
      if (!r) return ack(cb)({ ok: false, error: 'Room not found' });
      const me = r.players.find(x => x.uid === uid && !x.left);
      if (me) {
        reattach(s, r, me);
        return ack(cb)({ ok: true });
      }
      return ack(cb)({ ok: false, error: 'Manual room join is disabled. Use automatic matchmaking.' });
    } catch (_) {
      ack(cb)({ ok: false, error: 'Server error' });
    }
  });

  s.on('leave_room', async (_, cb) => {
    const r = rooms.get(s.room);
    if (!r) return ack(cb)({ ok: true });
    const uid = s.user.id;
    const p = r.players.find(x => x.uid === uid);
    s.leave(r.code);
    s.room = null;
    userRoom.delete(uid);
    if (r.status === 'playing' && p && !p.left) {
      forfeitPlayer(r, p);
    } else if (p) {
      p.sid = null;
    }
    ack(cb)({ ok: true });
  });

  s.on('roll_dice', () => {
    const r = rooms.get(s.room);
    if (!r || r.status !== 'playing' || r.dice !== null) return;
    const p = r.players[r.turn];
    if (!p || p.left || p.uid !== s.user.id) return;
    p.offlineMisses = 0;
    roll(r, p);
  });

  s.on('move_token', i => {
    const r = rooms.get(s.room);
    if (!r || r.status !== 'playing' || r.dice === null || r.sixes >= 3) return;
    const p = r.players[r.turn];
    if (!p || p.left || p.uid !== s.user.id || !movable(r, p).includes(i)) return;
    p.offlineMisses = 0;
    clearTimeout(r.timer);
    move(r, p, i);
  });

  s.on('chat', msg => {
    if (!s.room || typeof msg !== 'string' || !msg.trim()) return;
    io.to(s.room).emit('chat', { name: s.user.username, msg: msg.trim().slice(0, 200) });
  });

  s.on('send_gift', async (d, cb) => {
    if (!s.room) return ack(cb)({ ok: false, error: 'Join a match first' });
    try {
      const out = await tx(async c => {
        const [[g]] = await c.query('SELECT * FROM gifts WHERE id=?', [Number(d && d.giftId)]);
        if (!g) throw new Error('Gift not found');
        const bal = await adjust(c, s.user.id, -Number(g.price), 'gift', s.room, 'Gift ' + g.name);
        await c.query(
          'INSERT INTO gift_transactions(sender_id,room_code,gift_id,price) VALUES(?,?,?,?)',
          [s.user.id, s.room, g.id, g.price]
        );
        return { g, bal };
      });
      ack(cb)({ ok: true, coins: out.bal });
      bus.emit('wallet', s.user.id);
      io.to(s.room).emit('gift', {
        from: s.user.username,
        giftId: out.g.id,
        name: out.g.name,
        icon: out.g.icon,
        price: Number(out.g.price)
      });
    } catch (e) {
      ack(cb)({ ok: false, error: e.message === 'Insufficient balance' ? 'Not enough coins' : e.message });
    }
  });

  s.on('disconnect', () => {
    const queued = removeQueued(s.user.id);
    if (queued) queueNotice(queued, 'matchmaking_status', { status: 'disconnected' });
    const r = rooms.get(s.room);
    if (!r) return;
    const p = r.players.find(x => x.sid === s.id);
    if (p) {
      p.sid = null;
      push(r);
    }
    if (r.players.every(x => !x.sid)) {
      if (r.status === 'playing') arm(r);
      else r.cleanup = setTimeout(() => closeIfIdle(r), 5 * 60 * 1000);
    }
  });
});

initDb()
  .then(refundAllHeld)
  .then(() => initTelegram(io))
  .then(() => server.listen(process.env.PORT || 3000, () => console.log('Ludo server on', process.env.PORT || 3000)))
  .catch(e => {
    console.error('Startup error:', e.message);
    process.exit(1);
  });
