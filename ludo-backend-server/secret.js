const crypto = require('crypto');

const RUNTIME_FALLBACK_SECRET = crypto.randomBytes(32).toString('hex');

const envSecret = typeof process.env.JWT_SECRET === 'string' ? process.env.JWT_SECRET.trim() : '';

module.exports = envSecret || RUNTIME_FALLBACK_SECRET;
