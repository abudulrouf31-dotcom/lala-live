# LALA LIVE — ZEGOCLOUD Zero-Trust Token04 Server

This service issues short-lived **ZEGOCLOUD Token04** credentials for the LALA LIVE Android app without ever exposing `AppSign` or `ServerSecret` in the mobile APK.

## Security Model
1. The Android app authenticates the user via Firebase Auth (Google Sign-In) and sends `Authorization: Bearer <Firebase ID Token>` to `POST /api/zego/token`.
2. This server verifies the Firebase ID token using `firebase-admin` (never trusting client-submitted `userId`).
3. This server checks Firestore:
   - `host` role requires `liveRooms/{roomId}.hostUid === uid` and `status !== "ended"`.
   - `cohost` role requires an active atomic seat lock at `activeSeatLocks/{uid}` matching `roomId` (preserving Phase 3's `ONE USER = ONE ACTIVE SEAT` rule).
   - `audience` role always receives login-only privilege (`privilege: { "1": 1, "2": 0 }`) — viewers cannot publish streams.
4. The server signs a 1-hour Token04 using `process.env.ZEGO_SERVER_SECRET` (32-byte secret from ZEGOCLOUD Console) and returns `{ token, appId, roomId, userId, role, canPublish, expiresAtMillis }`.

## Deployment (Google Cloud Run)
```bash
cd backend/zego-token-server
gcloud run deploy lala-live-zego-token \
  --source . \
  --region us-central1 \
  --allow-unauthenticated \
  --set-env-vars "ZEGO_APP_ID=<YOUR_NUMERIC_APP_ID>,FIRESTORE_DATABASE_ID=<YOUR_DB_ID>" \
  --set-secrets "ZEGO_SERVER_SECRET=zego-server-secret:latest"
```
Then enter these two non-secret values in the **AI Studio Secrets panel** for the Android app:
- `ZEGO_APP_ID` = `<YOUR_NUMERIC_APP_ID>`
- `ZEGO_TOKEN_SERVER_URL` = `https://<your-cloud-run-url>/api/zego/token`

## Local Unit Tests
```bash
node --test backend/zego-token-server/token04.test.js
```
