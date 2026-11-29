import { initializeApp, getApps, type FirebaseApp, type FirebaseOptions } from "firebase/app";
import { getAuth, GoogleAuthProvider, type Auth } from "firebase/auth";
import { getFirestore, type Firestore } from "firebase/firestore";
import { getFunctions, type Functions } from "firebase/functions";
import { getStorage, type FirebaseStorage } from "firebase/storage";

export const DEFAULT_PROJECT_ID = "gen-lang-client-0187003112";
export const DEFAULT_DATABASE_ID = "ai-studio-android-2a849b98-8594-46f8-90a2-c8b7eb783ab1";
export const DEFAULT_FUNCTIONS_REGION = "asia-southeast1";
export const CEO_EMAIL = "abudulrouf31@gmail.com";

export interface FirebaseRuntimeServices {
  app: FirebaseApp;
  auth: Auth;
  db: Firestore;
  functions: Functions;
  storage: FirebaseStorage;
  googleProvider: GoogleAuthProvider;
  projectId: string;
  databaseId: string;
  region: string;
}

let cachedServices: FirebaseRuntimeServices | null = null;

function readEnvFirebaseConfig(): FirebaseOptions | null {
  const apiKey = String(import.meta.env.VITE_FIREBASE_API_KEY || "").trim();
  const appId = String(import.meta.env.VITE_FIREBASE_APP_ID || "").trim();
  const projectId = String(import.meta.env.VITE_FIREBASE_PROJECT_ID || DEFAULT_PROJECT_ID).trim();
  if (!apiKey || !appId) {
    return null;
  }
  return {
    apiKey,
    authDomain: String(import.meta.env.VITE_FIREBASE_AUTH_DOMAIN || `${projectId}.firebaseapp.com`).trim(),
    projectId,
    storageBucket: String(import.meta.env.VITE_FIREBASE_STORAGE_BUCKET || `${projectId}.firebasestorage.app`).trim(),
    messagingSenderId: String(import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID || "159528917068").trim(),
    appId,
  };
}

/**
 * Resolves Firebase Web SDK configuration from Vite environment variables or
 * Firebase Hosting's auto-injected `/__/firebase/init.json` endpoint.
 * Never embeds hardcoded API keys in source bundles.
 */
export async function initFirebaseAdminWeb(): Promise<
  { ready: true; services: FirebaseRuntimeServices } | { ready: false; reason: string }
> {
  if (cachedServices) {
    return { ready: true, services: cachedServices };
  }

  let options = readEnvFirebaseConfig();
  if (!options) {
    try {
      const resp = await fetch("/__/firebase/init.json", { cache: "no-store" });
      if (resp.ok) {
        const json = (await resp.json()) as Partial<FirebaseOptions>;
        if (json && json.apiKey && json.projectId) {
          options = {
            apiKey: json.apiKey,
            authDomain: json.authDomain || `${json.projectId}.firebaseapp.com`,
            projectId: json.projectId,
            storageBucket: json.storageBucket || `${json.projectId}.firebasestorage.app`,
            messagingSenderId: json.messagingSenderId || "159528917068",
            appId: json.appId || "",
          };
        }
      }
    } catch {
      // Running outside Firebase Hosting without local .env configured
    }
  }

  if (!options) {
    return {
      ready: false,
      reason:
        "Firebase Web App credentials are not configured. Copy admin-web/.env.example to admin-web/.env and set VITE_FIREBASE_API_KEY & VITE_FIREBASE_APP_ID from Firebase Console (project gen-lang-client-0187003112), or deploy to Firebase Hosting.",
    };
  }

  const databaseId = String(import.meta.env.VITE_FIRESTORE_DATABASE_ID || DEFAULT_DATABASE_ID).trim();
  const region = String(import.meta.env.VITE_FIREBASE_FUNCTIONS_REGION || DEFAULT_FUNCTIONS_REGION).trim();
  const app = getApps().length > 0 ? getApps()[0] : initializeApp(options);
  const auth = getAuth(app);
  const db = getFirestore(app, databaseId);
  const functions = getFunctions(app, region);
  const storage = getStorage(app);
  const googleProvider = new GoogleAuthProvider();
  googleProvider.setCustomParameters({ prompt: "select_account" });

  cachedServices = {
    app,
    auth,
    db,
    functions,
    storage,
    googleProvider,
    projectId: options.projectId || DEFAULT_PROJECT_ID,
    databaseId,
    region,
  };
  return { ready: true, services: cachedServices };
}

export function getFirebaseServices(): FirebaseRuntimeServices {
  if (!cachedServices) {
    throw new Error("Firebase Admin Web SDK has not been initialized yet.");
  }
  return cachedServices;
}
