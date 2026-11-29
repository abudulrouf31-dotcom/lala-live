# LALA LIVE — Independent CEO Admin Website Deployment Guide (`https://crushliveagencyapp.com`)

This standalone Black + Gold Luxury CEO Admin Website connects directly to your **existing LALA LIVE Firebase production project** without modifying, resetting, or deleting any existing user accounts, wallets, coins, diamonds, agencies, hosts, or history.

- **Custom Domain**: `https://crushliveagencyapp.com` (also supports `www.crushliveagencyapp.com` and `admin.crushliveagencyapp.com`)
- **Firebase Project ID**: `gen-lang-client-0187003112`
- **Firestore Named Database**: `ai-studio-android-2a849b98-8594-46f8-90a2-c8b7eb783ab1`
- **Cloud Functions Region**: `asia-southeast1`
- **Verified CEO Account**: `abudulrouf31@gmail.com`

---

## Step 1: Authorize `crushliveagencyapp.com` in Firebase Console (1 Minute)

1. Open [Firebase Console](https://console.firebase.google.com/) and select project **`gen-lang-client-0187003112`**.
2. Go to **Authentication → Settings → Authorized Domains → Add domain** and add:
   - `crushliveagencyapp.com`
   - `www.crushliveagencyapp.com`
   - `admin.crushliveagencyapp.com`
3. Go to **Project Settings → Your Apps → Add App → Web (`</>`)**, name it **`LALA LIVE CEO Admin Web`**, and copy:
   - `apiKey`
   - `appId`

---

## Step 2: Deploy to `https://crushliveagencyapp.com` (Choose Option A or Option B)

### Option A — Firebase Hosting (Fastest — Zero `.env` Required After Deploy!)
Firebase Hosting automatically provides `/__/firebase/init.json` for your existing project `gen-lang-client-0187003112`:

```bash
# 1. Deploy updated CEO Cloud Functions
cd backend/firebase-functions
npm install
firebase deploy --only functions --project gen-lang-client-0187003112

# 2. Build & deploy the CEO Admin Website
cd ../../admin-web
npm install
npm run build
firebase deploy --only hosting --config firebase.hosting.json --project gen-lang-client-0187003112
```

Then connect your domain:
1. Open **Firebase Console → Hosting → Add custom domain**.
2. Enter **`crushliveagencyapp.com`**.
3. Copy the DNS `A` / `TXT` records shown by Firebase into your domain registrar (GoDaddy / Namecheap / Cloudflare).
4. Firebase automatically issues a free SSL certificate so **`https://crushliveagencyapp.com`** opens live!

### Option B — One-Click Vercel or Netlify (via GitHub)
1. Push this project to GitHub from AI Studio.
2. Import the repository into **Vercel** or **Netlify** and set **Root Directory** to `admin-web` (`vercel.json` and `netlify.toml` are already configured).
3. Add these Environment Variables in Vercel/Netlify:
   - `VITE_FIREBASE_API_KEY` = *(from Step 1)*
   - `VITE_FIREBASE_APP_ID` = *(from Step 1)*
   - `VITE_FIREBASE_AUTH_DOMAIN` = `gen-lang-client-0187003112.firebaseapp.com`
   - `VITE_FIREBASE_PROJECT_ID` = `gen-lang-client-0187003112`
   - `VITE_FIREBASE_STORAGE_BUCKET` = `gen-lang-client-0187003112.firebasestorage.app`
   - `VITE_FIREBASE_MESSAGING_SENDER_ID` = `159528917068`
   - `VITE_FIRESTORE_DATABASE_ID` = `ai-studio-android-2a849b98-8594-46f8-90a2-c8b7eb783ab1`
   - `VITE_FIREBASE_FUNCTIONS_REGION` = `asia-southeast1`
4. In Vercel/Netlify **Domains**, add **`crushliveagencyapp.com`** and set the DNS record at your registrar.

---

## Step 3: Local Preview on Your PC (Optional)

```bash
cd admin-web
cp .env.example .env
# Fill VITE_FIREBASE_API_KEY and VITE_FIREBASE_APP_ID in .env
npm install
npm run dev
```
Open `http://localhost:5173` and sign in with `abudulrouf31@gmail.com`.

---

## Step 4: Optional Independent Express Admin API Server (`admin-web/server`)

```bash
cd admin-web/server
npm install
npm test
cp .env.example .env
npm start
```
On Google Cloud Run, set `FIREBASE_PROJECT_ID=gen-lang-client-0187003112`, `FIRESTORE_DATABASE_ID=ai-studio-android-2a849b98-8594-46f8-90a2-c8b7eb783ab1`, and `ALLOWED_ORIGINS=https://crushliveagencyapp.com,https://www.crushliveagencyapp.com,https://admin.crushliveagencyapp.com`.
