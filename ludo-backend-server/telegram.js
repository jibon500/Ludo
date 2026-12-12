const https = require('https');
const crypto = require('crypto');
const { pool, getSettings, saveSettings, createNotification } = require('./db');

const escHtml = s =>
  String(s ?? '').replace(/[&<>"']/g, ch => ({
    '&': '&amp;',
    '<': '&lt;',
    '>': '&gt;',
    '"': '&quot;',
    "'": '&#39;'
  }[ch]));

function tgApiCall(token, method, payload = {}) {
  return new Promise((resolve, reject) => {
    const cleanToken = String(token || '').trim();
    if (!cleanToken) return reject(new Error('Telegram Bot Token is missing.'));
    const body = JSON.stringify(payload);
    const req = https.request(
      {
        hostname: 'api.telegram.org',
        path: `/bot${encodeURIComponent(cleanToken)}/${method}`,
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Content-Length': Buffer.byteLength(body)
        },
        timeout: method === 'getUpdates' ? 35000 : 12000
      },
      res => {
        let raw = '';
        res.on('data', chunk => { raw += chunk; });
        res.on('end', () => {
          try {
            const json = JSON.parse(raw || '{}');
            if (!json.ok) {
              return reject(new Error(json.description || `Telegram API error (${method})`));
            }
            resolve(json.result);
          } catch (e) {
            reject(new Error(`Invalid Telegram response for ${method}`));
          }
        });
      }
    );
    req.on('timeout', () => {
      req.destroy(new Error(`Telegram request timed out (${method})`));
    });
    req.on('error', err => reject(err));
    req.write(body);
    req.end();
  });
}

let ioRef = null;
let pollingActive = false;
let pollTimer = null;
let pollOffset = 0;
let activePollToken = '';
const pendingReplyByChat = new Map(); // chatId -> { threadId, username }

function setIo(io) {
  ioRef = io;
}

function makeConnectCode() {
  return 'LUDO' + crypto.randomBytes(3).toString('hex').toUpperCase();
}

function buildConnectLink(botUsername, connectCode) {
  const cleanUser = String(botUsername || '').replace(/^@+/, '').trim();
  if (!cleanUser) return '';
  return connectCode ? `https://t.me/${cleanUser}?start=${connectCode}` : `https://t.me/${cleanUser}`;
}

function threadKeyboard(threadId, status) {
  if (status === 'closed') {
    return {
      inline_keyboard: [
        [{ text: '🔓 Reopen Ticket', callback_data: `sup_reopen:${threadId}` }]
      ]
    };
  }
  return {
    inline_keyboard: [
      [
        { text: '↩️ Reply', callback_data: `sup_reply:${threadId}` },
        { text: '🔒 Close', callback_data: `sup_close:${threadId}` }
      ]
    ]
  };
}

async function forwardUserSupportToTelegram({ threadId, userId, username, subject, message }) {
  try {
    const S = await getSettings();
    const token = String(S.telegram_bot_token || '').trim();
    const chatId = String(S.telegram_admin_chat_id || '').trim();
    if (!token || !chatId || !S.telegram_connected) return false;

    const text = [
      `💬 <b>Live Support #${Number(threadId)}</b>`,
      `👤 <b>User:</b> ${escHtml(username)} (ID: ${Number(userId)})`,
      `📌 <b>Subject:</b> ${escHtml(subject || 'Support request')}`,
      `📝 <b>Message:</b>`,
      escHtml(message)
    ].join('\n');

    const sent = await tgApiCall(token, 'sendMessage', {
      chat_id: chatId,
      text,
      parse_mode: 'HTML',
      reply_markup: threadKeyboard(threadId, 'open')
    });

    if (sent && sent.message_id) {
      await pool.query(
        'INSERT INTO telegram_support_links(chat_id, telegram_msg_id, thread_id) VALUES(?,?,?) ON DUPLICATE KEY UPDATE thread_id=VALUES(thread_id)',
        [chatId, Number(sent.message_id), Number(threadId)]
      );
    }
    return true;
  } catch (e) {
    console.error('telegram forward failed:', e.message);
    return false;
  }
}

async function sendAdminReplyFromTelegram({ token, chatId, threadId, replyText }) {
  const cleanMsg = String(replyText || '').trim().slice(0, 2000);
  if (!cleanMsg) return;

  const [[t]] = await pool.query(
    'SELECT t.id, t.user_id, t.subject, t.status, u.username FROM support_threads t JOIN users u ON u.id=t.user_id WHERE t.id=?',
    [Number(threadId)]
  );
  if (!t) {
    await tgApiCall(token, 'sendMessage', {
      chat_id: chatId,
      text: `⚠️ Support ticket #${threadId} was not found.`
    });
    return;
  }
  if (t.status === 'closed') {
    await tgApiCall(token, 'sendMessage', {
      chat_id: chatId,
      text: `🔒 Ticket #${t.id} (${t.username}) is already closed. Reopen it first if you want to reply.`,
      reply_markup: threadKeyboard(t.id, 'closed')
    });
    return;
  }

  const [r] = await pool.query(
    "INSERT INTO support_messages(thread_id,sender_type,sender_id,sender_name,message) VALUES(?, 'admin', NULL, 'Support', ?)",
    [t.id, cleanMsg]
  );
  await pool.query('UPDATE support_threads SET last_message_at=NOW() WHERE id=?', [t.id]);

  const out = {
    id: r.insertId,
    threadId: Number(t.id),
    senderType: 'admin',
    senderName: 'Support',
    message: cleanMsg,
    createdAt: new Date().toISOString()
  };

  const notif = await createNotification(
    t.user_id,
    'Support Replied',
    cleanMsg.slice(0, 450),
    'support',
    '/support/' + t.id,
    ioRef
  );

  if (ioRef) {
    ioRef.to('support-thread-' + t.id).emit('support_message', out);
    ioRef.to('u' + t.user_id).emit('support_message', out);
    ioRef.to('u' + t.user_id).emit('notification', notif);
    ioRef.to('support-admins').emit('support_message', out);
  }

  await tgApiCall(token, 'sendMessage', {
    chat_id: chatId,
    text: `✅ Reply sent to <b>${escHtml(t.username)}</b> (Ticket #${t.id}).`,
    parse_mode: 'HTML'
  });
}

async function handleTelegramUpdate(update, token) {
  const S = await getSettings();
  const expectedChatId = String(S.telegram_admin_chat_id || '').trim();

  if (update.callback_query) {
    const cq = update.callback_query;
    const chatId = String(cq.message?.chat?.id || cq.from?.id || '');
    const data = String(cq.data || '');

    if (!expectedChatId || chatId !== expectedChatId) {
      await tgApiCall(token, 'answerCallbackQuery', {
        callback_query_id: cq.id,
        text: 'Unauthorized: Please connect this Telegram as Admin from the Admin Panel first.',
        show_alert: true
      }).catch(() => {});
      return;
    }

    const [action, rawThreadId] = data.split(':');
    const threadId = Number(rawThreadId);
    if (!Number.isInteger(threadId) || threadId <= 0) {
      await tgApiCall(token, 'answerCallbackQuery', { callback_query_id: cq.id }).catch(() => {});
      return;
    }

    const [[t]] = await pool.query(
      'SELECT t.id, t.user_id, t.status, t.subject, u.username FROM support_threads t JOIN users u ON u.id=t.user_id WHERE t.id=?',
      [threadId]
    );

    if (!t) {
      await tgApiCall(token, 'answerCallbackQuery', {
        callback_query_id: cq.id,
        text: 'Ticket not found.',
        show_alert: true
      }).catch(() => {});
      return;
    }

    if (action === 'sup_reply') {
      if (t.status === 'closed') {
        await tgApiCall(token, 'answerCallbackQuery', {
          callback_query_id: cq.id,
          text: 'This ticket is closed.',
          show_alert: true
        }).catch(() => {});
        return;
      }
      pendingReplyByChat.set(chatId, { threadId: t.id, username: t.username });
      await tgApiCall(token, 'answerCallbackQuery', {
        callback_query_id: cq.id,
        text: `Type your reply for ${t.username} (#${t.id})`
      }).catch(() => {});
      await tgApiCall(token, 'sendMessage', {
        chat_id: chatId,
        text: `↩️ <b>Replying to Ticket #${t.id} (${escHtml(t.username)})</b>\nSend your reply message now (or send /cancel):`,
        parse_mode: 'HTML',
        reply_markup: {
          force_reply: true,
          input_field_placeholder: `Reply to ${t.username} (#${t.id})...`
        }
      });
      return;
    }

    if (action === 'sup_close') {
      await pool.query("UPDATE support_threads SET status='closed' WHERE id=?", [t.id]);
      if (pendingReplyByChat.get(chatId)?.threadId === t.id) {
        pendingReplyByChat.delete(chatId);
      }
      const notif = await createNotification(
        t.user_id,
        'Support Ticket Closed',
        `Your support ticket "${t.subject}" has been closed by support.`,
        'support',
        '/support/' + t.id,
        ioRef
      );
      if (ioRef) {
        ioRef.to('support-thread-' + t.id).emit('support_closed', { threadId: Number(t.id) });
        ioRef.to('u' + t.user_id).emit('support_closed', { threadId: Number(t.id) });
        ioRef.to('u' + t.user_id).emit('notification', notif);
      }
      await tgApiCall(token, 'answerCallbackQuery', {
        callback_query_id: cq.id,
        text: `Ticket #${t.id} closed.`
      }).catch(() => {});
      if (cq.message?.message_id) {
        await tgApiCall(token, 'editMessageReplyMarkup', {
          chat_id: chatId,
          message_id: cq.message.message_id,
          reply_markup: threadKeyboard(t.id, 'closed')
        }).catch(() => {});
      }
      await tgApiCall(token, 'sendMessage', {
        chat_id: chatId,
        text: `🔒 Ticket #${t.id} (${escHtml(t.username)}) closed. Messages are now finished.`,
        parse_mode: 'HTML'
      }).catch(() => {});
      return;
    }

    if (action === 'sup_reopen') {
      await pool.query("UPDATE support_threads SET status='open' WHERE id=?", [t.id]);
      if (ioRef) {
        ioRef.to('support-thread-' + t.id).emit('support_reopened', { threadId: Number(t.id) });
        ioRef.to('u' + t.user_id).emit('support_reopened', { threadId: Number(t.id) });
      }
      await tgApiCall(token, 'answerCallbackQuery', {
        callback_query_id: cq.id,
        text: `Ticket #${t.id} reopened.`
      }).catch(() => {});
      if (cq.message?.message_id) {
        await tgApiCall(token, 'editMessageReplyMarkup', {
          chat_id: chatId,
          message_id: cq.message.message_id,
          reply_markup: threadKeyboard(t.id, 'open')
        }).catch(() => {});
      }
      return;
    }
    return;
  }

  const msg = update.message;
  if (!msg || !msg.chat) return;
  const chatId = String(msg.chat.id);
  const text = String(msg.text || msg.caption || '').trim();
  if (!text) return;

  const senderLabel = msg.from?.username
    ? '@' + msg.from.username
    : [msg.from?.first_name, msg.from?.last_name].filter(Boolean).join(' ') || `Chat ${chatId}`;

  // Pairing flow: /start <code> or /connect <code>
  const startMatch = text.match(/^\/(?:start|connect)(?:@\S+)?(?:\s+([A-Za-z0-9_-]+))?$/i);
  if (startMatch) {
    const providedCode = String(startMatch[1] || '').trim().toUpperCase();
    const expectedCode = String(S.telegram_connect_code || '').trim().toUpperCase();

    if (expectedChatId && chatId === expectedChatId && (!providedCode || providedCode === expectedCode)) {
      await tgApiCall(token, 'sendMessage', {
        chat_id: chatId,
        text: `✅ Connected as Ludo Arena Admin (${escHtml(senderLabel)}).\nUser Live Support messages will arrive here with Reply & Close buttons.`,
        parse_mode: 'HTML'
      });
      return;
    }

    if (expectedCode && providedCode && providedCode === expectedCode) {
      await saveSettings({
        telegram_admin_chat_id: chatId,
        telegram_admin_name: senderLabel,
        telegram_connected: 1
      });
      await tgApiCall(token, 'sendMessage', {
        chat_id: chatId,
        text: `✅ <b>Admin Telegram Connected!</b>\nAdmin: ${escHtml(senderLabel)}\nChat ID: <code>${escHtml(chatId)}</code>\n\nAll user Live Support messages will be sent here with <b>Reply</b> &amp; <b>Close</b> buttons.`,
        parse_mode: 'HTML'
      });
      return;
    }

    await tgApiCall(token, 'sendMessage', {
      chat_id: chatId,
      text: expectedChatId
        ? '⛔ This bot is already paired with an Admin Telegram account.'
        : `ℹ️ To connect as Admin, open your Ludo Admin Panel -> Telegram Bot tab and click the pairing link, or send:\n/connect YOUR_CODE\nYour Chat ID: ${chatId}`
    });
    return;
  }

  // Only connected admin chat may reply to tickets
  if (!expectedChatId || chatId !== expectedChatId) return;

  if (text.toLowerCase() === '/cancel') {
    pendingReplyByChat.delete(chatId);
    await tgApiCall(token, 'sendMessage', { chat_id: chatId, text: '❎ Reply mode cancelled.' });
    return;
  }

  // Optional direct command: /reply <threadId> <message>
  const cmdReply = text.match(/^\/reply\s+(\d+)\s+([\s\S]+)$/i);
  if (cmdReply) {
    await sendAdminReplyFromTelegram({
      token,
      chatId,
      threadId: Number(cmdReply[1]),
      replyText: cmdReply[2]
    });
    return;
  }

  // 1) Check pending Reply button state
  const pending = pendingReplyByChat.get(chatId);
  if (pending && pending.threadId) {
    pendingReplyByChat.delete(chatId);
    await sendAdminReplyFromTelegram({
      token,
      chatId,
      threadId: pending.threadId,
      replyText: text
    });
    return;
  }

  // 2) Check native Telegram "reply to message" on any forwarded ticket message
  const repliedMsgId = msg.reply_to_message?.message_id;
  if (repliedMsgId) {
    const [[link]] = await pool.query(
      'SELECT thread_id FROM telegram_support_links WHERE chat_id=? AND telegram_msg_id=? LIMIT 1',
      [chatId, Number(repliedMsgId)]
    );
    if (link) {
      await sendAdminReplyFromTelegram({
        token,
        chatId,
        threadId: Number(link.thread_id),
        replyText: text
      });
      return;
    }
  }

  await tgApiCall(token, 'sendMessage', {
    chat_id: chatId,
    text: 'ℹ️ Tap the <b>↩️ Reply</b> button (or swipe-reply on a support ticket message) to respond to a user.',
    parse_mode: 'HTML'
  });
}

async function pollLoop(expectedToken) {
  if (!pollingActive || activePollToken !== expectedToken) return;
  try {
    const updates = await tgApiCall(expectedToken, 'getUpdates', {
      offset: pollOffset,
      timeout: 25,
      allowed_updates: ['message', 'callback_query']
    });
    if (Array.isArray(updates)) {
      for (const u of updates) {
        if (typeof u.update_id === 'number') {
          pollOffset = Math.max(pollOffset, u.update_id + 1);
        }
        try {
          await handleTelegramUpdate(u, expectedToken);
        } catch (err) {
          console.error('telegram update handle error:', err.message);
        }
      }
    }
  } catch (e) {
    // Back off slightly on transient network errors or 409 conflict
    if (pollingActive && activePollToken === expectedToken) {
      await new Promise(r => setTimeout(r, 3000));
    }
  }
  if (pollingActive && activePollToken === expectedToken) {
    pollTimer = setTimeout(() => pollLoop(expectedToken), 250);
  }
}

function stopPolling() {
  pollingActive = false;
  activePollToken = '';
  if (pollTimer) {
    clearTimeout(pollTimer);
    pollTimer = null;
  }
}

async function startPolling() {
  const S = await getSettings();
  const token = String(S.telegram_bot_token || '').trim();
  if (!token) {
    stopPolling();
    return false;
  }
  if (pollingActive && activePollToken === token) return true;
  stopPolling();
  try {
    await tgApiCall(token, 'deleteWebhook', { drop_pending_updates: false });
  } catch (_) { }
  pollingActive = true;
  activePollToken = token;
  pollLoop(token);
  return true;
}

async function verifyAndConnectTelegram({ botToken, botUsername, adminChatId }) {
  const S = await getSettings();
  const incomingToken = String(botToken || '').trim();
  const token = incomingToken && !incomingToken.includes('••••')
    ? incomingToken
    : String(S.telegram_bot_token || '').trim();

  if (!token) {
    throw new Error('Please enter your Telegram Bot Token from @BotFather.');
  }

  const me = await tgApiCall(token, 'getMe', {});
  const verifiedUsername = String(me.username || botUsername || '').replace(/^@+/, '').trim();
  if (!verifiedUsername) {
    throw new Error('Could not verify Bot Username from Telegram.');
  }

  const cleanAdminChatId = String(adminChatId || S.telegram_admin_chat_id || '').trim();
  const connectCode = String(S.telegram_connect_code || '').trim() || makeConnectCode();
  const connected = cleanAdminChatId ? 1 : 0;

  await saveSettings({
    telegram_bot_token: token,
    telegram_bot_username: verifiedUsername,
    telegram_admin_chat_id: cleanAdminChatId,
    telegram_connect_code: connectCode,
    telegram_connected: connected
  });

  if (cleanAdminChatId) {
    await tgApiCall(token, 'sendMessage', {
      chat_id: cleanAdminChatId,
      text: `✅ <b>Ludo Arena Support Bot Connected!</b>\nBot: @${escHtml(verifiedUsername)}\nAll user Live Support chats will appear here with Reply &amp; Close buttons.`,
      parse_mode: 'HTML'
    }).catch(() => {});
  }

  await startPolling();
  return getTelegramStatus();
}

async function disconnectTelegram() {
  stopPolling();
  pendingReplyByChat.clear();
  await saveSettings({
    telegram_connected: 0,
    telegram_admin_chat_id: '',
    telegram_admin_name: '',
    telegram_connect_code: ''
  });
  return getTelegramStatus();
}

async function sendTelegramTestMessage() {
  const S = await getSettings();
  const token = String(S.telegram_bot_token || '').trim();
  const chatId = String(S.telegram_admin_chat_id || '').trim();
  if (!token) throw new Error('Bot Token is not configured.');
  if (!chatId) throw new Error('Admin Telegram is not paired yet. Open the pairing link in Telegram and press Start.');

  await tgApiCall(token, 'sendMessage', {
    chat_id: chatId,
    text: '🔔 <b>Test Notification</b>\nYour Ludo Arena Admin Telegram Support connection is working properly!',
    parse_mode: 'HTML'
  });
  return true;
}

async function getTelegramStatus() {
  const S = await getSettings();
  const token = String(S.telegram_bot_token || '').trim();
  const maskedToken = token
    ? `${token.slice(0, 8)}••••${token.slice(-4)}`
    : '';
  const botUsername = String(S.telegram_bot_username || '').replace(/^@+/, '').trim();
  const connectCode = String(S.telegram_connect_code || '').trim();
  return {
    hasToken: Boolean(token),
    maskedToken,
    botUsername,
    adminChatId: String(S.telegram_admin_chat_id || '').trim(),
    adminName: String(S.telegram_admin_name || '').trim(),
    connected: Boolean(S.telegram_connected && S.telegram_admin_chat_id),
    connectCode,
    connectLink: buildConnectLink(botUsername, connectCode),
    pollingActive
  };
}

async function initTelegram(io) {
  if (io) setIo(io);
  const S = await getSettings();
  if (S.telegram_bot_token) {
    startPolling().catch(e => console.error('telegram startup error:', e.message));
  }
}

module.exports = {
  setIo,
  initTelegram,
  startPolling,
  stopPolling,
  verifyAndConnectTelegram,
  disconnectTelegram,
  sendTelegramTestMessage,
  getTelegramStatus,
  forwardUserSupportToTelegram
};
