require('dotenv').config();
const mysql = require('mysql2/promise');
const EventEmitter = require('events');

const bus = new EventEmitter(); // bus.emit('wallet', userId) -> pushes updated balance to user sockets
const pool = mysql.createPool({
  host: process.env.DB_HOST || 'localhost',
  database: process.env.DB_NAME,
  user: process.env.DB_USER,
  password: process.env.DB_PASS,
  connectionLimit: 10,
  decimalNumbers: true
});
const round2 = x => Math.round((Number(x) + Number.EPSILON) * 100) / 100;

// ---------- Settings (editable from Admin Panel) ----------
const DEFAULTS = {
  signup_bonus: 0,
  referral_bonus: 0,
  referral_on: 'first_deposit',
  min_deposit: 50,
  max_deposit: 50000,
  min_withdraw: 100,
  max_withdraw: 50000,
  withdraw_requires_deposit: 1,
  min_commission_percent: 5,
  pay_accounts: [],
  withdraw_methods: ['bKash', 'Nagad'],
  notice: ''
};
const NUM_KEYS = [
  'signup_bonus',
  'referral_bonus',
  'min_deposit',
  'max_deposit',
  'min_withdraw',
  'max_withdraw',
  'withdraw_requires_deposit',
  'min_commission_percent'
];
const JSON_KEYS = ['pay_accounts', 'withdraw_methods'];

let cache = null;
async function getSettings() {
  if (cache && Date.now() - cache.at < 3000) return cache.data;
  const [rows] = await pool.query('SELECT k,v FROM settings');
  const data = { ...DEFAULTS };
  for (const { k, v } of rows) {
    if (!(k in DEFAULTS)) continue;
    if (NUM_KEYS.includes(k)) data[k] = Number(v);
    else if (JSON_KEYS.includes(k)) {
      try { data[k] = JSON.parse(v); } catch (_) { }
    } else data[k] = v;
  }
  if (!(Number(data.min_commission_percent) > 0)) {
    data.min_commission_percent = 5;
  }
  cache = { at: Date.now(), data };
  return data;
}

async function saveSettings(obj) {
  for (const [k, val] of Object.entries(obj)) {
    if (!(k in DEFAULTS)) continue;
    const v = JSON_KEYS.includes(k) ? JSON.stringify(val) : String(val);
    await pool.query('INSERT INTO settings(k,v) VALUES(?,?) ON DUPLICATE KEY UPDATE v=VALUES(v)', [k, v]);
  }
  cache = null;
}

// ---------- Wallet ledger: atomic balance updates ----------
async function adjust(c, uid, delta, type, ref, note) {
  const [[u]] = await c.query('SELECT coins FROM users WHERE id=? FOR UPDATE', [uid]);
  if (!u) throw new Error('User not found');
  const nb = round2(Number(u.coins) + delta);
  if (nb < 0) throw new Error('Insufficient balance');
  await c.query('UPDATE users SET coins=? WHERE id=?', [nb, uid]);
  await c.query(
    'INSERT INTO wallet_tx(user_id,type,amount,balance_after,ref,note) VALUES(?,?,?,?,?,?)',
    [uid, type, round2(delta), nb, String(ref || '').slice(0, 40), String(note || '').slice(0, 200)]
  );
  return nb;
}

async function tx(fn) {
  const c = await pool.getConnection();
  try {
    await c.beginTransaction();
    const r = await fn(c);
    await c.commit();
    return r;
  } catch (e) {
    try { await c.rollback(); } catch (_) { }
    throw e;
  } finally {
    c.release();
  }
}

// ---------- Schema & Safe Migrations ----------
async function addCol(table, col, ddl) {
  const [r] = await pool.query(
    'SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=? AND column_name=?',
    [table, col]
  );
  if (!r.length) await pool.query(`ALTER TABLE ${table} ADD COLUMN ${col} ${ddl}`);
}

function genCode() {
  const c = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let s = '';
  for (let i = 0; i < 6; i++) s += c[Math.floor(Math.random() * c.length)];
  return s;
}

async function newRefCode(c) {
  for (let i = 0; i < 20; i++) {
    const s = genCode();
    const [r] = await (c || pool).query('SELECT 1 FROM users WHERE referral_code=?', [s]);
    if (!r.length) return s;
  }
  throw new Error('Could not create referral code');
}

async function initDb() {
  await pool.query(`CREATE TABLE IF NOT EXISTS users(
    id INT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(32) UNIQUE NOT NULL,
    email VARCHAR(120) NULL,
    password_hash VARCHAR(100) NOT NULL,
    coins DECIMAL(12,2) NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
  )`);
  await pool.query('ALTER TABLE users MODIFY coins DECIMAL(12,2) NOT NULL DEFAULT 0');
  await addCol('users', 'email', 'VARCHAR(120) NULL');
  await addCol('users', 'referral_code', 'VARCHAR(8) NULL');
  await addCol('users', 'referred_by', 'INT NULL');
  await addCol('users', 'referral_paid', 'TINYINT NOT NULL DEFAULT 0');
  await addCol('users', 'banned', 'TINYINT NOT NULL DEFAULT 0');
  try { await pool.query('ALTER TABLE users ADD UNIQUE INDEX uq_referral_code (referral_code)'); } catch (_) { }
  try { await pool.query('ALTER TABLE users ADD UNIQUE INDEX uq_users_email (email)'); } catch (_) { }

  await pool.query(`CREATE TABLE IF NOT EXISTS password_resets(
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    email VARCHAR(120) NOT NULL,
    code_hash VARCHAR(64) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    expires_at DATETIME NOT NULL,
    used_at DATETIME NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX(email, id),
    INDEX(user_id, id)
  )`);

  await pool.query(`CREATE TABLE IF NOT EXISTS gifts(
    id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(32) NOT NULL,
    icon VARCHAR(16) NOT NULL,
    price DECIMAL(12,2) NOT NULL
  )`);
  await pool.query(`CREATE TABLE IF NOT EXISTS gift_transactions(
    id INT AUTO_INCREMENT PRIMARY KEY,
    sender_id INT NOT NULL,
    room_code VARCHAR(8),
    gift_id INT NOT NULL,
    price DECIMAL(12,2) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
  )`);
  await pool.query(`CREATE TABLE IF NOT EXISTS settings(k VARCHAR(40) PRIMARY KEY, v TEXT)`);
  await pool.query(`CREATE TABLE IF NOT EXISTS wallet_tx(
    id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    type VARCHAR(24) NOT NULL,
    amount DECIMAL(12,2) NOT NULL,
    balance_after DECIMAL(12,2) NOT NULL,
    ref VARCHAR(40),
    note VARCHAR(200),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX(user_id),
    INDEX(type)
  )`);
  await pool.query(`CREATE TABLE IF NOT EXISTS deposits(
    id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    method VARCHAR(16) NOT NULL,
    sender VARCHAR(20) NOT NULL,
    trx_id VARCHAR(24) NOT NULL UNIQUE,
    amount DECIMAL(12,2) NOT NULL,
    status VARCHAR(10) NOT NULL DEFAULT 'pending',
    admin_note VARCHAR(200),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NULL,
    INDEX(user_id),
    INDEX(status)
  )`);
  await pool.query(`CREATE TABLE IF NOT EXISTS withdrawals(
    id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    method VARCHAR(16) NOT NULL,
    number VARCHAR(20) NOT NULL,
    amount DECIMAL(12,2) NOT NULL,
    status VARCHAR(10) NOT NULL DEFAULT 'pending',
    admin_note VARCHAR(200),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NULL,
    INDEX(user_id),
    INDEX(status)
  )`);
  await pool.query(`CREATE TABLE IF NOT EXISTS tiers(
    id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(32) NOT NULL,
    fee DECIMAL(12,2) NOT NULL,
    commission_type VARCHAR(8) NOT NULL DEFAULT 'percent',
    commission_value DECIMAL(12,2) NOT NULL DEFAULT 5,
    active TINYINT NOT NULL DEFAULT 1,
    sort INT NOT NULL DEFAULT 0
  )`);
  await pool.query(`CREATE TABLE IF NOT EXISTS holds(
    id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    room_code VARCHAR(8) NOT NULL,
    amount DECIMAL(12,2) NOT NULL,
    status VARCHAR(10) NOT NULL DEFAULT 'held',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX(room_code, status),
    INDEX(user_id, status)
  )`);
  await pool.query(`CREATE TABLE IF NOT EXISTS matches(
    id INT AUTO_INCREMENT PRIMARY KEY,
    room_code VARCHAR(8),
    tier_name VARCHAR(32),
    fee DECIMAL(12,2),
    players INT,
    pot DECIMAL(12,2),
    commission DECIMAL(12,2),
    prize DECIMAL(12,2),
    winner_id INT,
    winner_name VARCHAR(32),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
  )`);
  await pool.query(`CREATE TABLE IF NOT EXISTS support_threads(
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    subject VARCHAR(120) NOT NULL DEFAULT 'Support request',
    status VARCHAR(16) NOT NULL DEFAULT 'open',
    last_message_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX(user_id, status),
    INDEX(last_message_at)
  )`);
  await pool.query(`CREATE TABLE IF NOT EXISTS support_messages(
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    thread_id BIGINT NOT NULL,
    sender_type VARCHAR(10) NOT NULL,
    sender_id INT NULL,
    sender_name VARCHAR(32) NOT NULL,
    message TEXT NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    read_at TIMESTAMP NULL,
    INDEX(thread_id, id),
    INDEX(sender_type, read_at)
  )`);
  await pool.query(`CREATE TABLE IF NOT EXISTS notifications(
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    title VARCHAR(120) NOT NULL,
    body VARCHAR(500) NOT NULL,
    type VARCHAR(32) NOT NULL DEFAULT 'info',
    link VARCHAR(200) NULL,
    read_at TIMESTAMP NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX(user_id, id),
    INDEX(user_id, read_at)
  )`);

  const [[{ g }]] = await pool.query('SELECT COUNT(*) g FROM gifts');
  if (!g) {
    await pool.query("INSERT INTO gifts(name,icon,price) VALUES('Rose','🌹',10),('Heart','❤️',20),('Cake','🍰',50),('Crown','👑',100)");
  }

  // Enforce mandatory admin commission percentage: never leave free (0 fee) or 0% tiers active
  await pool.query("UPDATE tiers SET active=0 WHERE fee <= 0 OR commission_value <= 0 OR commission_type <> 'percent'");
  const [[{ t }]] = await pool.query('SELECT COUNT(*) t FROM tiers WHERE active=1 AND fee > 0 AND commission_value > 0');
  if (!t) {
    await pool.query(
      "INSERT INTO tiers(name,fee,commission_type,commission_value,active,sort) VALUES('30 Taka',30,'percent',5,1,1),('50 Taka',50,'percent',5,1,2),('60 Taka',60,'percent',5,1,3),('100 Taka',100,'percent',5,1,4),('200 Taka',200,'percent',5,1,5)"
    );
  }

  // Ensure every existing user has a referral code
  const [need] = await pool.query('SELECT id FROM users WHERE referral_code IS NULL');
  for (const u of need) {
    await pool.query('UPDATE users SET referral_code=? WHERE id=?', [await newRefCode(), u.id]);
  }
}

module.exports = { pool, bus, round2, getSettings, saveSettings, adjust, tx, initDb, newRefCode };
