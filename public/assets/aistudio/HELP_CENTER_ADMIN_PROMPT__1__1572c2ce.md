# LALA LIVE – MODULE 03: HELP CENTER + CEO ADMIN PANEL (support system)

Attach together with: `LALA_LIVE_Screenshots.pdf` (Help Center screens are PDF pages 70–81), the Module 01 prompt and the Agent module prompt.
Stack: Flutter app (Android + iOS) + Firebase (Auth, Firestore, Storage, FCM, Cloud Functions) + a **web Admin Panel** (Flutter Web or React) connected to the same Firebase project. Original LALA LIVE branding/illustrations only; same design system as the rest of the app.

## HARD RULES
1. Use the screenshots as a layout/functionality reference only. Do not copy their wording verbatim except short UI labels; do not reuse their mascot or any real names/IDs. FAQ answers are written by the admin in the panel (seed with placeholder answers clearly marked "edit me").
2. Every message a user sends from the Help Center goes **directly to the CEO** (see "Routing"), in real time, and the CEO's reply comes back to the user inside the app with a push notification.
3. Admin panel access is server-enforced (role-based access control, custom claims, Firestore rules, 2FA for admins). The mobile app has no admin code and no admin credentials.
4. All data from the backend. All buttons work. Loading / empty / error / offline states everywhere. Input validation on every form.
5. Report at the end: fully working / needs configuration / still to build. Do not claim something is complete unless implemented and tested.

---
# PART A – HELP CENTER IN THE APP (PDF p.70–81)

Entry points: Me → **Help Center** (shows "24h" badge when 24-hour support is on; value from admin setting), Agent Center → Support, Settings, Go Live / Withdraw / Recharge error screens ("Need help?").

## A1. Help screen (PDF p.70–76)
- Top bar: back arrow, title "Help".
- **Category grid (2 columns × 3 rows)** of selectable cards with icon: **FAQs, Livestream, Recharge, Fun Island Related, Report, Account**. Selected card has a highlighted border and tinted background. Categories are managed in the admin panel (add/rename/reorder/hide, icon).
- Below the grid, a rounded card with the selected category title and a list of **expandable questions (accordion)**: tap to expand/collapse the answer (chevron up/down). Answers support rich text, links and images.
- "FAQs" tab = the most important questions across categories (admin can pin). Seed questions (editable): why did face authentication fail; how to become an agent; why can't pending points be withdrawn; salary not received after withdrawal; how to become a coin seller; coins not received after top-up; how to leave an agency; why are live tasks missing.
- Other categories seed questions: Recharge → coins not received after top-up. Livestream → live conditions for male users; how to get a higher hourly reward. Fun Island → entrance gone, winning rewards not received. Account → logging in after forgetting the login method; changing gender. Report → why my report is not processed (answer: reporter must provide reported user's ID and evidence such as screenshots).
- Search box (added improvement) searching all questions; "Was this helpful?" yes/no per answer (stored for analytics).
- Fixed bottom bar with two buttons: **My Feedback** (secondary) and **Message Feedback** (primary).

## A2. Message Feedback → Contact Customer Service form (PDF p.77–81)
- Top bar: back, title "Contact Customer Service", **Save Draft** (saves locally + Firestore draft; restored when reopening).
- Orange hint banner: "Choose the right category to triple your response speed".
- Step 1 (required): choose **category** (single select, ticked corner when selected): **Consult, Report Complaints, Feedback, Business Cooperation**.
- Step 2 (required): choose **issue detail** (chips shown depend on category; admin-editable lists):
  - Consult: Top-up, Withdraw, Host Tasks/Rank Rewards, Facial Authentication, Change of Gender/Country, Appeal of Account Suspension, Fun Island, Account and Security, Account hacked, Invitation Reward, Platform Event, Others.
  - Report Complaints: Abuse/Harassment, Gift Fraud, Identity Impersonation, Multiple accounts, Top-up Fraud, Withdrawal Fraud, External Site Advertisement, Live broadcast violation, Violation of child safety, Report Others. (For reports, also ask for the **reported user's LALA LIVE ID** and require at least one evidence file; "Violation of child safety" and "Account hacked" are flagged **urgent/priority** automatically.)
  - Feedback: Software defect, Feature requests (hot tag), Spot Errors and Get Coins (any reward is granted only by admin through the backend, never by the client).
  - Business Cooperation: Agency Application, Agency & Host, Base Salary Host, Coin Seller Application.
- Step 3 (required): **description** multiline, max 250 characters with live counter and resize handle; placeholder asks for detail.
- **Attachments**: camera/gallery tile to add photos/videos (limit count and size, upload to Firebase Storage with progress, preview, remove); helper text asking for photos/videos.
- **Submit** button (disabled until required fields valid). Show success state with ticket number; handle failures and offline queueing.
- Anti-abuse: rate limit per user, profanity/spam filter, duplicate-ticket detection.

## A3. My Feedback (ticket history) (PDF p.76)
- Title "My Feedback". Three tabs: **Waiting for your reply** (CEO/staff replied, user must respond), **Pending** (waiting for support), **Solved**.
- Each ticket row: category + detail, short preview, ticket number, last update time, unread dot, status chip. Tap → **Ticket conversation screen**: chronological chat between user and support (text, images, video), staff replies labelled "Official support" with a verified badge (impersonation-proof), attachments, "Mark as solved", "Reopen", rating (1–5 stars + comment) after it is solved.
- Empty state: friendly original illustration + message; bottom primary button **Questioning** (start a new question → opens the Contact form).
- Push notification + in-app message in Messages → System/Official on every new reply or status change.

---
# PART B – ADMIN PANEL (web) – full control for the CEO

The Admin Panel is the control room for the **whole application**. The CEO account (role `ceo` / super admin) sees everything; other roles see only what the CEO grants. In this module build the Support section completely and scaffold the rest of the sections so later modules plug in.

## B1. Roles & security
- Roles: `ceo` (full access), `admin`, `support_manager`, `support_agent`, `finance`, `moderator`, `content_editor`. Permissions matrix editable by the CEO.
- Firebase Auth + custom claims; admin-only Firestore/Storage rules; 2FA (TOTP/email OTP) mandatory for admin accounts; session timeout; IP/device log; every admin action written to an immutable `auditLogs` collection (who, what, before/after, time, IP).
- Only the CEO can create/disable admin accounts, change roles, change configurable rules (commission rates, exchange rates, ranking rules, host task tables), and approve large withdrawals.

## B2. Support section (build fully)
- **Routing – messages go directly to the CEO**: a Cloud Function creates every new ticket in `supportTickets` with `assigneeUid = <CEO uid>` (setting `config/support.defaultAssignee`, default = CEO) and immediately sends an FCM push + in-panel real-time alert + optional email to the CEO. The CEO inbox updates live (Firestore listeners), unread badge in the sidebar and browser tab.
- The CEO may **reassign** tickets to support staff, set auto-routing rules by category (e.g. Report Complaints → moderators, Top-up/Withdraw → finance) or switch to "everything to CEO". Urgent categories (child safety, account hacked, fraud) always notify the CEO regardless of routing.
- **Inbox**: list with filters (status: New / Pending / Waiting for user / Solved; category; issue detail; priority; assignee; date range; country; agent/host/user type), search (ticket no., user ID, text), sort, bulk actions (assign, close, mark urgent), pagination.
- **Ticket view**: user card (profile, ID, level, country, VIP, agency/agent, wallet summary read-only, previous tickets, account flags, device/login history link), full conversation, attachments viewer (images/video), internal notes (not visible to the user), reply box with **canned replies / templates**, attach files, change status/priority/category, assign, merge duplicates, **quick actions** (open user profile, warn/ban/unban user, approve/reject host application, trigger refund/coin credit via finance workflow with approval, grant reward) – all through audited backend functions.
- SLA timers (first response, resolution) with highlighting of overdue tickets; satisfaction ratings and comments dashboard.
- **Reports/Complaints queue** linked to the Moderation module: reported user ID, evidence, decision (no action / warn / mute / suspend / ban), notify reporter with outcome.
- **Content management for the Help Center**: categories (create/rename/reorder/hide/icon), FAQ questions & rich-text answers per language (English, Urdu, Hindi, Arabic, … ), pin to FAQs tab, publish/unpublish, helpfulness stats, issue-detail chip lists per category, hint banner text, "24h support" toggle and working hours.
- **Support analytics**: tickets per day, by category, average first-response and resolution time, backlog, satisfaction, top FAQ questions, unresolved topics.
- Notifications settings: which events alert the CEO (push, email, sound), do-not-disturb schedule (urgent still breaks through).

## B3. Other admin sections (scaffold now, build in later modules)
Dashboard (live KPIs: online users, live rooms, revenue, top-ups, withdrawals pending, tickets open) · Users & profiles · Hosts & Agents/Agencies (approvals, commission rates, dismissals, host task tables) · Wallet & Finance (top-ups verified with payment provider, coin exchange rates/packages, withdrawal approvals, ledger viewer) · Live rooms monitor (join/force-close/ban room) · Moderation & reports · Square posts moderation · Rankings & rewards config · Gifts/Store/VIP catalog · Banners/Announcements/Official messages · Events & Activity Center · Config (all configurable rules) · Admin users & roles · Audit logs.

---
# DATA MODEL (Firestore)
- `helpCategories/{id}`: order, icon, visible, titles{lang}
- `helpArticles/{id}`: categoryId, question{lang}, answer{lang}, pinned, published, helpfulYes, helpfulNo
- `supportConfig/main`: defaultAssigneeUid (CEO), routingRules[], hintBanner, issueDetails{category:[...]}, supportHours, is24h
- `supportTickets/{id}`: number, userUid, category, detail, description, reportedUserId, attachments[], status, priority, assigneeUid, createdAt, updatedAt, firstResponseAt, solvedAt, rating{stars,comment}, lastMessage, unreadForUser, unreadForStaff
- `supportTickets/{id}/messages/{mid}`: senderType(user|staff|system), senderUid, text, attachments[], createdAt, internalNote(bool)
- `supportDrafts/{uid}`: draft form content
- `cannedReplies/{id}`, `auditLogs/{id}`, `adminUsers/{uid}` (role, permissions, 2fa)
- Security rules: a user can create tickets and read/write only their own ticket thread (no internal notes); staff access by role and assignment; CEO all; no client writes to status, assignee, rating-after-lock, audit logs or config.

# CLOUD FUNCTIONS
- `onTicketCreate`: validate, number the ticket, route to CEO/staff, FCM + email alert, auto-flag urgent categories.
- `onStaffReply`: push to user, set status "Waiting for your reply", write Official message.
- `onUserReply`: reopen/mark pending, notify assignee.
- Scheduled: SLA checks, auto-close solved tickets after N days, reminders to CEO about overdue tickets.
- Callable (admin only, role-checked, audited): assignTicket, changeStatus, applyModerationAction, grantRewardOrRefund (with approval workflow).

# BUILD ORDER
1) Help screens + FAQ content from Firestore. 2) Contact form + uploads + drafts. 3) Tickets + My Feedback conversation. 4) Admin panel login/roles/2FA + CEO inbox with live routing. 5) Ticket tools, canned replies, analytics. 6) Help content management. Test end-to-end: user submits → CEO receives instantly → CEO replies → user gets push and sees the reply in My Feedback.
