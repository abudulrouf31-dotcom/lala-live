# LALA LIVE – MODULE 02: AGENT & AGENCY SYSTEM (complete build spec)

Attach together with: `LALA_LIVE_Screenshots.pdf` (Agent screens are PDF pages 36–69) and the Module 01 prompt.
Same rules as Module 01: Flutter (Android + iOS), Firebase (Auth, Firestore, Storage, FCM), original LALA LIVE branding/icons/illustrations, same design system (deep violet, midnight, purple, subtle gold; dark + light). Use the screenshots only as a reference for screen structure, options and behaviour.

## HARD RULES
1. Do not copy any real names, IDs, avatars, earnings or numbers visible in the screenshots. They are sample data from another app. Every number in LALA LIVE must come from the backend (Firestore/Cloud Functions). Show empty states when there is no data.
2. All commission, earnings, ranking and level calculations run on the backend (Cloud Functions). The app only displays results. Clients must never be able to write balances, commissions, ranks or levels.
3. All rates, thresholds and rules below (percentages, hours, days, points) are configurable values in a `config/agentRules` document editable by admin. The values in this spec are only defaults taken from the reference screens.
4. Every visible button, tab, filter, date picker, search box and popup must work. Include loading, empty, error and offline states.
5. Do not use real third-party brand logos/mascots. Instagram is not used. Do not invent payment/withdrawal behaviour: withdrawal requests are created in the app and approved/paid by admin; show real status.
6. Report at the end: fully working / needs external configuration / still to build. Do not claim a feature is done unless it is implemented and tested.

## ENTRY POINT
- On the Me tab, the Agent card (Agent / Add Host / Invite Agent / Coins Trading, plus Agent Rewards, Agent Ranking, Diamond Agent, Agent Activities) opens the Agent Center.
- If the user is not an agent: show "Apply to become an agent" (form + verification, status Pending / Approved / Rejected). Only approved agents see the Agent Center below.
- Agent Center has a top bar: back, Agent badge button (opens agent level/info), notification bell (agent notifications).

## AGENT CENTER HEADER (shown on all 3 tabs) – PDF p.36–37, 38, 50
- Agency name, agent level badge (S/A/B/D… from config).
- Circular progress ring (e.g. 20%) with "Max" level label = progress to next agent level.
- Three tabs: **Make Money**, **Manage**, **Data**.

## TAB 1 – MAKE MONEY (PDF p.36–37)
- **Earned Today** (with "?" help popup) and **Points** with a **Withdraw** button.
- **Accumulated Earnings** line (running total).
- Help popup text (implement as content): Earned Today = host commission + invite-agent commission + payment earnings + rank rewards + task rewards. Accumulated Earnings = historical sum of those five. Host commission = agent commission rate × host earnings. Invite-agent commission = (agent commission rate − invited agent's rate) × invited agent's earnings. Payment earnings = reward for completing an order payment as a payer. Data refreshes every 30 minutes.
- Rotating banner (e.g. monthly agent invitation ranking with country list and date range) – admin-managed banners.
- **Earning Tools** grid: Add Host, Invite Agent, Coins Trading, Support, Ranking (Agent), Reward (Agent).
- **Earn Money – Learn Promotion**: list of admin-managed articles/guides with tag (Original), views count and reads count. Tapping opens the article. Admin can add/edit articles. Keep content policy-compliant.

## TAB 2 – MANAGE (PDF p.38)
- **Host Incentive Tools** (cards with "Hot" tag): Super Funds Management (shows balance), Super Salary, Super Rank, Super Party. Each opens its own screen backed by admin-configured programmes. Build the screens with real data; if a programme is not enabled for the agent, show a clear "not available" state.
- **Host Management**: My Host (count), Base Salary Host (count), Host Application, Add Host, Host Group.
- **Invite Agent**: My Agency (count of invited agents), Invite Agent.
- **Platform Rewards**: Ranking, Reward, Activity Center.
- More sections can scroll below; keep structure extensible.

## SCREEN – MY HOST (PDF p.39–40, 41)
Two tabs at top: **Host** and **Invite Agent**.
Host tab:
- Filters: period dropdown (Last 30 days / Today / Yesterday / This week / This month…), **Select date** (calendar bottom-sheet, range selection, future dates disabled), two dropdown filters (e.g. level / status – "All"), search by ID or nickname with Search button.
- **My Commission** banner with total commission for the selected period.
- Table (horizontally scrollable, sticky first column): User (avatar, name, flag, ID with copy, app tag, online dot), Level, Hourly Wage (Ordinary / tier / "/"), Live duration (sortable), Party host duration, Earnings (sortable), Commission (sortable), row arrow → **Host Detail** screen (daily breakdown of live duration, earnings, commission, violations).
- Pagination / infinite scroll, pull-to-refresh, empty state.

## SCREEN – INVITE AGENT LIST (PDF p.42–46)
- Same filters (period, Select date, search).
- Table: User, Level (A/B/D…), Number of hosts, Earnings, Commission ratio (%), Commission, Host performance, Time to bind (sortable).
- Row opens invited-agent detail (their hosts summary, earnings, commission for me).
- Empty state when no results (PDF p.46).

## SCREEN – INVITE AGENT (LINK/SHARE) (PDF p.53)
- Unique invite link per agent (generated by backend, e.g. `https://<your-domain>/a/<code>`), **Copy** button.
- Explanation: after successful invitation the agent earns commission on the invited agent's income.
- Share to Facebook, Messenger, WhatsApp, Line, More + **Click to share** (system share sheet). Use only official share intents.
- Invite flow: invited user opens link → app/store → registers → applies as agent → binds to inviter (store `invitedBy`, `boundAt`).

## SCREEN – ADD HOST
- Search a user by ID/nickname, send invitation (or share host invite link/code). Backend rules: user must be 18+, not already in an agency, not blocked, face/identity verification status shown if required by config.
- Invitation states: Sent / Accepted / Declined / Expired.

## SCREEN – HOST APPLICATION (PDF p.51–52)
- Help "?" icon opens Rules popup.
- Search + status chips: **Pending**, **Quit**, **Rejected**; list of requests (host info, request type: join / leave agency, date, Approve / Reject buttons). "No more" empty state.
- Rules (configurable defaults):
  1. A leave-agency request not processed by the agent within 7 days → host leaves automatically.
  2. A host who has not attempted face authentication can quit directly after the first application, without agent approval.
  3. A host who joined less than 1 day ago can quit directly after the first leave request.
  4. After submitting a leave request, the host cannot submit another within 30 days (approved or declined).
  5. The agent can still approve a leave request within 14 days after the first rejection.
- Backend enforces all of these with scheduled Cloud Functions; send notifications to both sides.

## SCREEN – AGENT RANKING (PDF p.47–50)
Header tabs: **Count**, **Income**, **Elite Agent** (New tag), "?" rules button.
- **Count**: ranking of agents by number of qualifying hosts today. Filters: category chip (All), country selector (multi-select with flags), period switch (Today / history). Countdown timer to next reset. Notice banner explaining the criterion (e.g. counts female hosts of the selected country with live duration ≥ 1h; hosts leaving an agency have a 45-day cooldown – configurable text). Rows: rank medal (1–3) / number, avatar, name, flag, level badge, Host count. Sticky bottom bar: "Distance from rank is: Host N".
- **Income**: date tabs (yesterday/today/tomorrow style: previous, current, next day), country selector, podium (1–3) showing prize amounts, countdown, ranking list (avatar, name, flag, income amount, prize, Agent Income badge, rank). Bottom bar: My Rank and distance to rank in income.
- **Elite Agent**: "Daily Rank" chip, multi-country selector, **History** button, banner "For display only — no rewards currently" (admin-toggle), list with rank, avatar, name, flag, level, Host count.
- **Rules popup** (configurable defaults): Mon–Thu ranked by number of hosts reaching daily live duration ≥ 1 hour and earnings ≥ 100,000 points; Fri–Sun ranked by hosts reaching weekly live duration ≥ 8 hours and earnings ≥ 300,000 points; max 2 hours of live time counted per host per day; open only to hosts and agents in designated event regions; claim prizes by the following Tuesday, unclaimed rewards expire at 00:00 the following Wednesday (use a configurable timezone).
- All ranks, distances, prizes computed by Cloud Functions on a schedule and stored in `rankings/{type}/{period}`.

## SCREEN – AGENT REWARD / ACTIVITY CENTER / SUPPORT / COINS TRADING
- **Reward (Agent)**: list of agent tasks and milestone rewards with progress, Claim button, expiry, history.
- **Activity Center**: active/upcoming campaigns, join, progress, rewards.
- **Support**: contact agent support – ticket form, ticket history, FAQ.
- **Coins Trading** (entry: Me → Agent card → Coins Trading, and Earning Tools → Coins Trading) – PDF p.67–69. Everything is a backend-verified, audited transaction (ledger entries, limits, fraud checks). No client-side balance changes. Screens:
  - **Exchange Coins** (top bar: back, **Rules** link): gradient card with **Available Points**, **Total** and **Unconfirmed** (with "?" help explaining unconfirmed points); two preset exchange packages shown as cards (coins received vs points spent; selected card has highlighted border) plus a **Customize** card that opens an amount entry (validated: min/max, step, not above available points); note banner "For agent, coins will be redeemed to your agency account by default" (tappable → explains/selects target account); **Verification Code** card with input field and a refresh-able code/captcha chip (implement with a server-issued CAPTCHA or OTP, not a client-side constant); large **Exchange Coins** button (disabled until package/amount + valid code). On success show confirmation and the new balances; on failure show clear error.
  - Exchange rates/packages/limits come from `config/coinExchange` (admin-editable, may vary by agent level); the app never computes final amounts itself, it asks a callable function `exchangeCoins` and displays the result. Idempotent, rate-limited, audit-logged.
  - **Rules** screen: admin-managed text (rates, limits, processing, restrictions).
  - **Details** (transaction history; header back + title): tabs **All / Gains / Expenses**; **Select date** filter (calendar range); list rows show description (e.g. "Transfer to <agency/user name>" or "<name> transfer to me", "Top-up"), target ID and account type in brackets (Coins account / Agent Account), timestamp, signed amount (+ green/- red) and the balance after the transaction on the right. Infinite scroll, pull-to-refresh, empty state, tap row → receipt (transaction ID, status, from/to, amounts, time).
  - Account model: user Coins account, Agent account (agency balance), Points. Transfers between agent and user accounts and top-ups are ledger entries written only by Cloud Functions (`walletLedger`), with before/after balance stored on each entry, and visible in Details. Top-ups must be verified with the payment provider server-side.
  - Safety: KYC/age check, daily limits, suspicious-pattern detection, admin review queue, immutable audit log, notifications to both parties (also appear in Messages → Withdrawal / Earnings notifications).
- **Withdraw**: from Make Money tab – amount, method (configured payout methods), status Pending / Approved / Paid / Rejected, history. Admin approves.

## TAB 3 – DATA (PDF p.54–55)
Three sub-tabs: **Overview**, **Host analysis**, **Income analysis**.
- **Overview**:
  - Card "Earnings & Commission" (with "?" help, "refreshes every 30 minutes", period dropdown Last 7 / 30 days etc.): Total earnings, Host earnings, Invite agent earnings, Total commission, Host commission, Invite agent commission.
  - Line chart (date axis, points, value labels, range slider/mini-map below). Use a chart library; support zoom/drag range.
  - Card "Host data" (period dropdown e.g. Current Week): Live duration, Valid host, Effective base salary + line chart.
  - Card "Invite agent data" (period dropdown): New, Have income + line chart.
- **Host analysis** (PDF p.56–59):
  - Card "Total number of hosts" (count) with a **Manage** button → Host Management.
  - **Hourly grade distribution** (with "?" help; "refreshes every 30 minutes, based on number of people receiving hourly tasks"): grade chips S, A, B, C, D, E, F… (horizontally scrollable), donut chart showing the share of hosts per grade, centre shows Number, label shows selected grade % (e.g. "S: 0%"). Three comparison boxes: Today, Yesterday, Same day last week.
  - Earnings card: value + line chart (date axis, range slider mini-map).
  - **Duration data** (with "?"): period dropdown (Today, Yesterday, Current Week, Last Week, This Month, Last month, Last 7 Days, Last 30 days); Live Duration and Party host duration + line chart.
  - Host list screen reachable from here is the same My Host table (Host tab) with filters: period, Select date, two "All" dropdowns (level, hourly grade), search (PDF p.59).
- **Income analysis** (PDF p.60–61):
  - **Income overview** (with "?"; period dropdown): Income (selected period) and Historical income, line chart with range slider.
  - **Income composition**: ranked horizontal bars with amount and % for Invite Agent Commission, Host commission, Payment earnings, Ranking rewards, Task reward; x-axis scale in amounts.
- Export report (CSV/PDF) – generated by backend.

## AGENT NOTIFICATIONS & OFFICIAL CONTENT (PDF p.62–66)
- Bell icon in Agent Center → agent notifications; **Official Announcement** thread (also reachable from Messages → Official Announcement). Each card: title, timestamp, Read/Unread tag, banner image, short text, "Check for Details" → full article screen. Admin-managed from the backend; official messages must be visibly distinct and impersonation-proof.
- **Agent Rules** article (default content, admin-editable):
  1. No in-platform recruiting; if an agent is reported by hosts/users for spamming "join agency" invitations, the agent ID can be permanently banned.
  2. Promoting any third-party platform is strictly prohibited (permanent ban).
  3. Agents must keep a good, stable relationship with hosts and help them improve live quality and quantity.
  4. If an agent's violation causes severe platform loss, the platform may ban the agent and take legal action.
  - **Agency Dismissal Rule**: agencies with fewer than 5 active hosts (active = minimum live length more than 6 hours) may be dismissed; a dismissed agent cannot re-apply via the invitation link and must contact the official agency specialist.
  - **Change of Agency** rules (same as Host Application rules above).
- **How to contact the platform in real time** article: new agents (within 14 days of registration) can chat with Official services directly; after two weeks, agents below level B use the customer-service function only; agents above B get a dedicated support group. Show an "Official services" shortcut in the Earning Tools grid while the agent is eligible. (Use LALA LIVE official support channels; do not hardcode WhatsApp unless the company configures it.)
- **Live Task Level Details / Host Tasks** article (explains host hourly tasks; all values configurable):
  - Host daily task depends on total live income of the recent 7 days (today + previous 6; includes Join Party and Watch Live income, excludes platform rewards).
  - If daily income increases the task reward can upgrade immediately, but a task of the same period can be claimed only once.
  - Level Task table: grade (S, A, B, C, D, E, F…) → earnings in recent 7 days threshold → task reward per hour and max hours per day (screen example: S = 50,000,000 points → 120,000/h, 4h/day; A = 22,000,000 → 70,000/h, 4h/day; build the full table from config).
  - New hosts (within 7 days of registration) get a protection policy: fixed task reward per hour, 2h/day, for 7 days.
  - Ordinary hosts (not new, recent 7-day income below the configured threshold): lowest task tier, 1h/day.
  - Notices: all task rewards are Points; income definition as above; a new live task is shown automatically on the day income reaches the target; hosts with multiple accounts, multiple IPs or multiple devices have all tasks closed (anti-fraud, enforced on backend).
  - This table drives the Hourly Wage column (Ordinary / S / A…), the Hourly grade distribution chart and the Go Live "earning rate" display. Never hardcode the numbers in the app.

## DATA MODEL (Firestore, suggested)
- `agents/{uid}`: status, level, agencyId, commissionRate, invitedBy, boundAt, inviteCode, country, verification{status,docs}
- `agencies/{id}`: name, ownerUid, createdAt, stats{hostCount, agentCount}
- `agencyHosts/{id}`: agencyId, hostUid, status(active|pending|quit|rejected), joinedAt, leaveRequest{requestedAt,status,decidedAt}
- `agentInvites/{id}`: inviterUid, inviteeUid, status, createdAt
- `hostDailyStats/{hostUid_date}`: liveSeconds, partySeconds, earnings, valid, violations
- `agentDailyStats/{agentUid_date}`: hostCommission, inviteCommission, paymentEarnings, rankRewards, taskRewards, total
- `commissionLedger/{id}`: agentUid, source, amount, refId, createdAt (append-only, written only by Cloud Functions)
- `rankings/{type}/{periodId}/entries/{rank}`
- `agentTasks`, `agentPrograms` (Super Funds / Salary / Rank / Party), `articles`, `banners`, `withdrawals`, `coinTransfers`, `supportTickets`, `config/agentRules`
- Security rules: agents read only their own data and their downline; no client writes to stats, ledger, rankings, balances or levels.

## CLOUD FUNCTIONS (backend)
- Scheduled every 30 min: recompute daily stats and agent totals.
- Commission engine: host commission and invite-agent commission formulas above, idempotent, writes ledger.
- Scheduled: ranking builders (Count / Income / Elite), reward eligibility, 7-day auto-leave, claim expiry.
- Callable: applyAsAgent, approveHost / rejectHost, requestLeave, createInviteLink, bindInvite, requestWithdrawal, transferCoins (with limits), claimReward.
- Audit log for every money-related or permission-related action; rate limiting; server-side validation of age, verification and agency membership.

## NAVIGATION MAP
Me → Agent card → Agent Center → [Make Money | Manage | Data]
Make Money → Withdraw / Help / Banner / Earning Tools / Learn Promotion article
Manage → Host Incentive Tools / My Host / Base Salary Host / Host Application / Add Host / Host Group / My Agency / Invite Agent / Ranking / Reward / Activity Center
Ranking → Count | Income | Elite Agent → Rules / History
Data → Overview | Host analysis | Income analysis

## FIRST STEP FOR THE BUILDER
Before coding, review PDF pages 36–69, produce a screen-by-screen plan, then build. Keep the module separate (`lib/features/agent/…`) so it plugs into the existing app without changing Module 01.
