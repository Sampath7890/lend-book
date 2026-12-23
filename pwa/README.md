# LendBook Companion PWA

This folder contains a **separate, standalone Progressive Web App (PWA)** version of LendBook so your dad can install and use it on **iPhone (iOS)**, **Android**, and **desktop** without touching the native Android app in `app/`.

## Important Note About Data
- Because the existing Android app stores records locally on the phone using Room (no cloud/Firebase backend is configured), this PWA also keeps its data strictly on-device in the browser (`localStorage`).
- Records do not automatically sync between the Android APK and the iOS/web PWA.
- The service worker (`sw.js`) caches **only static app shell assets** (HTML, CSS, JS, manifest, icons) and never caches API calls, credentials, or financial data.

## Run Locally
Serve the `pwa/` folder over `localhost` (service workers require `https://` or `localhost`):

```bash
cd pwa
python3 -m http.server 8080
```

Then open `http://localhost:8080` in your browser.

## Host for iPhone & Android Installation
Deploy the contents of `pwa/` as a static site to any HTTPS host (for example **Netlify Drop**, **Cloudflare Pages**, **Vercel**, or **GitHub Pages**).

## Install Instructions
- **Android (Chrome / Edge):** Open the HTTPS URL, tap **Install** on the banner or open the browser menu (`⋮`) → **Install app / Add to Home screen**.
- **iOS (Safari):** Open the HTTPS URL in Safari, tap **Share** → **Add to Home Screen** → **Add**. LendBook opens full-screen without Safari's address bar.
- **Desktop (Chrome / Edge):** Open the HTTPS URL and click the install icon in the address bar.
