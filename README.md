# CloseBy — LDR Couple Widget (Android ↔ iPhone, 100% Free Tier)

Aplikasi widget Home Screen dua arah untuk pasangan LDR (**Android Native ↔ iPhone Web Companion PWA + Scriptable Widget**) menggunakan arsitektur **100% gratis** (Firebase Spark Plan + Cloudinary Free Tier + Cloudflare Workers + Cloudflare Pages).

## Struktur Proyek

```text
Lovely DC/
├── firebase/
│   ├── firestore.rules         # Security Rules ketat (anti-orphan room, atomic join/unpair, Web Push)
│   └── firestore.indexes.json  # Index subcollection moments
├── cloudflare-worker/
│   ├── src/                    # TypeScript Worker (POST /notify [FCM + Web Push], POST /cloudinary-sign, GET /widget-feed)
│   ├── wrangler.toml           # Konfigurasi Cloudflare Workers
│   └── .dev.vars.example       # Template secret lokal
├── android-app/
│   ├── app/                    # Kotlin + Compose M3 + Glance Widget + WorkManager + FCM
│   └── local.properties.example
├── web-pwa/
│   ├── public/                 # manifest.webmanifest, sw.js (Web Push iOS 16.4+), icons, _headers, _redirects
│   ├── src/                    # Vite + React + TypeScript Companion PWA (siap Cloudflare Pages)
│   └── .env.example            # Template env Web PWA
└── ios-scriptable/
    ├── closeby-widget.js       # Skrip Widget Scriptable iPhone (Small 2x2 & Medium 4x2 + offline cache)
    └── README.md               # Panduan pasang singkat di iPhone
```

---

## Fase 1 — Android App + Firebase + Cloudinary + Cloudflare Worker

### 1. Firebase (Spark Plan — Gratis)
1. Buka [Firebase Console](https://console.firebase.google.com/) → buat project (tetap di **Spark Plan**).
2. **Authentication:** Aktifkan **Email/Password** dan **Google**.
   - Salin **Web Client ID** (Google Sign-In → Web SDK configuration) untuk `GOOGLE_WEB_CLIENT_ID` di Android.
3. **Cloud Firestore:** Buat database (mis. `asia-southeast2` Jakarta), lalu tempel dan **Publish** isi [`firebase/firestore.rules`](firebase/firestore.rules) ke tab **Rules**.
4. **Android App:** Daftarkan `com.ldrwidget.app`, tambahkan **SHA-1** debug/release keystore, lalu simpan `google-services.json` ke `android-app/app/google-services.json`.
5. **Service Account (untuk Cloudflare Worker):** *Project Settings → Service accounts → Generate new private key*. Simpan JSON-nya di tempat aman (JANGAN di-commit).

### 2. Cloudinary (Free Tier — Signed Upload)
1. Daftar gratis di [Cloudinary](https://cloudinary.com/) dan catat **Cloud Name**, **API Key**, dan **API Secret**.
2. Upload foto/coretan menggunakan **Signed Upload** melalui Worker (`POST /cloudinary-sign`) sehingga tidak memerlukan preset unsigned terbuka.

### 3. Cloudflare Worker (`/cloudflare-worker`)
```bash
cd cloudflare-worker
npm install
npx wrangler login
```
Set secret wajib:
```bash
npx wrangler secret put FIREBASE_PROJECT_ID
npx wrangler secret put FIREBASE_SERVICE_ACCOUNT_EMAIL
npx wrangler secret put FIREBASE_PRIVATE_KEY
npx wrangler secret put CLOUDINARY_API_KEY
npx wrangler secret put CLOUDINARY_API_SECRET
```
Deploy:
```bash
npm run deploy
```

### 4. Android App (`/android-app`)
1. Pastikan `android-app/app/google-services.json` sudah ada dan salin `local.properties.example` → `local.properties`.
2. Build & Run dari Android Studio (JDK 17).
3. **Tips OEM (Xiaomi/Oppo/Vivo/Samsung):** Buka **Settings** di aplikasi → ketuk **"Nonaktifkan Optimasi Baterai"** agar FCM & sinkronisasi latar belakang lancar.

---

## Fase 2 — iPhone Companion PWA + Web Push iOS + Scriptable Widget (100% Gratis)

### 1. Generate VAPID Keys (Gratis — untuk Web Push iOS 16.4+)
Pilih salah satu cara di bawah (keduanya menghasilkan pasangan kunci P-256 Base64URL standar):

**Cara A — Menggunakan `web-push` CLI:**
```bash
npx web-push generate-vapid-keys
```

**Cara B — Pure Node.js (tanpa unduh paket apa pun):**
```bash
node -e "const c=require('crypto');const {publicKey,privateKey}=c.generateKeyPairSync('ec',{namedCurve:'prime256v1'});const pub=publicKey.export({format:'jwk'});const priv=privateKey.export({format:'jwk'});const x=Buffer.from(pub.x,'base64url');const y=Buffer.from(pub.y,'base64url');console.log('VAPID_PUBLIC_KEY='+Buffer.concat([Buffer.from([4]),x,y]).toString('base64url'));console.log('VAPID_PRIVATE_KEY='+priv.d);"
```

Simpan hasilnya ke secret Cloudflare Worker (JANGAN commit `VAPID_PRIVATE_KEY`):
```bash
cd cloudflare-worker
npx wrangler secret put VAPID_PUBLIC_KEY
npx wrangler secret put VAPID_PRIVATE_KEY
npx wrangler secret put VAPID_SUBJECT
```
*(Untuk `VAPID_SUBJECT`, masukkan email atau URL aplikasi, misalnya `mailto:kamu@example.com` atau `https://closeby-ldr.pages.dev`).*

### 2. Update Rules Firestore & CORS Origin Worker
1. **Publish ulang `firebase/firestore.rules`** di Firebase Console agar pemilik dokumen `users/{uid}` diizinkan menyimpan/menghapus field opsional `webPushSubscription`.
2. **Daftarkan Web App di Firebase Console:**
   - Buka *Project Settings → Your apps → Add app → Web (`</>`)*.
   - Salin nilai `apiKey`, `authDomain`, `projectId`, `messagingSenderId`, dan `appId`.
   - Setelah deploy Cloudflare Pages, tambahkan domain Pages (mis. `closeby-ldr.pages.dev`) ke *Firebase Console → Authentication → Settings → Authorized domains* agar Login Google berfungsi di Safari iPhone.
3. **Atur `ALLOWED_ORIGIN` di Cloudflare Worker:**
   - Edit `ALLOWED_ORIGIN` di `cloudflare-worker/wrangler.toml` (atau set via secret/dashboard Cloudflare) menjadi URL Cloudflare Pages kamu, misal:
     ```toml
     ALLOWED_ORIGIN = "https://closeby-ldr.pages.dev,http://localhost:5173"
     ```
   - Deploy ulang Worker (`npm run deploy`).

### 3. Deploy Web Companion PWA (`/web-pwa`) ke Cloudflare Pages (Gratis)
1. Push repo ke GitHub (atau deploy langsung via `npx wrangler pages deploy dist` dari folder `web-pwa`).
2. Di **Cloudflare Dashboard → Workers & Pages → Create → Pages → Connect to Git**:
   - **Root directory:** `web-pwa`
   - **Build command:** `npm run build`
   - **Build output directory:** `dist`
3. Tambahkan **Environment Variables** berikut di Cloudflare Pages (lihat [`web-pwa/.env.example`](web-pwa/.env.example)):
   - `VITE_FIREBASE_API_KEY`
   - `VITE_FIREBASE_AUTH_DOMAIN`
   - `VITE_FIREBASE_PROJECT_ID`
   - `VITE_FIREBASE_MESSAGING_SENDER_ID`
   - `VITE_FIREBASE_APP_ID`
   - `VITE_WORKER_BASE_URL`
   - `VITE_CLOUDINARY_CLOUD_NAME`
   - `VITE_VAPID_PUBLIC_KEY` *(sama persis dengan `VAPID_PUBLIC_KEY` di Worker)*

### 4. Pasang di iPhone Pasangan (PWA + Scriptable Widget)
Ikuti panduan langkah demi langkah di [`ios-scriptable/README.md`](ios-scriptable/README.md):
1. Buka URL Cloudflare Pages di **Safari iPhone** → **Share → Add to Home Screen**.
2. Buka ikon **CloseBy** dari Home Screen → Login → Masukkan kode ruang 6 karakter dari HP Android.
3. Buka **Pengaturan** → ketuk **Aktifkan Notifikasi Push** (wajib dibuka dari Home Screen agar didukung iOS 16.4+).
4. Ketuk **Salin konfigurasi Scriptable** → tempel ke [`ios-scriptable/closeby-widget.js`](ios-scriptable/closeby-widget.js) di aplikasi gratis **Scriptable** → tambahkan Widget Small (2x2) atau Medium (4x2) ke Home Screen iPhone.

---

## Ringkasan Endpoint Cloudflare Worker

| Endpoint | Auth | Fungsi |
| --- | --- | --- |
| `GET /health` | Publik | Cek status layanan Worker |
| `POST /notify` | `Authorization: Bearer <Firebase ID Token>` | Kirim FCM HTTP v1 (Android) & Web Push VAPID RFC 8291 `aes128gcm` (iPhone PWA) untuk `MOMENT`, `MOOD`, `POKE` |
| `POST /cloudinary-sign` | `Authorization: Bearer <Firebase ID Token>` | Terbitkan signature SHA-1 sementara untuk Signed Upload Cloudinary khusus anggota ruang |
| `GET /widget-feed?roomId=<id>` | Header `X-Widget-Secret: <secret>` | Feed JSON ringan read-only untuk Widget Scriptable iPhone & sinkronisasi |
