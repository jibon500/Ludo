const net = require('net');
const tls = require('tls');

let nodemailer = null;
try {
  nodemailer = require('nodemailer');
} catch (_) {
  nodemailer = null;
}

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
  if (!nodemailer) return { transporter: null, cfg };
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
  return { transporter: cachedTransporter, cfg };
}

// Built-in zero-dependency SMTP fallback using Node.js tls/net (works even if nodemailer is not in node_modules)
function sendViaRawSmtp(cfg, { fromAddress, fromHeader, to, subject, text, html }) {
  return new Promise((resolve, reject) => {
    let settled = false;
    const finish = err => {
      if (settled) return;
      settled = true;
      if (err) reject(err);
      else resolve();
    };

    const timeoutMs = 15000;
    let sock = cfg.secure
      ? tls.connect({ host: cfg.host, port: cfg.port, servername: cfg.host })
      : net.connect({ host: cfg.host, port: cfg.port });

    let buf = '';
    const waiters = [];

    const readResponse = () => new Promise((res, rej) => {
      waiters.push({ res, rej });
      flushResponses();
    });

    const flushResponses = () => {
      while (waiters.length > 0) {
        const lines = buf.split('\r\n');
        let endIdx = -1;
        for (let i = 0; i < lines.length - 1; i++) {
          if (/^\d{3} /.test(lines[i])) {
            endIdx = i;
            break;
          }
        }
        if (endIdx < 0) return;
        const msg = lines.slice(0, endIdx + 1).join('\r\n');
        buf = lines.slice(endIdx + 1).join('\r\n');
        const code = Number(msg.slice(0, 3));
        const { res } = waiters.shift();
        res({ code, msg });
      }
    };

    const attachHandlers = s => {
      s.setEncoding('utf8');
      s.setTimeout(timeoutMs, () => {
        s.destroy(new Error('SMTP connection timed out'));
      });
      s.on('data', chunk => {
        buf += chunk;
        flushResponses();
      });
      s.on('error', err => {
        while (waiters.length) waiters.shift().rej(err);
        finish(err);
      });
    };

    attachHandlers(sock);

    const cmd = async (line, expectedCodes) => {
      sock.write(line + '\r\n');
      const r = await readResponse();
      if (!expectedCodes.includes(r.code)) {
        throw new Error(`SMTP error ${r.code}: ${r.msg}`);
      }
      return r;
    };

    (async () => {
      const greeting = await readResponse();
      if (greeting.code !== 220) throw new Error(`SMTP greeting ${greeting.code}: ${greeting.msg}`);

      await cmd(`EHLO ludo.local`, [250]);

      if (!cfg.secure) {
        await cmd('STARTTLS', [220]);
        sock.removeAllListeners('data');
        sock.removeAllListeners('error');
        buf = '';
        sock = tls.connect({ socket: sock, servername: cfg.host });
        attachHandlers(sock);
        await new Promise((res, rej) => {
          sock.once('secureConnect', res);
          sock.once('error', rej);
        });
        await cmd(`EHLO ludo.local`, [250]);
      }

      await cmd('AUTH LOGIN', [334]);
      await cmd(Buffer.from(cfg.user, 'utf8').toString('base64'), [334]);
      await cmd(Buffer.from(cfg.pass, 'utf8').toString('base64'), [235]);

      await cmd(`MAIL FROM:<${fromAddress}>`, [250]);
      await cmd(`RCPT TO:<${to}>`, [250, 251]);
      await cmd('DATA', [354]);

      const boundary = '=_ludo_' + Date.now().toString(36) + '_' + Math.random().toString(36).slice(2);
      const mimeBody = [
        `From: ${fromHeader}`,
        `To: <${to}>`,
        `Subject: =?UTF-8?B?${Buffer.from(subject, 'utf8').toString('base64')}?=`,
        'MIME-Version: 1.0',
        `Content-Type: multipart/alternative; boundary="${boundary}"`,
        '',
        `--${boundary}`,
        'Content-Type: text/plain; charset=UTF-8',
        'Content-Transfer-Encoding: base64',
        '',
        Buffer.from(text, 'utf8').toString('base64'),
        '',
        `--${boundary}`,
        'Content-Type: text/html; charset=UTF-8',
        'Content-Transfer-Encoding: base64',
        '',
        Buffer.from(html, 'utf8').toString('base64'),
        '',
        `--${boundary}--`,
        '.'
      ].join('\r\n');

      sock.write(mimeBody + '\r\n');
      const dataRes = await readResponse();
      if (dataRes.code !== 250) throw new Error(`SMTP DATA error ${dataRes.code}: ${dataRes.msg}`);

      await cmd('QUIT', [221]).catch(() => {});
      sock.end();
      finish(null);
    })().catch(err => {
      try { sock.destroy(); } catch (_) {}
      finish(err);
    });
  });
}

async function sendPasswordResetCode({ to, username, code }) {
  const { transporter, cfg } = getTransporter();
  const from = cfg.from || cfg.user;
  const fromHeader = from.includes('<') ? from : `"Ludo Arena" <${from}>`;
  const fromAddress = (from.match(/<([^>]+)>/) || [null, from])[1].trim();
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

  if (transporter) {
    await transporter.sendMail({
      from: fromHeader,
      to,
      subject,
      text,
      html
    });
    return;
  }

  await sendViaRawSmtp(cfg, { fromAddress, fromHeader, to, subject, text, html });
}

module.exports = { isMailerConfigured, sendPasswordResetCode };
