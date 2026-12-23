# LendBook Companion PWA

This folder contains the standalone Progressive Web App (PWA) version of LendBook. It runs in a browser on iPhone, Android, and desktop without changing the native Android app in `app/`.

## Live website

The GitHub Pages deployment is configured to publish the contents of this folder:

**https://sampath7890.github.io/lend-book/**

The first deployment will become available after GitHub Pages is set to use **GitHub Actions** as its publishing source and the `Deploy LendBook PWA to GitHub Pages` workflow completes successfully.

## Data storage

- The PWA stores records in the current browser's `localStorage`.
- It does not sync records with the Android app or between browsers/devices.
- Clearing browser site data can delete the PWA's local records. Export or otherwise back up important information before clearing browser data.
- The service worker caches only static app-shell assets (HTML, CSS, JavaScript, manifest, and icons). It does not cache financial records, credentials, or API responses.

## Run locally

Serve the `pwa/` folder over `localhost` (service workers require `https://` or `localhost`):

```bash
cd pwa
python3 -m http.server 8080
```

Then open `http://localhost:8080` in your browser.

## GitHub Pages deployment

The workflow at `.github/workflows/deploy-pwa.yml` uploads this folder as the website root. It runs when changes to `pwa/` are pushed to the `web-deploy` branch, and can also be started manually from the GitHub Actions tab.

For the initial setup, open the repository's **Settings → Pages** and set **Build and deployment → Source** to **GitHub Actions**. Then check the **Actions** tab for the `Deploy LendBook PWA to GitHub Pages` workflow.

## Install on a device

- **Android (Chrome / Edge):** Open the HTTPS website, then use the browser menu (⋮) → **Install app** or **Add to Home screen**.
- **iOS (Safari):** Open the HTTPS website in Safari, tap **Share** → **Add to Home Screen** → **Add**.
- **Desktop (Chrome / Edge):** Open the website and use the install icon in the address bar when offered.
