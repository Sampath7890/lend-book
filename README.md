# LendBook

**A simple Android app for keeping track of loans, borrowers, repayments, and due dates.**

LendBook helps individuals who lend money keep their records organised in one place.

## Website / PWA

A browser-ready Progressive Web App is included in the [pwa/](pwa/) folder. It is designed to work on desktop and mobile browsers and can be installed from a supported browser.

**Website URL after GitHub Pages is enabled and the first deployment succeeds:**  
https://sampath7890.github.io/lend-book/

The web app stores its records in that browser's local storage. It does not automatically sync with the Android app or between browsers/devices.

## Features

- **Borrower list:** Keep borrower and contact details together.
- **Loan records:** Record the principal, interest rate, tenure, interest type, and due date.
- **Repayment tracking:** Add payments with the payment date and an optional note.
- **Loan overview:** View repayment progress, amount paid, remaining balance, and loan status.
- **Interest calculator:** Compare simple and compound interest and explore repayment amounts.
- **Due-date reminders:** Enable notifications for loans that are coming due or overdue.
- **Currency selection:** Choose a supported currency for displaying amounts.

## Download

1. Open the [latest LendBook release](https://github.com/Sampath7890/lend-book/releases/latest).
2. Download **LendBook-v1.0.0.apk** from the release assets.
3. Open the downloaded APK on your Android phone.
4. Allow your browser or file manager to install apps from that source when Android asks.
5. Tap **Install**, then open LendBook.

> **Note:** LendBook is currently distributed as an early public build. Android may show a warning because the APK is installed outside the Play Store.

## Data and privacy

LendBook uses an on-device Room database for borrower, loan, and payment records in the Android app. Records are stored on the phone where they are entered; they do **not** automatically sync to another device or account. The PWA keeps its own separate records in browser local storage. Keep your own backup of important information before uninstalling the app, clearing browser data, or changing devices.

## Requirements

- Android 7.0 (API 24) or newer for the Android app.
- A modern browser for the web app.

## Technology

- Kotlin
- Jetpack Compose
- Material 3
- AndroidX Room
- Kotlin Coroutines
- Standalone HTML, CSS, and JavaScript PWA

## Project

- **Source code:** https://github.com/Sampath7890/lend-book
- **Releases:** https://github.com/Sampath7890/lend-book/releases
- **Website source:** [pwa/](pwa/)
- **Issues and feedback:** https://github.com/Sampath7890/lend-book/issues

Found a problem or have an idea? Please [open an issue](https://github.com/Sampath7890/lend-book/issues) with steps to reproduce it or details about your suggestion.

---

Made with care by [Sampath7890](https://github.com/Sampath7890).
