LUDO ARENA SERVER v2.0 DEPLOYMENT GUIDE (aaPanel / Node.js)

1. BACKUP FIRST
- Back up your existing /www/wwwroot/ludo-game/ folder and MySQL database before uploading.
- IMPORTANT: Keep your existing .env file! This ZIP intentionally omits .env so your production secrets and database are never overwritten.

2. UPLOAD & EXTRACT
- Upload ludo-backend-server.zip into /www/wwwroot/ludo-game/ and extract/overwrite the JS/HTML/package.json files.

3. CONFIGURE GMAIL SMTP FOR FORGOT PASSWORD (.env)
Add these lines to your existing /www/wwwroot/ludo-game/.env file:
  SMTP_HOST=smtp.gmail.com
  SMTP_PORT=465
  SMTP_SECURE=true
  SMTP_USER=your-gmail@gmail.com
  SMTP_PASS=your-16-char-google-app-password
  SMTP_FROM="Ludo Arena <your-gmail@gmail.com>"
(Generate a Google App Password at Google Account -> Security -> 2-Step Verification -> App passwords.)

4. INSTALL DEPENDENCIES & RESTART
In /www/wwwroot/ludo-game/:
  npm install --omit=dev
  npm run check
Then restart the Node.js project in aaPanel.

5. KEY FEATURES INCLUDED
- Sign Up: username, unique email, password + confirmPassword validation, referral code + automatic signup bonus
- Forgot Password & Reset via Gmail 6-digit verification code (/api/forgot-password, /api/reset-password)
- Automatic 2, 3, and 4 player live Ludo matchmaking (matchmaking_join { tierId, playerCount }) + live match invite alerts
- Mandatory Admin Commission % enforced on every game tier (no free / 0% commission games allowed)
- Single & Multi-Level Referral Commission system (up to 5 levels, fixed or %) + dedicated /api/referral dashboard
- Deposit & Withdraw methods (bKash / Nagad) with admin image uploads (/uploads/payments/)
- Starter in-game gifts starting from ৳2 and ৳3 (up to ৳100)
- Modern Admin Panel (/admin): Telegram Support Bot pairing (2-way Reply & Close buttons), Payment image upload, Multi-level Referral settings, User delete + balance adjust + ban, Deposits/Withdrawals approval, Notification broadcast, Full History, Live Support Inbox, Gifts & Settings
