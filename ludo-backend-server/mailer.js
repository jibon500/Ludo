const nodemailer = require('nodemailer');

const escHtml = s =>
  String(s ?? '').replace(/[&<>"']/g, ch => ({
    '&': '&amp;',
    '<': '&lt;',
    '>': '&gt;',
    '"': '&quot;',
    "'": '&#39;'
  }[ch]));

function smtpConfig() {
  const user = String(process.env.SMTP_USER || '').trim();
  const pass = String(process.env.SMTP_PASS || '').trim();
  const host = String(process.env.SMTP_HOST || 'smtp.gmail.com').trim();
  const port = Number(process.env.SMTP_PORT || 465);
  const secure = process.env.SMTP_SECURE !== undefined
    ? String(process.env.SMTP_SECURE).toLowerCase() === 'true'
    : port === 465;
  const from = String(process.env.SMTP_FROM || user).trim();
  return { host, port, secure, user, pass, from };
}

function isMailerConfigured() {
  const cfg = smtpConfig();
  return Boolean(cfg.host && cfg.user && cfg.pass);
}

let cachedTransporter = null;
let cachedKey = '';

function getTransporter() {
  const cfg = smtpConfig();
  if (!cfg.user || !cfg.pass) {
    throw new Error('Gmail SMTP is not configured (set SMTP_USER and SMTP_PASS in .env).');
  }
  const key = `${cfg.host}:${cfg.port}:${cfg.secure}:${cfg.user}`;
  if (!cachedTransporter || cachedKey !== key) {
    cachedTransporter = nodemailer.createTransport({
      host: cfg.host,
      port: cfg.port,
      secure: cfg.secure,
      auth: { user: cfg.user, pass: cfg.pass }
    });
    cachedKey = key;
  }
  return { transporter: cachedTransporter, from: cfg.from || cfg.user };
}

async function sendPasswordResetCode({ to, username, code }) {
  const { transporter, from } = getTransporter();
  const safeUser = escHtml(username);
  const safeCode = escHtml(code);
  const subject = 'Ludo Arena - Password Reset Code';
  const text = [
    `Hello ${username},`,
    '',
    `Your Ludo Arena password reset code is: ${code}`,
    '',
    'This code will expire in 15 minutes. If you did not request a password reset, you can ignore this email.'
  ].join('\n');

  const html = `
    <div style="font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;max-width:480px;margin:0 auto;padding:24px;background:#0f172a;color:#f8fafc;border-radius:16px;border:1px solid #1e293b;">
      <h2 style="margin:0 0 8px;color:#fbbf24;">Ludo Arena Password Reset</h2>
      <p style="margin:0 0 16px;color:#cbd5e1;font-size:14px;">Hello <strong>${safeUser}</strong>,</p>
      <p style="margin:0 0 16px;color:#cbd5e1;font-size:14px;">Use the 6-digit verification code below to reset your password:</p>
      <div style="text-align:center;margin:20px 0;padding:16px;background:#1e293b;border-radius:12px;border:1px solid #38bdf8;">
        <span style="font-size:32px;font-weight:800;letter-spacing:8px;color:#fbbf24;">${safeCode}</span>
      </div>
      <p style="margin:0 0 8px;color:#94a3b8;font-size:12px;">This code expires in <strong>15 minutes</strong>.</p>
      <p style="margin:0;color:#64748b;font-size:12px;">If you did not request this, please ignore this email.</p>
    </div>
  `;

  await transporter.sendMail({
    from: from.includes('<') ? from : `"Ludo Arena" <${from}>`,
    to,
    subject,
    text,
    html
  });
}

module.exports = { isMailerConfigured, sendPasswordResetCode };
