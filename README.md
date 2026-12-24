# LendBook

**LendBook** is a clean, offline-first **personal lending ledger** designed to look and feel like your phone's contacts app. Instead of juggling paper notebooks or spreadsheets, every person who has borrowed money appears as an alphabetical contact card—tap a person to see what they owe, their interest rate, fixed tenure, days remaining, and a built-in **Payment Noter** for recording flexible partial payments anytime.

This repository contains two components:
1. **Native Android App (`app/`)** — Built with Kotlin, Jetpack Compose, Material 3, and Room (SQLite), with 120 Hz high-refresh-rate support and daily due-date push notifications.
2. **Standalone Companion PWA (`pwa/`)** — A lightweight Progressive Web App (HTML/CSS/JS) that can be installed on **iOS (Safari)**, **Android (Chrome/Edge)**, and **desktop** for standalone, app-like use.

> **Privacy Note:** Both the Android app and the companion PWA store all lending records **strictly on the device**. There is no cloud backend, account login, analytics, or external server sync in this repository. Data in the Android APK and the browser PWA are stored separately and do not automatically sync.

---

## How the App Works (User Flow)

1. **Contacts-Style Home Screen:** Borrowers are grouped alphabetically (`A–Z`) with search by name or phone and status filter chips (**All**, **Active**, **Due Soon**, **Overdue**, **Settled**).
2. **Portfolio Summary Card:** Displays the headline **Remaining Balance (with Interest)** across active loans, along with **Lent Out Money** (principal), **Interest**, **Total Amount**, **Collected Amount**, and active borrower/loan counts.
3. **In-App Reminder Banner & Daily Alerts:** When any loan is overdue or approaching its tenure deadline, a dismissible reminder banner appears below the summary card with quick **View Overdue / View Due Soon** and **Set Alerts / Alerts On** actions. The top-bar bell icon also shows an indicator dot when loans need attention.
4. **Multiple Loans per Contact:** If you lend to the same person multiple times with different dates, rates, or terms, LendBook keeps them grouped under a single contact with a loan count badge, a **Combined Summary** strip, and **loan switcher chips** inside the detail screen.
5. **Flexible Payments Inside Fixed Tenure:** Borrowers can pay any amount whenever they have money. Each loan tracks its agreed fixed tenure (in months), start date, due date, days left/overdue, repayment progress bar, and full itemized payment history.
6. **Interest Mode Choice (Per Loan):**
   - **Fixed Tenure:** Interest is computed for the full agreed tenure.
   - **Reducing Balance:** Early partial payments lower the unpaid principal going forward, reducing total interest accrued and displaying an **"Early payments saved ₹X in interest"** badge.
7. **Quick Call & Custom SMS Updates:** Tap **Call** to open the dialer or **Send Update** to generate a prefilled SMS/Share summary showing total paid, remaining balance, and days remaining (automatically combined across all active loans if the person has multiple).
8. **Interest Calculator Tab:** A standalone tool with **Simple Flat** vs **Compound** interest, tenure presets, dynamic **Custom Payments Made** rows (add, edit, remove, clear), and a **Simple Summary** breakdown (`Amount Lent`, `Interest`, `Total`, `Paid Amounts`, and `Total Amount to be Paid`).
9. **Multi-Currency Formatting:** Switch between `INR (₹)` (with Indian lakh grouping like `₹1,50,000`), `USD ($)`, `EUR (€)`, `GBP (£)`, and `AED`.

---

## Features Overview

### Android App (`app/`)
- Contact-grouped borrower directory with alphabetical sections, instant search, and status filters
- Hero summary card showing **Remaining Balance (with Interest)** + 4-metric breakdown
- Multiple separate loans per person with contact auto-link suggestion and loan switcher chips
- **Simple Flat** and **Compound** interest types
- **Fixed Tenure** and **Reducing Balance** calculation modes per loan
- Flexible payment noter with quick-fill chips (`Full Balance`, `Half`, `1000`, `5000`), date picker, and note tags
- In-app overdue/due-soon reminder banner + daily **9:00 AM** local push notifications with customizable lead time (`0`, `3`, `7`, or `15` days before due date) and deep-linking directly to the most urgent loan
- Standalone Interest Calculator with dynamic custom payments
- One-tap Call & prefilled SMS/Share update messages (single & multi-loan)
- Automatic **120 Hz / high-refresh-rate** display mode selection (gracefully falls back to 60 Hz)
- Clean Emerald Material 3 design system with bundled **Outfit** & **Plus Jakarta Sans** typography

### Companion PWA (`pwa/`)
- Installable standalone app on **Android**, **iOS (Safari Add to Home Screen)**, and **desktop**
- Zero-dependency static HTML/CSS/JS matching the Emerald UI, loan math, multi-loan grouping, reminder banner, and calculator
- Safe, conservative service worker (`sw.js`) that caches **only allowlisted static app-shell assets**
- Safe offline banner that pauses write actions (adding/editing/recording payments) while offline
- Non-intrusive install prompt (`beforeinstallprompt` on Android/desktop + Safari guide modal on iOS)

---

## System Architecture (Android App)

LendBook follows a clean **MVVM + Repository** architecture with a pure Kotlin domain layer for all financial calculations:

```text
┌────────────────────────────────────────────────────────────────┐
│                        UI Layer (Compose)                      │
│  HomeScreen • BorrowerDetailScreen • AddEditBorrowerScreen     │
│  InterestCalculatorScreen • ReminderSettingsDialog • Dialogs   │
│         MainActivity (Edge-to-Edge, 120 Hz, Deep Links)        │
└───────────────────────────────┬────────────────────────────────┘
                                │ collects StateFlow<LendBookUiState>
                                ▼
┌────────────────────────────────────────────────────────────────┐
│                    State Layer (ViewModel)                     │
│  LendBookViewModel (screen routing, filters, dialogs, actions) │
└───────────────────────────────┬────────────────────────────────┘
                                │ calls suspend functions / observes Flow
                                ▼
┌────────────────────────────────────────────────────────────────┐
│                    Domain Layer (Pure Kotlin)                  │
│  LoanCalculator (Simple/Compound, Fixed/Reducing, Grouping,    │
│  Portfolio Summary, Currency Formatting, SMS Message Builder)  │
└───────────────────────────────┬────────────────────────────────┘
                                │
                                ▼
┌────────────────────────────────────────────────────────────────┐
│                Data Layer (Room + SharedPreferences)           │
│  LendBookRepository ──► LendBookDao ──► LendBookDatabase (v3)  │
│  (Currency & Reminder Settings stored in SharedPreferences)    │
└────────────────────────────────────────────────────────────────┘
                                ▲
                                │ one-shot read on Dispatchers.IO
┌───────────────────────────────┴────────────────────────────────┐
│                    Notifications Pipeline                      │
│  DueReminderScheduler (AlarmManager, Channel, Deep-Link Intent)│
│  DueReminderReceiver (BroadcastReceiver + goAsync)             │
│  ReminderBootReceiver (reschedules alarm on BOOT_COMPLETED)    │
└────────────────────────────────────────────────────────────────┘
```

### State & Navigation Flow
- `MainActivity` initializes `LendBookDatabase` and `LendBookRepository`, enables edge-to-edge display, requests the highest supported display refresh rate via `enableHighRefreshRate()`, refreshes the daily reminder alarm if enabled, and handles deep-link intents from tapped notifications.
- `LendBookViewModel` combines Room `Flow` emissions, currency & reminder preferences, search query, status filter, dialog visibility, and the current `AppScreen` sealed route (`Home`, `Calculator`, `Detail`, `AddEdit`) into a single immutable `StateFlow<LendBookUiState>`.
- Compose screens collect state via `collectAsStateWithLifecycle()` and use `BackHandler` on secondary screens for predictable back navigation.

---

## Project Structure

```text
.
├── .github/workflows/
│   ├── ci.yml                        # Pull-request and main-branch validation (Android + PWA)
│   ├── build-apk.yml                 # GitHub Actions: build APKs and publish tagged releases
│   └── deploy-pwa.yml                # GitHub Actions: deploy the PWA to GitHub Pages
├── app/
│   ├── build.gradle.kts              # Module config (minSdk 24, targetSdk 37, Compose, Room)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml   # Permissions, hardware accel, receivers
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt
│       │   │   ├── data/
│       │   │   │   ├── BorrowerEntity.kt
│       │   │   │   ├── BorrowerWithPayments.kt
│       │   │   │   ├── LendBookDao.kt
│       │   │   │   ├── LendBookDatabase.kt     # Room v3 + MIGRATION_2_3
│       │   │   │   ├── LendBookRepository.kt
│       │   │   │   └── PaymentEntity.kt
│       │   │   ├── domain/
│       │   │   │   └── LoanCalculator.kt       # Interest math, grouping, formatting
│       │   │   ├── notifications/
│       │   │   │   ├── DueReminderReceiver.kt
│       │   │   │   ├── DueReminderScheduler.kt
│       │   │   │   └── ReminderBootReceiver.kt
│       │   │   └── ui/
│       │   │       ├── DisplayRefreshRate.kt   # 120 Hz / max refresh mode helper
│       │   │       ├── LendBookViewModel.kt
│       │   │       ├── components/
│       │   │       │   ├── CommonComponents.kt
│       │   │       │   ├── CurrencyPickerDialog.kt
│       │   │       │   ├── MessageLauncher.kt
│       │   │       │   └── ReminderSettingsDialog.kt
│       │   │       ├── screens/
│       │   │       │   ├── AddEditBorrowerScreen.kt
│       │   │       │   ├── BorrowerDetailScreen.kt
│       │   │       │   ├── HomeScreen.kt
│       │   │       │   └── InterestCalculatorScreen.kt
│       │   │       └── theme/
│       │   │           ├── Color.kt
│       │   │           ├── Theme.kt
│       │   │           └── Type.kt
│       │   └── res/                  # Adaptive launcher icon, fonts, strings, drawables
│       └── test/java/com/example/
│           └── LoanCalculatorTest.kt # JVM unit tests for interest, grouping & messages
├── pwa/                              # Standalone installable web app (iOS / Android / Desktop)
│   ├── index.html                    # iOS standalone meta tags, viewport-fit=cover, shell
│   ├── styles.css                    # Emerald design system + safe-area inset handling
│   ├── app.js                        # Full client-side LendBook app & calculator
│   ├── manifest.webmanifest          # Web App Manifest (standalone, icons, colors)
│   ├── sw.js                         # Conservative static-only service worker
│   ├── icons/                        # 192, 512, maskable-512, apple-touch-icon, favicon
│   └── README.md                     # PWA run & deployment notes
├── build.gradle.kts
├── settings.gradle.kts
└── gradle/libs.versions.toml
```

---

## Loan Calculation Logic

All financial math lives in `LoanCalculator.kt` (Android) and is mirrored in `pwa/app.js`:

- **Simple Flat Interest:**
  `Interest = Principal × (Rate / 100) × (TenureMonths / 12)`
- **Compound Interest (Annual Compounding):**
  `Interest = Principal × (1 + Rate / 100)^(TenureMonths / 12) - Principal`
- **Reducing Balance Mode:**
  Steps chronologically through every payment made before the due date inside `[startDate, dueDate]`. For each interval between payments, interest accrues only on the **remaining unpaid principal** using the exact calendar fraction `(segmentDays / totalTenureDays) × tenureYears`.
  - When there are **zero early payments**, Reducing Balance matches Fixed Tenure exactly.
  - `interestSaved = max(0, fixedBaselineInterest - totalInterest)`
- **Loan Status Rules:**
  - `SETTLED` — `remainingBalance <= 0.01`
  - `OVERDUE` — `daysLeft < 0`
  - `DUE_SOON` — `0 <= daysLeft <= 30`
  - `ACTIVE` — `daysLeft > 30`
- **Multi-Loan Contact Grouping:**
  Loans are grouped using `contactKey = "${name.trim().lowercase()}|${phone.trim()}"`. Portfolio counts track both unique active borrowers and total active loans.
- **Currency Formatting:**
  `INR` uses explicit Indian lakh/crore grouping (`₹1,50,000`) for consistent rendering across Android and JDK environments; other currencies use standard `en-US` grouping.

---

## Database & Preferences (Android)

- **Database:** Room SQLite (`LendBookDatabase`, **version 3**).
  - **`borrowers` table:** Loan records including `id`, `name`, `phone`, `principalAmount`, `annualInterestRate`, `interestType` (`SIMPLE` | `COMPOUND`), `interestMode` (`FIXED` | `REDUCING`), `contactKey`, `tenureMonths`, `startDateMillis`, `notes`, `createdAtMillis`.
  - **`payments` table:** Flexible payment entries linked to a loan with `id`, `borrowerId`, `amount`, `paymentDateMillis`, `note`, `createdAtMillis`.
  - **Migration (`MIGRATION_2_3`):** Safely adds `interestMode` (default `FIXED`) and `contactKey` to existing rows and backfills `contactKey` from lowercase trimmed name and phone.
- **Preferences (`SharedPreferences`):** Stores selected currency code, whether daily reminders are enabled, and `daysBeforeDue` lead time (`0`, `3`, `7`, or `15` days).

---

## Due-Date Notifications & 120 Hz Display Support

- **Reminders (`DueReminderScheduler`):**
  - Uses `AlarmManager.setInexactRepeating()` at **9:00 AM** local time daily (Play-compliant; does not require `SCHEDULE_EXACT_ALARM`).
  - Creates the `lendbook_due_reminders` notification channel and checks `POST_NOTIFICATIONS` runtime permission on Android 13+ (API 33+).
  - Marks notifications containing overdue loans as `PRIORITY_HIGH` with `CATEGORY_REMINDER`.
  - Attaches `EXTRA_CONTACT_KEY` and `EXTRA_LOAN_ID` to the tap intent so tapping a notification opens directly to the most urgent borrower's loan.
  - `ReminderBootReceiver` reschedules the alarm after device reboot when reminders are enabled.
- **High Refresh Rate (`DisplayRefreshRate.kt`):**
  - Queries `DisplayManager.getDisplay(Display.DEFAULT_DISPLAY)` and filters `supportedModes` matching the current physical resolution.
  - Sets `window.attributes.preferredDisplayModeId` to the highest available refresh rate (e.g., 120 Hz or 90 Hz) on `onCreate` and `onResume`.
  - Hardware acceleration is explicitly enabled in `AndroidManifest.xml`, and `LazyColumn` items define stable `key` and `contentType` hints for smooth frame reuse.

---

## Companion PWA (`pwa/`) Details

### Caching & Security Strategy
- **Cache name:** `lendbook-static-v1` (older caches are deleted automatically on service worker activation).
- **Allowlist-only caching:** Only static shell assets (`index.html`, `styles.css`, `app.js`, `manifest.webmanifest`, and `icons/*`) are cached.
- **HTML navigation:** Network-first so app updates load immediately, falling back to cached `index.html` only if offline.
- **Static assets:** Stale-while-revalidate for fast loads with background refresh.
- **Network-only:** Non-`GET` requests, cross-origin URLs, and anything outside the static allowlist are never cached.
- **Offline safety:** When `navigator.onLine` is `false`, an offline banner appears and loan creation, editing, deletion, and payment recording are disabled to prevent conflicting or duplicate entries.

### Running & Deploying the PWA
```bash
cd pwa
python3 -m http.server 8080
```
Open `http://localhost:8080` to test locally.

To install on phones, host `pwa/` over **HTTPS**:
- **Netlify Drop:** Drag and drop the `pwa/` folder (keeping `icons/` inside it) onto `https://app.netlify.com/drop`.
- **GitHub + Netlify / Vercel / Cloudflare Pages:** Connect this repo, set **Root / Publish directory** to `pwa`, and leave the **Build command** empty.
- **Android (Chrome/Edge):** Open the HTTPS link → tap **Install** (or menu → **Install app**).
- **iOS (Safari):** Open the HTTPS link in Safari → tap **Share** → **Add to Home Screen** → **Add**.

> When updating files inside `pwa/`, increment `CACHE_VERSION` in `pwa/sw.js` (e.g., to `lendbook-static-v2`) so installed devices pick up the new version cleanly.

---

## Tech Stack

| Layer | Android (`app/`) | Companion PWA (`pwa/`) |
| :--- | :--- | :--- |
| Language | Kotlin | Vanilla JavaScript (ES2020+) |
| UI | Jetpack Compose + Material 3 | HTML5 + CSS3 (safe-area insets) |
| State | `ViewModel` + `StateFlow` / Coroutines | In-memory state object |
| Storage | Room (SQLite) + `SharedPreferences` | Browser `localStorage` |
| Alerts | `AlarmManager` + `NotificationCompat` | In-app due/overdue banner |
| Tests | JUnit (`LoanCalculatorTest`) | Node syntax + manifest checks |
| Min / Target | Android API 24 (7.0) – API 37 | Modern iOS Safari, Chrome, Edge |

---

## Building & Testing (Android)

### Local Gradle Commands
```bash
# Run unit tests (interest math, reducing balance, multi-loan grouping, messages)
./gradlew :app:testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

### Automated GitHub Actions CI/CD
- `.github/workflows/ci.yml` runs on relevant pull requests and relevant pushes to `main`: it validates PWA syntax/manifest, runs the PWA backup tests, compiles Android, runs Android unit tests, and assembles a debug APK. It uses a temporary CI-only debug key and does not need release-signing secrets.
- Every push to `main` deploys the `pwa/` folder to GitHub Pages and builds a debug APK. The APK is available from the workflow run's **Artifacts** for 30 days.
- To publish an Android release, push a version tag such as `v1.2.0`. The workflow builds a release APK, sets its displayed version from the tag, assigns an increasing Android version code, and attaches it to a new GitHub Release.
- Before the first tagged release, add repository Actions secrets: `ANDROID_KEYSTORE_BASE64` (for example, output from `base64 -w 0 my-upload-key.jks`), `ANDROID_KEYSTORE_PASSWORD`, and `ANDROID_KEY_PASSWORD`. The keystore alias must be `upload`, matching the Gradle signing configuration. Use the same keystore for every release so existing installations can update without uninstalling. Add these under **Settings → Secrets and variables → Actions**; never commit or paste the keystore or passwords into chat.
- Do not commit the keystore or passwords. Android requires a new version code for each installable update, even when the displayed version name is unchanged.
- The previous CI release used a temporary signing key, so the first release signed with the permanent key may not update that older APK in place. Back up important records before switching signing keys or uninstalling; subsequent releases using the same permanent key can update normally.

The PWA and Android app store records locally and separately. Publishing either update does not sync or alter a user's saved records.

---

## License

This project is maintained as a personal lending utility. Add a license file if you plan to distribute or accept external contributions.
