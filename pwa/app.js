(() => {
  "use strict";

  const STORAGE_KEY_LOANS = "lendbook_pwa_loans_v1";
  const STORAGE_KEY_PREFS = "lendbook_pwa_prefs_v1";
  const STORAGE_KEY_DEMO_SEEDED = "lendbook_pwa_demo_seeded_v1";
  const STORAGE_KEY_LAST_BACKUP = "lendbook_pwa_last_backup_v1";
  const BACKUP_FORMAT = "lendbook-backup";
  const BACKUP_SCHEMA_VERSION = 1;
  const BACKUP_PLATFORM = "pwa";
  const APP_VERSION = "1.0";
  const DAY_MS = 86400000;

  const CURRENCIES = [
    { code: "INR", symbol: "₹", name: "Indian Rupee" },
    { code: "USD", symbol: "$", name: "US Dollar" },
    { code: "EUR", symbol: "€", name: "Euro" },
    { code: "GBP", symbol: "£", name: "British Pound" },
    { code: "AED", symbol: "AED ", name: "UAE Dirham" },
  ];

  const AVATAR_PALETTES = [
    ["#D7EFE2", "#0F5132"],
    ["#DBEAFE", "#1D4ED8"],
    ["#FEF3C7", "#B45309"],
    ["#FCE7F3", "#BE185D"],
    ["#EDE9FE", "#6D28D9"],
    ["#FFEDD5", "#C2410C"],
    ["#CCFBF1", "#0F766E"],
    ["#E0E7FF", "#3730A3"],
  ];

  // Safe runtime state
  let state = {
    loans: loadLoans(),
    prefs: loadPrefs(),
    screen: "home", // home | detail | addEdit | summary | calculator
    selectedDirection: "LENT", // LENT | BORROWED
    search: "",
    filter: "ALL",
    selectedContactKey: null,
    selectedContactDirection: "LENT",
    selectedLoanId: null,
    editingLoanId: null,
    addEditDirection: "LENT",
    prefillContact: null,
    bannerDismissed: false,
    online: navigator.onLine,
    deferredInstallPrompt: null,
    installDismissed: false,
    calc: {
      principal: "50000",
      rate: "12",
      tenureMonths: "12",
      interestType: "SIMPLE",
      payments: [{ id: 1, amount: "10000", label: "Payment 1" }],
    },
  };

  const els = {
    screenRoot: document.getElementById("screen-root"),
    bottomNav: document.getElementById("bottom-nav"),
    navLent: document.getElementById("nav-lent"),
    navBorrowed: document.getElementById("nav-borrowed"),
    navSummary: document.getElementById("nav-summary"),
    navCalc: document.getElementById("nav-calculator"),
    fabAdd: document.getElementById("fab-add"),
    fabLabel: document.getElementById("fab-label"),
    offlineBanner: document.getElementById("offline-banner"),
    installBanner: document.getElementById("install-banner"),
    installSubtitle: document.getElementById("install-subtitle"),
    installActionBtn: document.getElementById("install-action-btn"),
    installDismissBtn: document.getElementById("install-dismiss-btn"),
    modalRoot: document.getElementById("modal-root"),
    toast: document.getElementById("toast"),
  };

  // --- Utilities ---
  function escapeHtml(value) {
    return String(value ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function showToast(message) {
    els.toast.textContent = message;
    els.toast.classList.remove("hidden");
    clearTimeout(showToast._timer);
    showToast._timer = setTimeout(() => els.toast.classList.add("hidden"), 2400);
  }

  function startOfDay(ms) {
    const d = new Date(ms);
    d.setHours(0, 0, 0, 0);
    return d.getTime();
  }

  function todayIso() {
    const d = new Date();
    const m = String(d.getMonth() + 1).padStart(2, "0");
    const day = String(d.getDate()).padStart(2, "0");
    return `${d.getFullYear()}-${m}-${day}`;
  }

  function msToIso(ms) {
    const d = new Date(ms);
    const m = String(d.getMonth() + 1).padStart(2, "0");
    const day = String(d.getDate()).padStart(2, "0");
    return `${d.getFullYear()}-${m}-${day}`;
  }

  function isoToMs(iso) {
    if (!iso) return startOfDay(Date.now());
    const [y, m, d] = iso.split("-").map(Number);
    return new Date(y, (m || 1) - 1, d || 1, 0, 0, 0, 0).getTime();
  }

  function computeDueDate(startMs, tenureMonths) {
    const d = new Date(startOfDay(startMs));
    d.setMonth(d.getMonth() + Math.max(1, tenureMonths));
    return d.getTime();
  }

  function daysBetween(fromMs, toMs) {
    return Math.round((startOfDay(toMs) - startOfDay(fromMs)) / DAY_MS);
  }

  function formatDate(ms) {
    return new Date(ms).toLocaleDateString(undefined, {
      day: "2-digit",
      month: "short",
      year: "numeric",
    });
  }

  function getCurrency() {
    return CURRENCIES.find((c) => c.code === state.prefs.currency) || CURRENCIES[0];
  }

  function formatIndianNumber(absAmount, hasDecimals) {
    const raw = hasDecimals ? absAmount.toFixed(2) : String(Math.round(absAmount));
    const [intPart, decPart] = raw.split(".");
    let grouped = intPart;
    if (intPart.length > 3) {
      const lastThree = intPart.slice(-3);
      const rest = intPart.slice(0, -3);
      grouped = rest.replace(/\B(?=(\d{2})+(?!\d))/g, ",") + "," + lastThree;
    }
    return decPart !== undefined ? `${grouped}.${decPart}` : grouped;
  }

  function formatMoney(amount, currency = getCurrency()) {
    const safe = Math.abs(amount) < 0.005 ? 0 : amount;
    const isNeg = safe < 0;
    const absAmt = Math.abs(safe);
    const hasDecimals = Math.abs(absAmt - Math.round(absAmt)) >= 0.005;
    const formatted =
      currency.code === "INR"
        ? formatIndianNumber(absAmt, hasDecimals)
        : absAmt.toLocaleString("en-US", {
            minimumFractionDigits: hasDecimals ? 2 : 0,
            maximumFractionDigits: hasDecimals ? 2 : 0,
          });
    return `${isNeg ? "-" : ""}${currency.symbol}${formatted}`;
  }

  function formatRate(rate) {
    const clean = Math.abs(rate - Math.round(rate)) < 0.005 ? Math.round(rate) : rate.toFixed(1);
    return `${clean}% / yr`;
  }

  function formatTenure(months) {
    if (months <= 0) return "—";
    if (months % 12 === 0) {
      const y = months / 12;
      return y === 1 ? "1 Year" : `${y} Years`;
    }
    if (months > 12) {
      const y = Math.floor(months / 12);
      const m = months % 12;
      return `${y} yr ${m} mo`;
    }
    return months === 1 ? "1 Month" : `${months} Months`;
  }

  function avatarColors(name) {
    let hash = 0;
    for (let i = 0; i < name.length; i++) {
      hash = (hash * 31 + name.charCodeAt(i)) | 0;
    }
    return AVATAR_PALETTES[Math.abs(hash) % AVATAR_PALETTES.length];
  }

  function contactKeyOf(name, phone) {
    return `${(name || "").trim().toLowerCase()}|${(phone || "").trim()}`;
  }

  // --- Persistence (local device only; never cached by Service Worker) ---
  function loadLoans() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY_LOANS);
      return raw ? JSON.parse(raw) : [];
    } catch {
      return [];
    }
  }

  function saveLoans() {
    try {
      localStorage.setItem(STORAGE_KEY_LOANS, JSON.stringify(state.loans));
    } catch {
      showToast("Could not save data on this device.");
    }
  }

  function loadPrefs() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY_PREFS);
      const parsed = raw ? JSON.parse(raw) : {};
      return {
        currency: parsed.currency || "INR",
        daysBeforeDue: Number.isFinite(parsed.daysBeforeDue) ? parsed.daysBeforeDue : 30,
      };
    } catch {
      return { currency: "INR", daysBeforeDue: 30 };
    }
  }

  function savePrefs() {
    try {
      localStorage.setItem(STORAGE_KEY_PREFS, JSON.stringify(state.prefs));
    } catch {
      // Ignore storage quota errors
    }
  }

  function seedDemoDataIfEmpty() {
    try {
      if (localStorage.getItem(STORAGE_KEY_DEMO_SEEDED) === "true") return;
      if (state.loans.length > 0) {
        localStorage.setItem(STORAGE_KEY_DEMO_SEEDED, "true");
        return;
      }
      const daysAgo = (days) => startOfDay(Date.now() - days * DAY_MS);
      const rameshKey = contactKeyOf("Ramesh Kumar", "9876543210");
      state.loans = [
        {
          id: 1001,
          contactKey: rameshKey,
          direction: "LENT",
          name: "Ramesh Kumar",
          phone: "9876543210",
          principalAmount: 100000,
          annualInterestRate: 18,
          interestType: "SIMPLE",
          interestMode: "FIXED",
          tenureMonths: 12,
          startDateMillis: daysAgo(120),
          notes: "Shop inventory expansion",
          payments: [{ id: 2001, amount: 25000, dateMillis: daysAgo(45), note: "UPI transfer" }],
        },
        {
          id: 1002,
          contactKey: rameshKey,
          direction: "LENT",
          name: "Ramesh Kumar",
          phone: "9876543210",
          principalAmount: 50000,
          annualInterestRate: 15,
          interestType: "SIMPLE",
          interestMode: "REDUCING",
          tenureMonths: 12,
          startDateMillis: daysAgo(355),
          notes: "Short-term working capital",
          payments: [{ id: 2002, amount: 10000, dateMillis: daysAgo(180), note: "Cash partial" }],
        },
        {
          id: 1003,
          contactKey: contactKeyOf("Anil Verma", "9820112233"),
          direction: "LENT",
          name: "Anil Verma",
          phone: "9820112233",
          principalAmount: 150000,
          annualInterestRate: 18,
          interestType: "SIMPLE",
          interestMode: "FIXED",
          tenureMonths: 12,
          startDateMillis: daysAgo(373),
          notes: "Vehicle down payment",
          payments: [{ id: 2003, amount: 40000, dateMillis: daysAgo(150), note: "Cash at shop" }],
        },
        {
          id: 1004,
          contactKey: contactKeyOf("Priya Nair", "9845098765"),
          direction: "LENT",
          name: "Priya Nair",
          phone: "9845098765",
          principalAmount: 50000,
          annualInterestRate: 16,
          interestType: "COMPOUND",
          interestMode: "FIXED",
          tenureMonths: 12,
          startDateMillis: daysAgo(60),
          notes: "Home renovation",
          payments: [],
        },
        {
          id: 1005,
          contactKey: contactKeyOf("Suresh Rao", "9811122334"),
          direction: "BORROWED",
          name: "Suresh Rao",
          phone: "9811122334",
          principalAmount: 150000,
          annualInterestRate: 12,
          interestType: "SIMPLE",
          interestMode: "FIXED",
          tenureMonths: 12,
          startDateMillis: daysAgo(150),
          notes: "Capital borrowed at 12%",
          payments: [{ id: 2004, amount: 30000, dateMillis: daysAgo(60), note: "Bank transfer" }],
        },
        {
          id: 1006,
          contactKey: contactKeyOf("Kavita Desai", "9898011223"),
          direction: "BORROWED",
          name: "Kavita Desai",
          phone: "9898011223",
          principalAmount: 100000,
          annualInterestRate: 10,
          interestType: "SIMPLE",
          interestMode: "FIXED",
          tenureMonths: 12,
          startDateMillis: daysAgo(90),
          notes: "Family loan at 10%",
          payments: [],
        },
      ];
      saveLoans();
      localStorage.setItem(STORAGE_KEY_DEMO_SEEDED, "true");
    } catch {
      // Ignore storage errors
    }
  }

  function requireOnlineForWrite() {
    if (!state.online) {
      showToast("You're offline. Connect to the internet to update records.");
      return false;
    }
    return true;
  }

  // --- Loan Math (matches Android LoanCalculator) ---
  function computeInterest(principal, annualRate, tenureMonths, type) {
    if (principal <= 0 || annualRate <= 0 || tenureMonths <= 0) return 0;
    const years = tenureMonths / 12;
    if (type === "COMPOUND") {
      return Math.max(0, principal * Math.pow(1 + annualRate / 100, years) - principal);
    }
    return principal * (annualRate / 100) * years;
  }

  function computeReducingInterest(principal, annualRate, tenureMonths, startMs, dueMs, type, payments) {
    if (principal <= 0 || annualRate <= 0 || tenureMonths <= 0) return 0;
    const startDay = startOfDay(startMs);
    const dueDay = startOfDay(dueMs);
    const totalDays = Math.max(1, daysBetween(startDay, dueDay));
    const tenureYears = tenureMonths / 12;

    const relevant = (payments || [])
      .filter((p) => p.amount > 0 && startOfDay(p.dateMillis) < dueDay)
      .sort((a, b) => startOfDay(a.dateMillis) - startOfDay(b.dateMillis));

    if (relevant.length === 0) {
      return computeInterest(principal, annualRate, tenureMonths, type);
    }

    let remaining = principal;
    let cursor = startDay;
    let accrued = 0;

    for (const p of relevant) {
      const payDay = Math.min(dueDay, Math.max(startDay, startOfDay(p.dateMillis)));
      const segDays = daysBetween(cursor, payDay);
      if (segDays > 0 && remaining > 0) {
        const segYears = (segDays / totalDays) * tenureYears;
        accrued +=
          type === "COMPOUND"
            ? remaining * (Math.pow(1 + annualRate / 100, segYears) - 1)
            : remaining * (annualRate / 100) * segYears;
        cursor = payDay;
      }
      remaining = Math.max(0, remaining - p.amount);
    }

    const tailDays = daysBetween(cursor, dueDay);
    if (tailDays > 0 && remaining > 0) {
      const tailYears = (tailDays / totalDays) * tenureYears;
      accrued +=
        type === "COMPOUND"
          ? remaining * (Math.pow(1 + annualRate / 100, tailYears) - 1)
          : remaining * (annualRate / 100) * tailYears;
    }

    return Math.max(0, accrued);
  }

  function summarizeLoan(loan, todayMs = Date.now()) {
    const startDay = startOfDay(loan.startDateMillis);
    const dueDay = computeDueDate(startDay, loan.tenureMonths);
    const totalDays = Math.max(1, daysBetween(startDay, dueDay));
    const elapsed = Math.max(0, daysBetween(startDay, todayMs));
    const daysLeft = daysBetween(todayMs, dueDay);
    const interestType = loan.interestType === "COMPOUND" ? "COMPOUND" : "SIMPLE";
    const interestMode = loan.interestMode === "REDUCING" ? "REDUCING" : "FIXED";

    const fixedBaseline = computeInterest(
      loan.principalAmount,
      loan.annualInterestRate,
      loan.tenureMonths,
      interestType
    );
    const totalInterest =
      interestMode === "REDUCING"
        ? computeReducingInterest(
            loan.principalAmount,
            loan.annualInterestRate,
            loan.tenureMonths,
            startDay,
            dueDay,
            interestType,
            loan.payments
          )
        : fixedBaseline;
    const interestSaved = Math.max(0, fixedBaseline - totalInterest);
    const totalPayable = loan.principalAmount + totalInterest;

    const paymentsDesc = [...(loan.payments || [])].sort(
      (a, b) => b.dateMillis - a.dateMillis || b.id - a.id
    );
    const totalPaid = paymentsDesc.reduce((sum, p) => sum + Number(p.amount || 0), 0);
    const remainingBalance = Math.max(0, totalPayable - totalPaid);
    const status =
      remainingBalance <= 0.01
        ? "SETTLED"
        : daysLeft < 0
        ? "OVERDUE"
        : daysLeft <= 30
        ? "DUE_SOON"
        : "ACTIVE";

    const direction = loan.direction === "BORROWED" ? "BORROWED" : "LENT";
    return {
      ...loan,
      direction,
      contactKey: loan.contactKey || contactKeyOf(loan.name, loan.phone),
      interestType,
      interestMode,
      startDay,
      dueDay,
      totalDays,
      daysLeft,
      totalInterest,
      interestSaved,
      totalPayable,
      totalPaid,
      remainingBalance,
      status,
      tenureProgress: status === "SETTLED" ? 1 : Math.min(1, Math.max(0, elapsed / totalDays)),
      repaymentProgress: totalPayable <= 0 ? 1 : Math.min(1, Math.max(0, totalPaid / totalPayable)),
      paymentsDesc,
    };
  }

  function formatDaysLeftShort(summary) {
    if (summary.status === "SETTLED") return "Paid in full";
    if (summary.daysLeft < 0) {
      const d = Math.abs(summary.daysLeft);
      return d === 1 ? "Overdue 1 day" : `Overdue ${d} days`;
    }
    if (summary.daysLeft === 0) return "Due today";
    if (summary.daysLeft === 1) return "1 day left";
    return `${summary.daysLeft} days left`;
  }

  function computeSpread(allSummaries) {
    const activeLent = allSummaries.filter((l) => l.direction === "LENT" && l.status !== "SETTLED");
    const activeBorrowed = allSummaries.filter((l) => l.direction === "BORROWED" && l.status !== "SETTLED");

    const lentPrincipal = activeLent.reduce((s, l) => s + l.principalAmount, 0);
    const borrowedPrincipal = activeBorrowed.reduce((s, l) => s + l.principalAmount, 0);
    const lentInterest = activeLent.reduce((s, l) => s + l.totalInterest, 0);
    const borrowedInterest = activeBorrowed.reduce((s, l) => s + l.totalInterest, 0);

    const avgLentRate =
      lentPrincipal > 0
        ? activeLent.reduce((s, l) => s + l.principalAmount * l.annualInterestRate, 0) / lentPrincipal
        : 0;
    const avgBorrowedRate =
      borrowedPrincipal > 0
        ? activeBorrowed.reduce((s, l) => s + l.principalAmount * l.annualInterestRate, 0) / borrowedPrincipal
        : 0;

    return {
      lentPrincipal,
      borrowedPrincipal,
      lentInterest,
      borrowedInterest,
      avgLentRate,
      avgBorrowedRate,
      hasBothSides: lentPrincipal > 0 && borrowedPrincipal > 0,
      netInterestSpread: lentInterest - borrowedInterest,
      rateSpread: avgLentRate - avgBorrowedRate,
      activeLentCount: activeLent.length,
      activeBorrowedCount: activeBorrowed.length,
      lentBorrowersCount: new Set(activeLent.map((l) => l.contactKey)).size,
      borrowedLendersCount: new Set(activeBorrowed.map((l) => l.contactKey)).size,
    };
  }

  function computeData() {
    const todayMs = Date.now();
    const allSummaries = state.loans.map((l) => summarizeLoan(l, todayMs));
    const spread = computeSpread(allSummaries);

    // Group by direction + contactKey so a person on both sides never collides
    const map = new Map();
    for (const loan of allSummaries) {
      const gKey = `${loan.direction}::${loan.contactKey}`;
      if (!map.has(gKey)) map.set(gKey, []);
      map.get(gKey).push(loan);
    }

    const allContacts = Array.from(map.entries())
      .map(([, groupLoans]) => {
        const ordered = groupLoans.sort((a, b) => {
          const sa = a.status === "SETTLED" ? 1 : 0;
          const sb = b.status === "SETTLED" ? 1 : 0;
          return sa - sb || a.daysLeft - b.daysLeft;
        });
        const primary = ordered[0];
        const activeLoans = ordered.filter((l) => l.status !== "SETTLED");
        const overdueCount = ordered.filter((l) => l.status === "OVERDUE").length;
        const dueSoonCount = ordered.filter((l) => l.status === "DUE_SOON").length;
        const overallStatus =
          activeLoans.length === 0
            ? "SETTLED"
            : overdueCount > 0
            ? "OVERDUE"
            : dueSoonCount > 0
            ? "DUE_SOON"
            : "ACTIVE";
        const firstChar = (primary.name.trim()[0] || "#").toUpperCase();
        return {
          direction: primary.direction,
          contactKey: primary.contactKey,
          name: primary.name,
          phone: primary.phone || ordered.find((l) => l.phone)?.phone || "",
          loans: ordered,
          activeLoans,
          loanCount: ordered.length,
          activeLoanCount: activeLoans.length,
          overdueCount,
          dueSoonCount,
          overallStatus,
          soonestDueLoan: activeLoans[0] || ordered[0],
          totalPrincipal: ordered.reduce((s, l) => s + l.principalAmount, 0),
          totalPaid: ordered.reduce((s, l) => s + l.totalPaid, 0),
          totalRemaining: ordered.reduce((s, l) => s + l.remainingBalance, 0),
          groupHeader: /^[A-Z]$/.test(firstChar) ? firstChar : "#",
        };
      })
      .sort((a, b) => a.name.toLowerCase().localeCompare(b.name.toLowerCase()));

    const activeDir = state.selectedDirection;
    const summaries = allSummaries.filter((s) => s.direction === activeDir);
    const contacts = allContacts.filter((c) => c.direction === activeDir);

    let totalLentOutPrincipal = 0;
    let totalInterestAmount = 0;
    let totalAmountWithInterest = 0;
    let totalRemainingWithInterest = 0;
    let totalCollected = 0;
    let activeLoansCount = 0;
    let overdueCount = 0;
    let dueSoonCount = 0;
    let settledCount = 0;

    for (const s of summaries) {
      totalCollected += s.totalPaid;
      if (s.status !== "SETTLED") {
        activeLoansCount++;
        totalLentOutPrincipal += s.principalAmount;
        totalInterestAmount += s.totalInterest;
        totalAmountWithInterest += s.totalPayable;
        totalRemainingWithInterest += s.remainingBalance;
      }
      if (s.status === "OVERDUE") overdueCount++;
      else if (s.status === "DUE_SOON") dueSoonCount++;
      else if (s.status === "SETTLED") settledCount++;
    }

    const portfolio = {
      totalLentOutPrincipal,
      totalInterestAmount,
      totalAmountWithInterest,
      totalRemainingWithInterest,
      totalCollected,
      activeBorrowersCount: contacts.filter((c) => c.activeLoanCount > 0).length,
      activeLoansCount,
      overdueCount,
      dueSoonCount,
      settledCount,
    };

    return { allSummaries, allContacts, spread, summaries, contacts, portfolio };
  }

  function buildContactMessage(contact) {
    const currency = getCurrency();
    const isBorrowed = contact.direction === "BORROWED";
    if (contact.loanCount === 1) {
      const l = contact.loans[0];
      if (l.status === "SETTLED") {
        return isBorrowed
          ? `Hi ${contact.name}, thank you! My loan of ${formatMoney(l.totalPayable, currency)} is fully repaid (Total repaid: ${formatMoney(l.totalPaid, currency)}). No balance remaining.`
          : `Hi ${contact.name}, thank you! Your loan of ${formatMoney(l.totalPayable, currency)} is fully paid (Total paid: ${formatMoney(l.totalPaid, currency)}). No balance remaining.`;
      }
      return isBorrowed
        ? `Hi ${contact.name}, here is my repayment update:\nTotal repaid: ${formatMoney(l.totalPaid, currency)}\nRemaining balance: ${formatMoney(l.remainingBalance, currency)}\nStatus: ${formatDaysLeftShort(l)} (Due date: ${formatDate(l.dueDay)})\nThank you!`
        : `Hi ${contact.name}, here is your loan update:\nTotal paid: ${formatMoney(l.totalPaid, currency)}\nRemaining balance: ${formatMoney(l.remainingBalance, currency)}\nStatus: ${formatDaysLeftShort(l)} (Due date: ${formatDate(l.dueDay)})\nThank you!`;
    }
    if (contact.activeLoans.length === 0) {
      return isBorrowed
        ? `Hi ${contact.name}, thank you! All ${contact.loanCount} of my loans are fully repaid (Total repaid: ${formatMoney(contact.totalPaid, currency)}).`
        : `Hi ${contact.name}, thank you! All ${contact.loanCount} of your loans are fully settled (Total paid: ${formatMoney(contact.totalPaid, currency)}).`;
    }
    const header = isBorrowed
      ? `Hi ${contact.name}, here is my repayment summary for ${contact.activeLoans.length} active loan(s):`
      : `Hi ${contact.name}, here is your summary for ${contact.activeLoans.length} active loan(s):`;
    const lines = [header];
    contact.activeLoans.forEach((l, idx) => {
      lines.push(`Loan ${idx + 1}: Remaining ${formatMoney(l.remainingBalance, currency)} • ${formatDaysLeftShort(l)}`);
    });
    lines.push(`${isBorrowed ? "Total repaid" : "Total paid"}: ${formatMoney(contact.totalPaid, currency)}`);
    lines.push(`Total remaining: ${formatMoney(contact.totalRemaining, currency)}`);
    lines.push("Thank you!");
    return lines.join("\n");
  }

  function openContactMessage(contact) {
    const body = buildContactMessage(contact);
    const phone = (contact.phone || "").trim();
    if (phone) {
      const sep = /iPad|iPhone|iPod/.test(navigator.userAgent) ? "&" : "?";
      window.location.href = `sms:${encodeURIComponent(phone)}${sep}body=${encodeURIComponent(body)}`;
    } else if (navigator.share) {
      navigator.share({ text: body }).catch(() => {});
    } else if (navigator.clipboard) {
      navigator.clipboard.writeText(body).then(() => showToast("Update message copied!"));
    }
  }

  // --- Rendering ---
  function render() {
    els.offlineBanner.classList.toggle("hidden", state.online);
    const showNav = state.screen === "home" || state.screen === "summary" || state.screen === "calculator";
    els.bottomNav.classList.toggle("hidden", !showNav);
    els.fabAdd.classList.toggle("hidden", state.screen !== "home");

    const isBorrowed = state.selectedDirection === "BORROWED";
    if (els.fabLabel) {
      els.fabLabel.textContent = isBorrowed ? "Add Lender" : "Add Borrower";
    }
    els.fabAdd.setAttribute("aria-label", isBorrowed ? "Add Lender" : "Add Borrower");

    els.navLent.classList.toggle("active", state.screen === "home" && !isBorrowed);
    els.navBorrowed.classList.toggle("active", state.screen === "home" && isBorrowed);
    els.navSummary.classList.toggle("active", state.screen === "summary");
    els.navCalc.classList.toggle("active", state.screen === "calculator");

    if (state.screen === "home") renderHome();
    else if (state.screen === "summary") renderSummary();
    else if (state.screen === "detail") renderDetail();
    else if (state.screen === "addEdit") renderAddEdit();
    else if (state.screen === "calculator") renderCalculator();
  }

  function renderHome() {
    const { summaries, contacts, portfolio } = computeData();
    const currency = getCurrency();
    const isBorrowed = state.selectedDirection === "BORROWED";
    const urgentLoans = summaries
      .filter((l) => l.status === "OVERDUE" || (l.status !== "SETTLED" && l.daysLeft <= 30))
      .sort((a, b) => a.daysLeft - b.daysLeft);
    const hasOverdue = urgentLoans.some((l) => l.status === "OVERDUE");
    const overdueOnly = urgentLoans.filter((l) => l.status === "OVERDUE").length;
    const dueSoonOnly = urgentLoans.length - overdueOnly;

    const q = state.search.trim().toLowerCase();
    const filtered = contacts.filter((c) => {
      const matchFilter =
        state.filter === "ALL" ||
        (state.filter === "ACTIVE" && c.loans.some((l) => l.status === "ACTIVE")) ||
        (state.filter === "DUE_SOON" && c.dueSoonCount > 0) ||
        (state.filter === "OVERDUE" && c.overdueCount > 0) ||
        (state.filter === "SETTLED" && c.activeLoanCount === 0);
      const matchQuery = !q || c.name.toLowerCase().includes(q) || c.phone.toLowerCase().includes(q);
      return matchFilter && matchQuery;
    });

    const groups = new Map();
    for (const c of filtered) {
      if (!groups.has(c.groupHeader)) groups.set(c.groupHeader, []);
      groups.get(c.groupHeader).push(c);
    }

    const personWord = (n) =>
      isBorrowed ? (n === 1 ? "lender" : "lenders") : n === 1 ? "borrower" : "borrowers";

    let html = `
      <header class="top-header">
        <div>
          <h1>LendBook</h1>
          <div class="subtitle">${isBorrowed ? "Money You Borrowed • Payable" : "Money Lent Out • Receivable"}</div>
        </div>
        <div class="header-actions">
          <button type="button" id="btn-backup" class="pill-btn" aria-label="Data and backup">
            Backup
          </button>
          <button type="button" id="btn-currency" class="pill-btn" aria-label="Change currency">
            ${escapeHtml(currency.code)}
          </button>
        </div>
      </header>

      <section class="hero-card ${isBorrowed ? "borrowed" : ""}" aria-label="Portfolio summary">
        <div class="hero-top">
          <div class="hero-label">${isBorrowed ? "Remaining to Pay Back (with Interest)" : "Remaining Balance (with Interest)"}</div>
          ${portfolio.overdueCount > 0 ? `<span class="overdue-chip">${portfolio.overdueCount} Overdue</span>` : ""}
        </div>
        <div class="hero-amount">${escapeHtml(formatMoney(portfolio.totalRemainingWithInterest, currency))}</div>
        <div class="hero-divider"></div>
        <div class="hero-grid">
          <div class="metric-item">
            <div class="metric-label">${isBorrowed ? "Borrowed Money" : "Lent Out Money"}</div>
            <div class="metric-value">${escapeHtml(formatMoney(portfolio.totalLentOutPrincipal, currency))}</div>
          </div>
          <div class="metric-item end">
            <div class="metric-label">${isBorrowed ? "Interest Payable" : "Interest"}</div>
            <div class="metric-value gold">${escapeHtml(formatMoney(portfolio.totalInterestAmount, currency))}</div>
          </div>
          <div class="metric-item">
            <div class="metric-label">${isBorrowed ? "Total Payable" : "Total Amount"}</div>
            <div class="metric-value">${escapeHtml(formatMoney(portfolio.totalAmountWithInterest, currency))}</div>
          </div>
          <div class="metric-item end">
            <div class="metric-label">${isBorrowed ? "Repaid So Far" : "Collected Amount"}</div>
            <div class="metric-value mint">${escapeHtml(formatMoney(portfolio.totalCollected, currency))}</div>
          </div>
        </div>
        <div class="hero-footer">
          <span>${portfolio.activeBorrowersCount} active ${personWord(portfolio.activeBorrowersCount)} • ${portfolio.activeLoansCount} active ${portfolio.activeLoansCount === 1 ? "loan" : "loans"}</span>
          <span>${portfolio.settledCount} settled</span>
        </div>
      </section>
    `;

    if (urgentLoans.length > 0 && !state.bannerDismissed) {
      const mostUrgent = urgentLoans[0];
      const totalDue = urgentLoans.reduce((s, l) => s + l.remainingBalance, 0);
      const title =
        overdueOnly > 0 && dueSoonOnly > 0
          ? `${overdueOnly} overdue • ${dueSoonOnly} due soon`
          : overdueOnly === 1
          ? "1 loan is overdue"
          : overdueOnly > 1
          ? `${overdueOnly} loans are overdue`
          : dueSoonOnly === 1
          ? "1 loan approaching due date"
          : `${dueSoonOnly} loans approaching due date`;
      html += `
        <section class="reminder-banner ${hasOverdue ? "overdue" : "due-soon"}">
          <div class="reminder-top">
            <div>
              <div class="reminder-title">${escapeHtml(title)}</div>
              <div class="reminder-sub">${escapeHtml(mostUrgent.name)} (${escapeHtml(formatDaysLeftShort(mostUrgent))}) • ${escapeHtml(formatMoney(totalDue, currency))} due</div>
            </div>
            <button type="button" id="btn-dismiss-banner" class="icon-btn-sm" aria-label="Dismiss reminder banner">✕</button>
          </div>
          <div class="reminder-actions">
            <button type="button" id="btn-review-urgent" class="btn-reminder-primary">${hasOverdue ? "View Overdue" : "View Due Soon"}</button>
          </div>
        </section>
      `;
    }

    if (contacts.length > 0) {
      html += `
        <div class="search-box">
          <span aria-hidden="true">⌕</span>
          <input id="search-input" type="search" placeholder="Search name or phone…" value="${escapeHtml(state.search)}" aria-label="Search borrowers" />
          ${state.search ? `<button type="button" id="btn-clear-search" class="icon-btn-sm" aria-label="Clear search">✕</button>` : ""}
        </div>
        <div class="chips-row">
          ${[
            ["ALL", `All (${contacts.length})`],
            ["ACTIVE", "Active"],
            ["DUE_SOON", `Due Soon (${portfolio.dueSoonCount})`],
            ["OVERDUE", `Overdue (${portfolio.overdueCount})`],
            ["SETTLED", `Settled (${portfolio.settledCount})`],
          ]
            .map(
              ([val, label]) =>
                `<button type="button" class="chip ${state.filter === val ? "selected" : ""}" data-filter="${val}">${escapeHtml(label)}</button>`
            )
            .join("")}
        </div>
      `;
    }

    if (contacts.length === 0) {
      html += `
        <div class="empty-state">
          <img src="./icons/empty-ledger.jpg" alt="Open lending notebook" />
          <h2>${isBorrowed ? "No lenders yet" : "No borrowers yet"}</h2>
          <p>${
            isBorrowed
              ? "Add someone you borrowed money from to track the interest rate you pay, tenure, days left, and repayments."
              : "Add someone who borrowed money to track their interest rate, fixed tenure, days left, and payments."
          }</p>
          <button type="button" id="btn-empty-add" class="btn-primary" style="max-width:240px;margin:0 auto;">${isBorrowed ? "+ Add Lender" : "+ Add Borrower"}</button>
        </div>
      `;
    } else if (filtered.length === 0) {
      html += `
        <div class="empty-state">
          <h2>No matching contacts</h2>
          <p>Try a different name, phone number, or status filter.</p>
          <button type="button" id="btn-reset-filters" class="btn-outline">${isBorrowed ? "Show All Lenders" : "Show All Borrowers"}</button>
        </div>
      `;
    } else {
      for (const [letter, list] of groups.entries()) {
        html += `<div class="group-letter">${escapeHtml(letter)}</div><div class="card">`;
        for (const c of list) {
          const [bg, fg] = avatarColors(c.name);
          const initial = (c.name.trim()[0] || "?").toUpperCase();
          const statusCls =
            c.overallStatus === "OVERDUE"
              ? "overdue"
              : c.overallStatus === "DUE_SOON"
              ? "due-soon"
              : c.overallStatus === "SETTLED"
              ? "settled"
              : "";
          const subText =
            c.overallStatus === "SETTLED"
              ? "Paid in full"
              : `${formatDaysLeftShort(c.soonestDueLoan)} • ${c.activeLoanCount > 1 ? `${c.activeLoanCount} active` : formatRate(c.soonestDueLoan.annualInterestRate)}`;
          html += `
            <div class="contact-row" data-contact="${escapeHtml(c.contactKey)}">
              <div class="avatar" style="background:${bg};color:${fg}">${escapeHtml(initial)}</div>
              <div class="contact-info">
                <div class="contact-name-row">
                  <span class="contact-name">${escapeHtml(c.name)}</span>
                  ${c.loanCount > 1 ? `<span class="loan-count-badge">${c.loanCount} loans</span>` : ""}
                </div>
                <div class="contact-sub ${statusCls}">${escapeHtml(subText)}</div>
              </div>
              <div class="contact-right">
                <div class="contact-amount">${escapeHtml(formatMoney(c.totalRemaining, currency))}</div>
                <div class="contact-amount-sub">remaining</div>
              </div>
              <button type="button" class="icon-btn" data-msg="${escapeHtml(c.contactKey)}" aria-label="Message ${escapeHtml(c.name)}">💬</button>
            </div>
          `;
        }
        html += `</div>`;
      }
    }

    els.screenRoot.innerHTML = html;

    document.getElementById("btn-backup")?.addEventListener("click", () => openBackupModal());
    document.getElementById("btn-currency")?.addEventListener("click", openCurrencyModal);
    document.getElementById("btn-dismiss-banner")?.addEventListener("click", () => {
      state.bannerDismissed = true;
      render();
    });
    document.getElementById("btn-review-urgent")?.addEventListener("click", () => {
      state.filter = hasOverdue ? "OVERDUE" : "DUE_SOON";
      render();
    });
    const searchInput = document.getElementById("search-input");
    if (searchInput) {
      searchInput.addEventListener("input", (e) => {
        state.search = e.target.value;
        render();
        const next = document.getElementById("search-input");
        if (next) {
          next.focus();
          next.setSelectionRange(state.search.length, state.search.length);
        }
      });
    }
    document.getElementById("btn-clear-search")?.addEventListener("click", () => {
      state.search = "";
      render();
    });
    document.getElementById("btn-empty-add")?.addEventListener("click", () => openAddEdit(null, null, state.selectedDirection));
    document.getElementById("btn-reset-filters")?.addEventListener("click", () => {
      state.search = "";
      state.filter = "ALL";
      render();
    });
    els.screenRoot.querySelectorAll("[data-filter]").forEach((btn) =>
      btn.addEventListener("click", () => {
        state.filter = btn.dataset.filter;
        render();
      })
    );
    els.screenRoot.querySelectorAll("[data-msg]").forEach((btn) =>
      btn.addEventListener("click", (e) => {
        e.stopPropagation();
        const target = contacts.find((c) => c.contactKey === btn.dataset.msg);
        if (target) openContactMessage(target);
      })
    );
    els.screenRoot.querySelectorAll("[data-contact]").forEach((row) =>
      row.addEventListener("click", () => {
        state.selectedContactKey = row.dataset.contact;
        state.selectedContactDirection = state.selectedDirection;
        state.selectedLoanId = null;
        state.screen = "detail";
        render();
        window.scrollTo(0, 0);
      })
    );
  }

  function renderSummary() {
    const { spread } = computeData();
    const currency = getCurrency();
    const isProfit = spread.netInterestSpread >= 0;
    const netSign = isProfit ? "+" : "";
    const rateSign = spread.rateSpread >= 0 ? "+" : "";
    const profitMarginPct = spread.lentInterest > 0 ? (spread.netInterestSpread / spread.lentInterest) * 100 : 0;

    let html = `
      <header class="top-header">
        <div>
          <h1>Summary</h1>
          <div class="subtitle">Lent vs Borrowed • Profit Margin</div>
        </div>
        <div class="header-actions">
          <button type="button" id="btn-sum-backup" class="pill-btn" aria-label="Data and backup">
            Backup
          </button>
          <button type="button" id="btn-sum-currency" class="pill-btn" aria-label="Change currency">
            ${escapeHtml(currency.code)}
          </button>
        </div>
      </header>
    `;

    if (spread.hasBothSides) {
      const lentTotal = spread.lentPrincipal + spread.lentInterest;
      const borrowedTotal = spread.borrowedPrincipal + spread.borrowedInterest;
      const maxTotal = Math.max(lentTotal, borrowedTotal, 1);

      const lentPW = Math.round((spread.lentPrincipal / maxTotal) * 100);
      const lentIW = Math.round((spread.lentInterest / maxTotal) * 100);
      const borPW = Math.round((spread.borrowedPrincipal / maxTotal) * 100);
      const borIW = Math.round((spread.borrowedInterest / maxTotal) * 100);

      const maxInt = Math.max(spread.lentInterest, spread.borrowedInterest, Math.abs(spread.netInterestSpread), 1);
      const earnedH = Math.max(6, Math.round((spread.lentInterest / maxInt) * 100));
      const paidH = Math.max(6, Math.round((spread.borrowedInterest / maxInt) * 100));
      const netH = Math.max(6, Math.round((Math.abs(spread.netInterestSpread) / maxInt) * 100));
      const marginColor = isProfit ? "var(--settled-fg)" : "var(--overdue-fg)";

      html += `
        <section class="hero-card ${isProfit ? "" : "loss"}" aria-label="Net profit margin">
          <div class="hero-top">
            <div class="hero-label">${isProfit ? "Net Profit Margin" : "Net Interest Shortfall"}</div>
            <span class="spread-pill">${rateSign}${spread.rateSpread.toFixed(1)}% spread</span>
          </div>
          <div class="hero-amount">${escapeHtml(netSign + formatMoney(spread.netInterestSpread, currency))}</div>
          <div class="subtitle" style="color:rgba(255,255,255,0.85);margin-top:8px;">
            Earning ${spread.avgLentRate.toFixed(1)}% avg − Paying ${spread.avgBorrowedRate.toFixed(1)}% avg${spread.lentInterest > 0 ? ` • ${profitMarginPct.toFixed(1)}% margin on interest` : ""}
          </div>
        </section>

        <section class="card card-padded" aria-label="Lent versus borrowed chart">
          <div class="chart-header">
            <div>
              <div class="chart-title">Lent vs Borrowed Summary</div>
              <div class="chart-sub">Spread: ${spread.avgLentRate.toFixed(1)}% − ${spread.avgBorrowedRate.toFixed(1)}% (${rateSign}${spread.rateSpread.toFixed(1)}%)</div>
            </div>
            <div class="margin-badge ${isProfit ? "profit" : "loss"}">${escapeHtml(netSign + formatMoney(spread.netInterestSpread, currency))}</div>
          </div>

          <div class="stacked-row">
            <div class="stacked-head">
              <span>Lent Out</span>
              <strong>${escapeHtml(formatMoney(lentTotal, currency))}</strong>
            </div>
            <div class="stacked-track">
              <div class="stacked-seg" style="width:${lentPW}%;background:var(--emerald-primary);"></div>
              <div class="stacked-seg" style="width:${lentIW}%;background:var(--warm-gold);"></div>
            </div>
            <div class="stacked-sub">${escapeHtml(formatMoney(spread.lentPrincipal, currency))} principal + ${escapeHtml(formatMoney(spread.lentInterest, currency))} interest</div>
          </div>

          <div class="stacked-row">
            <div class="stacked-head">
              <span>Borrowed</span>
              <strong>${escapeHtml(formatMoney(borrowedTotal, currency))}</strong>
            </div>
            <div class="stacked-track">
              <div class="stacked-seg" style="width:${borPW}%;background:var(--active-fg);"></div>
              <div class="stacked-seg" style="width:${borIW}%;background:var(--due-soon-fg);"></div>
            </div>
            <div class="stacked-sub">${escapeHtml(formatMoney(spread.borrowedPrincipal, currency))} principal + ${escapeHtml(formatMoney(spread.borrowedInterest, currency))} interest</div>
          </div>

          <div class="legend-row">
            <span class="legend-item"><span class="legend-dot" style="background:var(--emerald-primary);"></span>Lent</span>
            <span class="legend-item"><span class="legend-dot" style="background:var(--warm-gold);"></span>Earned Int.</span>
            <span class="legend-item"><span class="legend-dot" style="background:var(--active-fg);"></span>Borrowed</span>
            <span class="legend-item"><span class="legend-dot" style="background:var(--due-soon-fg);"></span>Paid Int.</span>
          </div>

          <div class="chart-divider"></div>

          <div class="bar-section-head">
            <span>Interest Spread & Margin</span>
            ${spread.lentInterest > 0 ? `<span style="color:${marginColor};font-size:12px;">${profitMarginPct.toFixed(1)}% margin</span>` : ""}
          </div>
          <div class="bar-values-row">
            <div>
              <div class="bar-val" style="color:#1D8A57;">${escapeHtml(formatMoney(spread.lentInterest, currency))}</div>
              <div class="bar-rate">${spread.avgLentRate.toFixed(1)}%</div>
            </div>
            <div>
              <div class="bar-val" style="color:var(--due-soon-fg);">${escapeHtml(formatMoney(spread.borrowedInterest, currency))}</div>
              <div class="bar-rate">${spread.avgBorrowedRate.toFixed(1)}%</div>
            </div>
            <div>
              <div class="bar-val" style="color:${marginColor};">${escapeHtml(netSign + formatMoney(spread.netInterestSpread, currency))}</div>
              <div class="bar-rate">${rateSign}${spread.rateSpread.toFixed(1)}%</div>
            </div>
          </div>
          <div class="bar-canvas">
            <div class="bar-gridline" style="top:12%;"></div>
            <div class="bar-gridline" style="top:56%;"></div>
            <div class="bar-track"><div class="bar-fill" style="height:${earnedH}%;background:#1D8A57;"></div></div>
            <div class="bar-track"><div class="bar-fill" style="height:${paidH}%;background:var(--due-soon-fg);"></div></div>
            <div class="bar-track"><div class="bar-fill" style="height:${netH}%;background:${marginColor};"></div></div>
          </div>
          <div class="bar-cats-row">
            <div>Interest<br/>Earned</div>
            <div>Interest<br/>Paid</div>
            <div>${isProfit ? "Net Profit<br/>Margin" : "Net<br/>Shortfall"}</div>
          </div>
        </section>

        <div class="terms-grid">
          <div class="term-tile">
            <div class="term-label">Lent Principal</div>
            <div class="term-value">${escapeHtml(formatMoney(spread.lentPrincipal, currency))}</div>
            <div class="term-sub">${spread.lentBorrowersCount} ${spread.lentBorrowersCount === 1 ? "borrower" : "borrowers"} • ${spread.activeLentCount} active</div>
          </div>
          <div class="term-tile">
            <div class="term-label">Borrowed Principal</div>
            <div class="term-value">${escapeHtml(formatMoney(spread.borrowedPrincipal, currency))}</div>
            <div class="term-sub">${spread.borrowedLendersCount} ${spread.borrowedLendersCount === 1 ? "lender" : "lenders"} • ${spread.activeBorrowedCount} active</div>
          </div>
          <div class="term-tile">
            <div class="term-label">Interest Earned</div>
            <div class="term-value">${escapeHtml(formatMoney(spread.lentInterest, currency))}</div>
            <div class="term-sub">Avg ${spread.avgLentRate.toFixed(1)}% / yr</div>
          </div>
          <div class="term-tile">
            <div class="term-label">Interest Payable</div>
            <div class="term-value">${escapeHtml(formatMoney(spread.borrowedInterest, currency))}</div>
            <div class="term-sub">Avg ${spread.avgBorrowedRate.toFixed(1)}% / yr</div>
          </div>
        </div>
      `;
    } else {
      const hasLent = spread.lentPrincipal > 0;
      const hasBorrowed = spread.borrowedPrincipal > 0;
      html += `
        <div class="card summary-empty">
          <div class="summary-empty-icon">
            <svg viewBox="0 0 24 24" width="28" height="28" fill="currentColor" aria-hidden="true">
              <path d="M5 9.2h3V19H5zM10.6 5h2.8v14h-2.8zm5.6 8H19v6h-2.8z"/>
            </svg>
          </div>
          <h2 style="margin:0 0 6px;font-size:18px;">${
            hasLent ? "Add a Borrowed Loan to Compare" : hasBorrowed ? "Add a Lent Loan to Compare" : "No Active Loans Yet"
          }</h2>
          <p style="margin:0 0 18px;font-size:14px;color:var(--ink-muted);">${
            hasLent
              ? `You have ${formatMoney(spread.lentPrincipal, currency)} lent out. Add a loan you borrowed to see your profit margin and interest spread graph.`
              : hasBorrowed
              ? `You have ${formatMoney(spread.borrowedPrincipal, currency)} borrowed. Add a loan you lent out to see your profit margin and interest spread graph.`
              : "Add at least one loan on both the Lent and Borrowed tabs to view the visual comparison chart and net profit margin."
          }</p>
          <div style="display:flex;gap:10px;">
            ${!hasLent ? `<button type="button" id="btn-sum-add-lent" class="btn-primary">+ Add Borrower</button>` : ""}
            ${!hasBorrowed ? `<button type="button" id="btn-sum-add-bor" class="${!hasLent ? "btn-outline" : "btn-primary"}" style="flex:1;">+ Add Lender</button>` : ""}
          </div>
        </div>
      `;
    }

    els.screenRoot.innerHTML = html;
    document.getElementById("btn-sum-backup")?.addEventListener("click", () => openBackupModal());
    document.getElementById("btn-sum-currency")?.addEventListener("click", openCurrencyModal);
    document.getElementById("btn-sum-add-lent")?.addEventListener("click", () => openAddEdit(null, null, "LENT"));
    document.getElementById("btn-sum-add-bor")?.addEventListener("click", () => openAddEdit(null, null, "BORROWED"));
  }

  function renderDetail() {
    const { allContacts } = computeData();
    const contact =
      allContacts.find((c) => c.contactKey === state.selectedContactKey && c.direction === state.selectedContactDirection) ||
      allContacts.find((c) => c.contactKey === state.selectedContactKey);
    if (!contact) {
      state.screen = "home";
      render();
      return;
    }
    const isBorrowed = contact.direction === "BORROWED";
    const loan = contact.loans.find((l) => l.id === state.selectedLoanId) || contact.soonestDueLoan;
    const currency = getCurrency();
    const [bg, fg] = avatarColors(contact.name);
    const initial = (contact.name.trim()[0] || "?").toUpperCase();
    const statusLabel = { ACTIVE: "Active", DUE_SOON: "Due Soon", OVERDUE: "Overdue", SETTLED: "Settled" }[
      contact.overallStatus
    ];

    let html = `
      <div class="subpage-bar">
        <div class="subpage-left">
          <button type="button" id="btn-back" class="icon-btn" aria-label="Back">←</button>
          <h2 class="subpage-title">${
            contact.loanCount > 1 && isBorrowed
              ? "Lender Loans"
              : contact.loanCount > 1
              ? "Contact Loans"
              : isBorrowed
              ? "Lender Details"
              : "Borrower Details"
          }</h2>
        </div>
        <div>
          <button type="button" id="btn-edit-loan" class="icon-btn" aria-label="Edit loan">✎</button>
          <button type="button" id="btn-delete-loan" class="icon-btn danger" aria-label="Delete loan">🗑</button>
        </div>
      </div>

      <div class="card detail-hero">
        <div class="avatar lg" style="background:${bg};color:${fg}">${escapeHtml(initial)}</div>
        <div class="detail-name">${escapeHtml(contact.name)}</div>
        ${contact.phone ? `<div class="detail-phone">${escapeHtml(contact.phone)}</div>` : ""}
        <span class="status-badge ${contact.overallStatus}">${statusLabel}</span>
        <div class="detail-actions">
          ${contact.phone ? `<a class="btn-outline" href="tel:${encodeURIComponent(contact.phone)}" style="text-decoration:none;">📞 Call</a>` : ""}
          <button type="button" id="btn-detail-msg" class="btn-outline">💬 Send Update</button>
          <button type="button" id="btn-add-another" class="btn-outline">+ Add Loan</button>
        </div>
      </div>
    `;

    if (contact.loanCount > 1) {
      html += `
        <div class="combined-strip">
          <div>
            <div class="term-label">Total Remaining</div>
            <div class="combined-val">${escapeHtml(formatMoney(contact.totalRemaining, currency))}</div>
          </div>
          <div style="text-align:center;">
            <div class="term-label">${isBorrowed ? "Total Repaid" : "Total Paid"}</div>
            <div class="combined-val" style="color:var(--settled-fg);">${escapeHtml(formatMoney(contact.totalPaid, currency))}</div>
          </div>
          <div style="text-align:right;">
            <div class="combined-val" style="color:var(--emerald-primary);">${contact.loanCount} Loans</div>
            <div class="term-label">${contact.activeLoanCount} active</div>
          </div>
        </div>
        <div class="chips-row">
          ${contact.loans
            .map(
              (l, idx) =>
                `<button type="button" class="chip ${l.id === loan.id ? "selected" : ""}" data-select-loan="${l.id}">Loan #${idx + 1} • ${escapeHtml(formatMoney(l.principalAmount, currency))}</button>`
            )
            .join("")}
        </div>
      `;
    }

    html += `
      <div class="card card-padded">
        <div style="display:flex;justify-content:space-between;align-items:flex-start;gap:12px;">
          <div>
            <div class="term-label">${loan.status === "SETTLED" ? "Loan Settled" : "Remaining Balance"}</div>
            <div style="font-size:32px;font-weight:800;line-height:1.15;color:${loan.status === "SETTLED" ? "var(--settled-fg)" : "var(--ink)"};">${escapeHtml(formatMoney(loan.remainingBalance, currency))}</div>
          </div>
          <div style="text-align:right;">
            <div class="term-label">${isBorrowed ? "Repaid so far" : "Paid so far"}</div>
            <div style="font-size:16px;font-weight:800;color:var(--settled-fg);">${escapeHtml(formatMoney(loan.totalPaid, currency))}</div>
          </div>
        </div>
        <div class="progress-track"><div class="progress-fill" style="width:${Math.round(loan.repaymentProgress * 100)}%"></div></div>
        <div class="progress-meta">
          <span>${Math.round(loan.repaymentProgress * 100)}% repaid</span>
          <span>of ${escapeHtml(formatMoney(loan.totalPayable, currency))}</span>
        </div>
        ${
          loan.interestMode === "REDUCING" && loan.interestSaved >= 1
            ? `<div class="savings-pill">Early payments saved ${escapeHtml(formatMoney(loan.interestSaved, currency))} in interest</div>`
            : ""
        }
        <div style="margin-top:16px;">
          <button type="button" id="btn-record-payment" class="btn-primary" ${!state.online ? "disabled" : ""}>${isBorrowed ? "+ Record Repayment" : "+ Record Payment"}</button>
        </div>
      </div>

      <div class="countdown-card ${loan.status}">
        <div class="countdown-big">${loan.status === "SETTLED" ? "Completed" : escapeHtml(formatDaysLeftShort(loan))}</div>
        <div class="countdown-sub">Flexible payments anytime within fixed ${escapeHtml(formatTenure(loan.tenureMonths).toLowerCase())} tenure</div>
        <div class="progress-track" style="background:rgba(255,255,255,0.5);"><div class="progress-fill" style="background:currentColor;width:${Math.round(loan.tenureProgress * 100)}%"></div></div>
        <div class="progress-meta" style="color:inherit;opacity:0.9;">
          <span>${isBorrowed ? "Borrowed" : "Lent"} ${escapeHtml(formatDate(loan.startDay))}</span>
          <strong>Due ${escapeHtml(formatDate(loan.dueDay))}</strong>
        </div>
      </div>

      <div class="terms-grid">
        <div class="term-tile">
          <div class="term-label">${isBorrowed ? "Principal Borrowed" : "Principal Lent"}</div>
          <div class="term-value">${escapeHtml(formatMoney(loan.principalAmount, currency))}</div>
          <div class="term-sub">Original amount</div>
        </div>
        <div class="term-tile">
          <div class="term-label">Interest Rate</div>
          <div class="term-value">${escapeHtml(formatRate(loan.annualInterestRate))}</div>
          <div class="term-sub">+${escapeHtml(formatMoney(loan.totalInterest, currency))} ${loan.interestType === "COMPOUND" ? "compound" : "simple"} • ${loan.interestMode === "REDUCING" ? "reducing" : "fixed"}</div>
        </div>
        <div class="term-tile">
          <div class="term-label">Fixed Tenure</div>
          <div class="term-value">${escapeHtml(formatTenure(loan.tenureMonths))}</div>
          <div class="term-sub">${loan.totalDays} total days</div>
        </div>
        <div class="term-tile">
          <div class="term-label">Total Payable</div>
          <div class="term-value">${escapeHtml(formatMoney(loan.totalPayable, currency))}</div>
          <div class="term-sub">Principal + interest</div>
        </div>
      </div>
    `;

    if (loan.notes) {
      html += `<div class="card card-padded"><div class="term-label">Loan Notes</div><div style="margin-top:4px;font-size:15px;">${escapeHtml(loan.notes)}</div></div>`;
    }

    html += `<div style="display:flex;justify-content:space-between;align-items:center;margin:14px 4px 8px;"><strong>Payment Noter & History</strong><span class="term-label">${loan.paymentsDesc.length} ${loan.paymentsDesc.length === 1 ? "entry" : "entries"}</span></div>`;

    if (loan.paymentsDesc.length === 0) {
      html += `<div class="card card-padded" style="text-align:center;color:var(--ink-muted);font-size:14px;">No payments recorded yet. Tap Record Payment whenever they pay.</div>`;
    } else {
      for (const p of loan.paymentsDesc) {
        html += `
          <div class="payment-row">
            <div>
              <div class="payment-amount">+ ${escapeHtml(formatMoney(p.amount, currency))}</div>
              <div class="payment-meta">${escapeHtml(formatDate(p.dateMillis))}${p.note ? ` • ${escapeHtml(p.note)}` : ""}</div>
            </div>
            <button type="button" class="icon-btn" data-del-pay="${p.id}" aria-label="Delete payment">🗑</button>
          </div>
        `;
      }
    }

    els.screenRoot.innerHTML = html;

    document.getElementById("btn-back").addEventListener("click", () => {
      state.screen = "home";
      render();
    });
    document.getElementById("btn-detail-msg").addEventListener("click", () => openContactMessage(contact));
    document.getElementById("btn-add-another").addEventListener("click", () => {
      if (!requireOnlineForWrite()) return;
      openAddEdit(null, { contactKey: contact.contactKey, name: contact.name, phone: contact.phone, direction: contact.direction }, contact.direction);
    });
    document.getElementById("btn-edit-loan").addEventListener("click", () => {
      if (!requireOnlineForWrite()) return;
      openAddEdit(loan.id, null, loan.direction);
    });
    document.getElementById("btn-delete-loan").addEventListener("click", () => {
      if (!requireOnlineForWrite()) return;
      openConfirmModal(
        contact.loanCount > 1 ? "Delete This Loan?" : isBorrowed ? "Delete lender?" : "Delete borrower?",
        contact.loanCount > 1
          ? `Delete this ${formatMoney(loan.principalAmount, currency)} loan for ${contact.name}? Their other loans will be kept.`
          : `This will remove ${contact.name} and all recorded ${isBorrowed ? "repayment" : "payment"} notes from this browser.`,
        () => {
          state.loans = state.loans.filter((l) => l.id !== loan.id);
          saveLoans();
          const remaining = state.loans.find((l) => l.contactKey === contact.contactKey && (l.direction || "LENT") === contact.direction);
          if (remaining) {
            state.selectedLoanId = remaining.id;
          } else {
            state.screen = "home";
          }
          showToast("Loan deleted");
          render();
        }
      );
    });
    document.getElementById("btn-record-payment").addEventListener("click", () => {
      if (!requireOnlineForWrite()) return;
      openPaymentModal(loan);
    });
    els.screenRoot.querySelectorAll("[data-select-loan]").forEach((btn) =>
      btn.addEventListener("click", () => {
        state.selectedLoanId = Number(btn.dataset.selectLoan);
        render();
      })
    );
    els.screenRoot.querySelectorAll("[data-del-pay]").forEach((btn) =>
      btn.addEventListener("click", () => {
        if (!requireOnlineForWrite()) return;
        const pid = Number(btn.dataset.delPay);
        const target = loan.paymentsDesc.find((p) => p.id === pid);
        if (!target) return;
        openConfirmModal(
          "Remove payment note?",
          `Remove the ${formatMoney(target.amount, currency)} entry and recalculate the balance?`,
          () => {
            const rawLoan = state.loans.find((l) => l.id === loan.id);
            if (rawLoan) {
              rawLoan.payments = (rawLoan.payments || []).filter((p) => p.id !== pid);
              saveLoans();
              showToast("Payment removed");
              render();
            }
          }
        );
      })
    );
  }

  function openAddEdit(editingId, prefillContact, direction = state.selectedDirection) {
    state.editingLoanId = editingId;
    state.prefillContact = prefillContact;
    state.addEditDirection = direction === "BORROWED" ? "BORROWED" : "LENT";
    state.screen = "addEdit";
    render();
    window.scrollTo(0, 0);
  }

  function renderAddEdit() {
    const existing = state.editingLoanId ? state.loans.find((l) => l.id === state.editingLoanId) : null;
    const prefill = state.prefillContact;
    const lockContact = Boolean(prefill);
    const currency = getCurrency();

    let direction = existing ? (existing.direction === "BORROWED" ? "BORROWED" : "LENT") : prefill?.direction || state.addEditDirection;
    const defaultName = existing?.name ?? prefill?.name ?? "";
    const defaultPhone = existing?.phone ?? prefill?.phone ?? "";
    const defaultPrincipal = existing ? String(existing.principalAmount) : "";
    const defaultRate = existing ? String(existing.annualInterestRate) : "12";
    const defaultType = existing?.interestType || "SIMPLE";
    const defaultMode = existing?.interestMode || "FIXED";
    const defaultTenure = existing ? String(existing.tenureMonths) : "12";
    const defaultDate = existing ? msToIso(existing.startDateMillis) : todayIso();
    const defaultNotes = existing?.notes || "";
    const isBorrowedInit = direction === "BORROWED";

    els.screenRoot.innerHTML = `
      <div class="subpage-bar">
        <div class="subpage-left">
          <button type="button" id="btn-form-back" class="icon-btn" aria-label="Back">←</button>
          <h2 id="form-title" class="subpage-title">${existing ? "Edit Loan" : prefill ? "Add Another Loan" : isBorrowedInit ? "Add Lender" : "Add Borrower"}</h2>
        </div>
      </div>

      <form id="loan-form" class="card card-padded">
        ${
          !prefill
            ? `<div class="field">
                <label>Record Type</label>
                <div class="segmented">
                  <button type="button" class="seg-btn ${direction === "LENT" ? "selected" : ""}" data-dir="LENT">Lent Out</button>
                  <button type="button" class="seg-btn ${direction === "BORROWED" ? "selected" : ""}" data-dir="BORROWED">Borrowed</button>
                </div>
              </div>`
            : ""
        }
        <div class="field">
          <label id="lbl-name" for="f-name">${isBorrowedInit ? "Lender Name" : "Borrower Name"}</label>
          <input id="f-name" type="text" required value="${escapeHtml(defaultName)}" ${lockContact ? "disabled" : ""} placeholder="${isBorrowedInit ? "e.g. Suresh Rao" : "e.g. Ramesh Kumar"}" />
        </div>
        <div class="field">
          <label for="f-phone">Phone Number (optional)</label>
          <input id="f-phone" type="tel" value="${escapeHtml(defaultPhone)}" ${lockContact ? "disabled" : ""} placeholder="For quick Call & SMS updates" />
        </div>
        <div id="match-banner" class="link-banner hidden"></div>
        <div class="field-row">
          <div class="field">
            <label id="lbl-principal" for="f-principal">${isBorrowedInit ? "Amount Borrowed" : "Amount Lent"} (${escapeHtml(currency.symbol.trim())})</label>
            <input id="f-principal" type="number" step="0.01" min="1" required value="${escapeHtml(defaultPrincipal)}" placeholder="50000" />
          </div>
          <div class="field">
            <label for="f-rate">Interest (% / yr)</label>
            <input id="f-rate" type="number" step="0.1" min="0" required value="${escapeHtml(defaultRate)}" placeholder="12" />
          </div>
        </div>
        <div class="field">
          <label>Interest Type</label>
          <div class="segmented">
            <button type="button" class="seg-btn ${defaultType === "SIMPLE" ? "selected" : ""}" data-itype="SIMPLE">Simple Flat</button>
            <button type="button" class="seg-btn ${defaultType === "COMPOUND" ? "selected" : ""}" data-itype="COMPOUND">Compound</button>
          </div>
        </div>
        <div class="field">
          <label>Calculation Mode</label>
          <div class="segmented">
            <button type="button" class="seg-btn ${defaultMode === "FIXED" ? "selected" : ""}" data-imode="FIXED">Fixed Tenure</button>
            <button type="button" class="seg-btn ${defaultMode === "REDUCING" ? "selected" : ""}" data-imode="REDUCING">Reducing Balance</button>
          </div>
          <div id="mode-helper" class="helper-text"></div>
        </div>
        <div class="field-row">
          <div class="field">
            <label for="f-tenure">Tenure (Months)</label>
            <input id="f-tenure" type="number" min="1" required value="${escapeHtml(defaultTenure)}" />
          </div>
          <div class="field">
            <label for="f-start">Start Date</label>
            <input id="f-start" type="date" required value="${escapeHtml(defaultDate)}" />
          </div>
        </div>
        <div class="chips-row">
          ${[3, 6, 12, 24, 36]
            .map((m) => `<button type="button" class="chip" data-tenure="${m}">${formatTenure(m)}</button>`)
            .join("")}
        </div>
        <div class="field" style="margin-top:8px;">
          <label for="f-notes">Notes (optional)</label>
          <input id="f-notes" type="text" value="${escapeHtml(defaultNotes)}" placeholder="Purpose or agreement note" />
        </div>

        <div id="live-preview" class="summary-box" style="background:var(--surface-container);box-shadow:none;"></div>

        <button type="submit" class="btn-primary" ${!state.online ? "disabled" : ""}>${existing ? "Save Changes" : "Save Loan"}</button>
      </form>
    `;

    let interestType = defaultType;
    let interestMode = defaultMode;
    let linkedKey = existing?.contactKey || prefill?.contactKey || null;

    function updatePreview() {
      const p = parseFloat(document.getElementById("f-principal").value) || 0;
      const r = parseFloat(document.getElementById("f-rate").value) || 0;
      const m = parseInt(document.getElementById("f-tenure").value, 10) || 12;
      const interest = computeInterest(p, r, m, interestType);
      document.getElementById("mode-helper").textContent =
        interestMode === "REDUCING"
          ? "Early payments lower the remaining unpaid interest."
          : "Interest stays fixed across the full agreed tenure.";
      document.getElementById("live-preview").innerHTML = `
        <div class="summary-row"><span>Principal</span><strong>${escapeHtml(formatMoney(p, currency))}</strong></div>
        <div class="summary-row"><span>Est. ${interestType === "COMPOUND" ? "Compound" : "Simple"} (${interestMode === "REDUCING" ? "Reducing" : "Fixed"})</span><strong>${escapeHtml(formatMoney(interest, currency))}</strong></div>
        <div class="summary-row total"><span>Total Payable</span><span>${escapeHtml(formatMoney(p + interest, currency))}</span></div>
      `;
    }

    updatePreview();

    document.getElementById("btn-form-back").addEventListener("click", () => {
      state.screen = prefill || existing ? "detail" : "home";
      render();
    });
    els.screenRoot.querySelectorAll("[data-dir]").forEach((btn) =>
      btn.addEventListener("click", () => {
        direction = btn.dataset.dir;
        els.screenRoot.querySelectorAll("[data-dir]").forEach((b) => b.classList.toggle("selected", b === btn));
        const isB = direction === "BORROWED";
        document.getElementById("form-title").textContent = existing ? "Edit Loan" : isB ? "Add Lender" : "Add Borrower";
        document.getElementById("lbl-name").textContent = isB ? "Lender Name" : "Borrower Name";
        document.getElementById("f-name").placeholder = isB ? "e.g. Suresh Rao" : "e.g. Ramesh Kumar";
        document.getElementById("lbl-principal").textContent = `${isB ? "Amount Borrowed" : "Amount Lent"} (${currency.symbol.trim()})`;
        if (!existing) linkedKey = null;
      })
    );
    ["f-principal", "f-rate", "f-tenure"].forEach((id) =>
      document.getElementById(id).addEventListener("input", updatePreview)
    );
    els.screenRoot.querySelectorAll("[data-itype]").forEach((btn) =>
      btn.addEventListener("click", () => {
        interestType = btn.dataset.itype;
        els.screenRoot.querySelectorAll("[data-itype]").forEach((b) => b.classList.toggle("selected", b === btn));
        updatePreview();
      })
    );
    els.screenRoot.querySelectorAll("[data-imode]").forEach((btn) =>
      btn.addEventListener("click", () => {
        interestMode = btn.dataset.imode;
        els.screenRoot.querySelectorAll("[data-imode]").forEach((b) => b.classList.toggle("selected", b === btn));
        updatePreview();
      })
    );
    els.screenRoot.querySelectorAll("[data-tenure]").forEach((btn) =>
      btn.addEventListener("click", () => {
        document.getElementById("f-tenure").value = btn.dataset.tenure;
        updatePreview();
      })
    );

    document.getElementById("loan-form").addEventListener("submit", (e) => {
      e.preventDefault();
      if (!requireOnlineForWrite()) return;
      const name = (document.getElementById("f-name").value || "").trim();
      const phone = (document.getElementById("f-phone").value || "").trim();
      const principal = parseFloat(document.getElementById("f-principal").value);
      const rate = Math.max(0, parseFloat(document.getElementById("f-rate").value) || 0);
      const tenure = Math.max(1, parseInt(document.getElementById("f-tenure").value, 10) || 12);
      const startMs = isoToMs(document.getElementById("f-start").value);
      const notes = (document.getElementById("f-notes").value || "").trim();

      if (!name || !principal || principal <= 0) {
        showToast("Please enter a name and valid amount.");
        return;
      }

      const key = linkedKey || contactKeyOf(name, phone);
      if (existing) {
        Object.assign(existing, {
          name,
          phone,
          contactKey: key,
          direction,
          principalAmount: principal,
          annualInterestRate: rate,
          interestType,
          interestMode,
          tenureMonths: tenure,
          startDateMillis: startMs,
          notes,
        });
        state.selectedLoanId = existing.id;
      } else {
        const newLoan = {
          id: Date.now(),
          contactKey: key,
          direction,
          name,
          phone,
          principalAmount: principal,
          annualInterestRate: rate,
          interestType,
          interestMode,
          tenureMonths: tenure,
          startDateMillis: startMs,
          notes,
          payments: [],
        };
        state.loans.push(newLoan);
        state.selectedLoanId = newLoan.id;
      }
      state.selectedDirection = direction;
      state.selectedContactDirection = direction;
      state.selectedContactKey = key;
      saveLoans();
      state.screen = "detail";
      showToast(existing ? "Loan updated" : "Loan saved");
      render();
    });
  }

  function renderCalculator() {
    const currency = getCurrency();
    const c = state.calc;

    els.screenRoot.innerHTML = `
      <header class="top-header">
        <div>
          <h1>Calculator</h1>
          <div class="subtitle">Simple & Compound Interest</div>
        </div>
        <button type="button" id="btn-calc-currency" class="pill-btn">${escapeHtml(currency.code)}</button>
      </header>

      <div class="card card-padded">
        <div class="field">
          <label>Interest Type</label>
          <div class="segmented">
            <button type="button" class="seg-btn ${c.interestType === "SIMPLE" ? "selected" : ""}" data-ctype="SIMPLE">Simple Flat</button>
            <button type="button" class="seg-btn ${c.interestType === "COMPOUND" ? "selected" : ""}" data-ctype="COMPOUND">Compound</button>
          </div>
        </div>
        <div class="field-row">
          <div class="field">
            <label for="c-principal">Amount Lent (${escapeHtml(currency.symbol.trim())})</label>
            <input id="c-principal" type="number" step="0.01" min="0" value="${escapeHtml(c.principal)}" />
          </div>
          <div class="field">
            <label for="c-rate">Interest (% / yr)</label>
            <input id="c-rate" type="number" step="0.1" min="0" value="${escapeHtml(c.rate)}" />
          </div>
        </div>
        <div class="field">
          <label for="c-tenure">Tenure (Months)</label>
          <input id="c-tenure" type="number" min="1" value="${escapeHtml(c.tenureMonths)}" />
        </div>
        <div class="chips-row">
          ${[3, 6, 12, 24, 36]
            .map((m) => `<button type="button" class="chip" data-ctenure="${m}">${formatTenure(m)}</button>`)
            .join("")}
        </div>
      </div>

      <div class="card card-padded">
        <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;">
          <strong>Custom Payments Made</strong>
          <div style="display:flex;gap:6px;">
            <button type="button" id="btn-calc-clear" class="chip">Clear</button>
            <button type="button" id="btn-calc-add" class="chip selected">+ Add Payment</button>
          </div>
        </div>
        <div id="calc-payments-list"></div>
      </div>

      <div id="calc-summary" class="summary-box"></div>
    `;

    function updateCalcSummary() {
      const p = parseFloat(c.principal) || 0;
      const r = parseFloat(c.rate) || 0;
      const m = Math.max(1, parseInt(c.tenureMonths, 10) || 1);
      const interest = computeInterest(p, r, m, c.interestType);
      const total = p + interest;
      const paid = c.payments.reduce((s, item) => s + (parseFloat(item.amount) || 0), 0);
      const remaining = Math.max(0, total - paid);

      document.getElementById("calc-summary").innerHTML = `
        <div style="font-weight:800;margin-bottom:8px;">Simple Summary</div>
        <div class="summary-row"><span>Amount Lent</span><strong>${escapeHtml(formatMoney(p, currency))}</strong></div>
        <div class="summary-row"><span>Interest (${c.interestType === "COMPOUND" ? "Compound" : "Simple Flat"})</span><strong style="color:var(--due-soon-fg);">${escapeHtml(formatMoney(interest, currency))}</strong></div>
        <div class="summary-row"><span>Total (Lent + Interest)</span><strong>${escapeHtml(formatMoney(total, currency))}</strong></div>
        <div class="summary-row"><span>Paid Amounts (${c.payments.length})</span><strong style="color:var(--settled-fg);">- ${escapeHtml(formatMoney(paid, currency))}</strong></div>
        <div class="summary-row total"><span>Total Amount to be Paid</span><span style="color:var(--emerald-primary);">${escapeHtml(formatMoney(remaining, currency))}</span></div>
      `;
    }

    function renderPaymentInputs() {
      const list = document.getElementById("calc-payments-list");
      if (c.payments.length === 0) {
        list.innerHTML = `<div class="helper-text">No custom payments added.</div>`;
        return;
      }
      list.innerHTML = c.payments
        .map(
          (item) => `
          <div class="custom-payment-row">
            <input type="text" data-cp-label="${item.id}" value="${escapeHtml(item.label)}" placeholder="Label" />
            <input type="number" step="0.01" min="0" data-cp-amt="${item.id}" value="${escapeHtml(item.amount)}" placeholder="Amount" />
            <button type="button" class="icon-btn danger" data-cp-del="${item.id}" aria-label="Remove payment">✕</button>
          </div>`
        )
        .join("");

      list.querySelectorAll("[data-cp-label]").forEach((inp) =>
        inp.addEventListener("input", () => {
          const item = c.payments.find((x) => x.id === Number(inp.dataset.cpLabel));
          if (item) item.label = inp.value;
        })
      );
      list.querySelectorAll("[data-cp-amt]").forEach((inp) =>
        inp.addEventListener("input", () => {
          const item = c.payments.find((x) => x.id === Number(inp.dataset.cpAmt));
          if (item) {
            item.amount = inp.value;
            updateCalcSummary();
          }
        })
      );
      list.querySelectorAll("[data-cp-del]").forEach((btn) =>
        btn.addEventListener("click", () => {
          c.payments = c.payments.filter((x) => x.id !== Number(btn.dataset.cpDel));
          renderPaymentInputs();
          updateCalcSummary();
        })
      );
    }

    renderPaymentInputs();
    updateCalcSummary();

    document.getElementById("btn-calc-currency").addEventListener("click", openCurrencyModal);
    document.getElementById("c-principal").addEventListener("input", (e) => {
      c.principal = e.target.value;
      updateCalcSummary();
    });
    document.getElementById("c-rate").addEventListener("input", (e) => {
      c.rate = e.target.value;
      updateCalcSummary();
    });
    document.getElementById("c-tenure").addEventListener("input", (e) => {
      c.tenureMonths = e.target.value;
      updateCalcSummary();
    });
    els.screenRoot.querySelectorAll("[data-ctype]").forEach((btn) =>
      btn.addEventListener("click", () => {
        c.interestType = btn.dataset.ctype;
        els.screenRoot.querySelectorAll("[data-ctype]").forEach((b) => b.classList.toggle("selected", b === btn));
        updateCalcSummary();
      })
    );
    els.screenRoot.querySelectorAll("[data-ctenure]").forEach((btn) =>
      btn.addEventListener("click", () => {
        c.tenureMonths = btn.dataset.ctenure;
        document.getElementById("c-tenure").value = c.tenureMonths;
        updateCalcSummary();
      })
    );
    document.getElementById("btn-calc-add").addEventListener("click", () => {
      const nextId = Date.now();
      c.payments.push({ id: nextId, amount: "", label: `Payment ${c.payments.length + 1}` });
      renderPaymentInputs();
      updateCalcSummary();
    });
    document.getElementById("btn-calc-clear").addEventListener("click", () => {
      c.payments = [];
      renderPaymentInputs();
      updateCalcSummary();
    });
  }

  // --- Modals ---
  function closeModal() {
    els.modalRoot.classList.add("hidden");
    els.modalRoot.innerHTML = "";
  }

  function openPaymentModal(loan) {
    const currency = getCurrency();
    const isBorrowed = loan.direction === "BORROWED";
    const half = Math.round(loan.remainingBalance / 2);
    els.modalRoot.classList.remove("hidden");
    els.modalRoot.innerHTML = `
      <div class="modal-sheet">
        <h3 class="modal-title">${isBorrowed ? "Record Repayment" : "Record Payment"}</h3>
        <p class="modal-desc">${isBorrowed ? "To" : "From"} ${escapeHtml(loan.name)} • Remaining ${escapeHtml(formatMoney(loan.remainingBalance, currency))}</p>
        <div class="field">
          <label for="p-amt">${isBorrowed ? "Amount Repaid" : "Amount Received"} (${escapeHtml(currency.symbol.trim())})</label>
          <input id="p-amt" type="number" step="0.01" min="0.01" placeholder="Enter amount" />
        </div>
        <div class="chips-row">
          ${loan.remainingBalance > 0.01 ? `<button type="button" class="chip" data-q="${loan.remainingBalance.toFixed(2)}">Full Balance</button>` : ""}
          ${loan.remainingBalance >= 200 ? `<button type="button" class="chip" data-q="${half}">Half (${escapeHtml(formatMoney(half, currency))})</button>` : ""}
          <button type="button" class="chip" data-q="1000">${escapeHtml(formatMoney(1000, currency))}</button>
          <button type="button" class="chip" data-q="5000">${escapeHtml(formatMoney(5000, currency))}</button>
        </div>
        <div class="field">
          <label for="p-date">Payment Date</label>
          <input id="p-date" type="date" value="${todayIso()}" />
        </div>
        <div class="field">
          <label for="p-note">Payment Note (optional)</label>
          <input id="p-note" type="text" placeholder="e.g., Cash, UPI transfer" />
        </div>
        <div style="display:flex;gap:10px;">
          <button type="button" id="p-cancel" class="btn-outline" style="flex:1;">Cancel</button>
          <button type="button" id="p-save" class="btn-primary" style="flex:2;">${isBorrowed ? "Save Repayment" : "Save Payment"}</button>
        </div>
      </div>
    `;

    els.modalRoot.querySelectorAll("[data-q]").forEach((btn) =>
      btn.addEventListener("click", () => {
        document.getElementById("p-amt").value = btn.dataset.q;
      })
    );
    document.getElementById("p-cancel").addEventListener("click", closeModal);
    document.getElementById("p-save").addEventListener("click", () => {
      if (!requireOnlineForWrite()) return;
      const amt = parseFloat(document.getElementById("p-amt").value);
      if (!amt || amt <= 0) {
        showToast("Enter an amount greater than 0");
        return;
      }
      const rawLoan = state.loans.find((l) => l.id === loan.id);
      if (rawLoan) {
        rawLoan.payments = rawLoan.payments || [];
        rawLoan.payments.push({
          id: Date.now(),
          amount: amt,
          dateMillis: isoToMs(document.getElementById("p-date").value),
          note: (document.getElementById("p-note").value || "").trim(),
        });
        saveLoans();
        closeModal();
        showToast("Payment recorded");
        render();
      }
    });
  }

  function openCurrencyModal() {
    els.modalRoot.classList.remove("hidden");
    els.modalRoot.innerHTML = `
      <div class="modal-sheet">
        <h3 class="modal-title">Select Currency</h3>
        <p class="modal-desc">Choose the currency symbol displayed across LendBook.</p>
        ${CURRENCIES.map(
          (cur) => `
          <button type="button" class="currency-option ${cur.code === state.prefs.currency ? "selected" : ""}" data-cur="${cur.code}">
            <span>${escapeHtml(cur.name)}</span>
            <strong>${escapeHtml(cur.symbol.trim())} (${cur.code})</strong>
          </button>`
        ).join("")}
        <button type="button" id="cur-close" class="btn-outline" style="width:100%;margin-top:8px;">Close</button>
      </div>
    `;
    els.modalRoot.querySelectorAll("[data-cur]").forEach((btn) =>
      btn.addEventListener("click", () => {
        state.prefs.currency = btn.dataset.cur;
        savePrefs();
        closeModal();
        render();
      })
    );
    document.getElementById("cur-close").addEventListener("click", closeModal);
  }

  function openConfirmModal(title, desc, onConfirm) {
    els.modalRoot.classList.remove("hidden");
    els.modalRoot.innerHTML = `
      <div class="modal-sheet">
        <h3 class="modal-title">${escapeHtml(title)}</h3>
        <p class="modal-desc">${escapeHtml(desc)}</p>
        <div style="display:flex;gap:10px;">
          <button type="button" id="cm-cancel" class="btn-outline" style="flex:1;">Cancel</button>
          <button type="button" id="cm-ok" class="btn-primary" style="flex:1;background:var(--danger);">Delete</button>
        </div>
      </div>
    `;
    document.getElementById("cm-cancel").addEventListener("click", closeModal);
    document.getElementById("cm-ok").addEventListener("click", () => {
      closeModal();
      onConfirm();
    });
  }

  // --- Data Backup & Restore (Local JSON; never uses localStorage.clear()) ---
  function clonePaymentPreservingFields(p) {
    return {
      ...p,
      id: Number(p.id),
      amount: Number(p.amount),
      dateMillis: Number(p.dateMillis),
      note: typeof p.note === "string" ? p.note : String(p.note ?? ""),
    };
  }

  function cloneLoanPreservingFields(loan) {
    const nameStr = String(loan.name ?? "").trim();
    const phoneStr = typeof loan.phone === "string" ? loan.phone : String(loan.phone ?? "");
    return {
      ...loan,
      id: Number(loan.id),
      contactKey:
        typeof loan.contactKey === "string" && loan.contactKey.trim()
          ? loan.contactKey
          : contactKeyOf(nameStr, phoneStr),
      direction: loan.direction === "BORROWED" ? "BORROWED" : "LENT",
      name: nameStr,
      phone: phoneStr,
      principalAmount: Number(loan.principalAmount),
      annualInterestRate: Number(loan.annualInterestRate),
      interestType: loan.interestType === "COMPOUND" ? "COMPOUND" : "SIMPLE",
      interestMode: loan.interestMode === "REDUCING" ? "REDUCING" : "FIXED",
      tenureMonths: Number(loan.tenureMonths),
      startDateMillis: Number(loan.startDateMillis),
      notes: typeof loan.notes === "string" ? loan.notes : String(loan.notes ?? ""),
      payments: Array.isArray(loan.payments) ? loan.payments.map(clonePaymentPreservingFields) : [],
    };
  }

  function readRawStorageLoansOrState() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY_LOANS);
      if (raw !== null) {
        const parsed = JSON.parse(raw);
        if (Array.isArray(parsed)) {
          return parsed.map(cloneLoanPreservingFields);
        }
      }
    } catch {
      // Fallback to in-memory state if raw localStorage JSON was unreadable
    }
    return (state.loans || []).map(cloneLoanPreservingFields);
  }

  function readRawStoragePrefsOrState() {
    let rawPrefs = {};
    try {
      const raw = localStorage.getItem(STORAGE_KEY_PREFS);
      const parsed = raw ? JSON.parse(raw) : {};
      if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) {
        rawPrefs = parsed;
      }
    } catch {
      rawPrefs = {};
    }
    return {
      ...rawPrefs,
      currency: state.prefs.currency || rawPrefs.currency || "INR",
      daysBeforeDue: Number.isFinite(state.prefs.daysBeforeDue) ? state.prefs.daysBeforeDue : 30,
    };
  }

  function loadLastBackupMeta() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY_LAST_BACKUP);
      if (!raw) return null;
      const parsed = JSON.parse(raw);
      if (parsed && typeof parsed.exportedAt === "string") {
        return {
          exportedAt: parsed.exportedAt,
          loanCount: Number(parsed.loanCount || 0),
          paymentCount: Number(parsed.paymentCount || 0),
        };
      }
    } catch {
      // Ignore corrupt metadata
    }
    return null;
  }

  function saveLastBackupMeta(meta) {
    try {
      localStorage.setItem(STORAGE_KEY_LAST_BACKUP, JSON.stringify(meta));
    } catch {
      // Non-fatal if metadata storage is full
    }
  }

  function buildPwaBackupPayload() {
    const loansSnapshot = readRawStorageLoansOrState();
    const prefsSnapshot = readRawStoragePrefsOrState();
    const demoSeeded = localStorage.getItem(STORAGE_KEY_DEMO_SEEDED) === "true";
    const exportedAt = new Date().toISOString();
    const paymentCount = loansSnapshot.reduce(
      (sum, l) => sum + (Array.isArray(l.payments) ? l.payments.length : 0),
      0
    );

    const payload = {
      format: BACKUP_FORMAT,
      schemaVersion: BACKUP_SCHEMA_VERSION,
      platform: BACKUP_PLATFORM,
      exportedAt,
      appVersion: APP_VERSION,
      data: {
        loans: loansSnapshot,
        preferences: prefsSnapshot,
        demoSeeded,
      },
    };

    return {
      json: JSON.stringify(payload, null, 2),
      meta: {
        exportedAt,
        loanCount: loansSnapshot.length,
        paymentCount,
      },
    };
  }

  function exportPwaBackupFile(prefix = "LendBook-Backup") {
    try {
      const { json, meta } = buildPwaBackupPayload();
      const fileName = `${prefix}-${todayIso()}.json`;
      const blob = new Blob([json], { type: "application/json;charset=utf-8" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = fileName;
      a.style.display = "none";
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      setTimeout(() => {
        try {
          URL.revokeObjectURL(url);
        } catch {
          // Ignore revoke failure
        }
      }, 1000);
      saveLastBackupMeta(meta);
      return { ok: true, fileName, meta };
    } catch (err) {
      return { ok: false, error: err?.message || "Could not generate backup file." };
    }
  }

  function isPlainObject(v) {
    return typeof v === "object" && v !== null && !Array.isArray(v);
  }

  function parseAndValidatePwaBackup(jsonText) {
    if (typeof jsonText !== "string" || !jsonText.trim()) {
      return { ok: false, error: "The selected file is empty." };
    }

    let root;
    try {
      root = JSON.parse(jsonText.trim());
    } catch {
      return { ok: false, error: "The selected file is not valid JSON." };
    }

    if (!isPlainObject(root)) {
      return { ok: false, error: "Backup file format is invalid." };
    }
    if (root.format !== BACKUP_FORMAT) {
      return { ok: false, error: "Unrecognized backup file. Please choose a valid LendBook backup." };
    }
    if (!Number.isInteger(root.schemaVersion)) {
      return { ok: false, error: "Backup file is missing a valid schema version." };
    }
    if (root.schemaVersion !== BACKUP_SCHEMA_VERSION) {
      return {
        ok: false,
        error: `Unsupported backup version (${root.schemaVersion}). Please update LendBook to restore this file.`,
      };
    }
    if (typeof root.platform !== "string" || !root.platform) {
      return { ok: false, error: "Backup file is missing its platform identifier." };
    }
    if (root.platform === "android") {
      return {
        ok: false,
        error:
          "This backup was exported from the Android LendBook app. Android and PWA backups are separate and cannot be cross-imported.",
      };
    }
    if (root.platform !== BACKUP_PLATFORM) {
      return {
        ok: false,
        error: `Incompatible backup platform "${root.platform}". Expected a PWA LendBook backup.`,
      };
    }
    if (typeof root.exportedAt !== "string" || !root.exportedAt.trim()) {
      return { ok: false, error: "Backup file is missing its export timestamp." };
    }
    if (!isPlainObject(root.data)) {
      return { ok: false, error: "Backup file is missing the data section." };
    }
    if (!Array.isArray(root.data.loans)) {
      return { ok: false, error: "Backup file is missing the loans list." };
    }

    const seenLoanIds = new Set();
    const seenPaymentIds = new Set();
    const validatedLoans = [];

    for (let i = 0; i < root.data.loans.length; i++) {
      const rawLoan = root.data.loans[i];
      if (!isPlainObject(rawLoan)) {
        return { ok: false, error: `Loan record #${i + 1} is corrupted.` };
      }
      if (!Number.isInteger(rawLoan.id) || rawLoan.id <= 0) {
        return { ok: false, error: `Loan record #${i + 1} is missing a valid numeric ID.` };
      }
      if (seenLoanIds.has(rawLoan.id)) {
        return { ok: false, error: `Backup contains duplicate loan ID (${rawLoan.id}).` };
      }
      seenLoanIds.add(rawLoan.id);

      if (typeof rawLoan.name !== "string" || !rawLoan.name.trim()) {
        return { ok: false, error: `Loan #${rawLoan.id} is missing a contact name.` };
      }
      if (rawLoan.phone !== undefined && typeof rawLoan.phone !== "string") {
        return { ok: false, error: `Loan #${rawLoan.id} (${rawLoan.name}) has an invalid phone field.` };
      }
      if (
        typeof rawLoan.principalAmount !== "number" ||
        !Number.isFinite(rawLoan.principalAmount) ||
        rawLoan.principalAmount < 0
      ) {
        return { ok: false, error: `Loan #${rawLoan.id} (${rawLoan.name}) has an invalid principal amount.` };
      }
      if (
        typeof rawLoan.annualInterestRate !== "number" ||
        !Number.isFinite(rawLoan.annualInterestRate) ||
        rawLoan.annualInterestRate < 0
      ) {
        return { ok: false, error: `Loan #${rawLoan.id} (${rawLoan.name}) has an invalid interest rate.` };
      }
      if (
        rawLoan.interestType !== undefined &&
        rawLoan.interestType !== "SIMPLE" &&
        rawLoan.interestType !== "COMPOUND"
      ) {
        return { ok: false, error: `Loan #${rawLoan.id} (${rawLoan.name}) has an unsupported interest type.` };
      }
      if (
        rawLoan.interestMode !== undefined &&
        rawLoan.interestMode !== "FIXED" &&
        rawLoan.interestMode !== "REDUCING"
      ) {
        return { ok: false, error: `Loan #${rawLoan.id} (${rawLoan.name}) has an unsupported interest mode.` };
      }
      if (
        rawLoan.direction !== undefined &&
        rawLoan.direction !== "LENT" &&
        rawLoan.direction !== "BORROWED"
      ) {
        return { ok: false, error: `Loan #${rawLoan.id} (${rawLoan.name}) has an unsupported direction.` };
      }
      if (!Number.isInteger(rawLoan.tenureMonths) || rawLoan.tenureMonths < 1) {
        return { ok: false, error: `Loan #${rawLoan.id} (${rawLoan.name}) has an invalid tenure.` };
      }
      if (
        typeof rawLoan.startDateMillis !== "number" ||
        !Number.isFinite(rawLoan.startDateMillis) ||
        rawLoan.startDateMillis <= 0
      ) {
        return { ok: false, error: `Loan #${rawLoan.id} (${rawLoan.name}) is missing a valid start date.` };
      }
      if (!Array.isArray(rawLoan.payments)) {
        return { ok: false, error: `Loan #${rawLoan.id} (${rawLoan.name}) is missing its payments array.` };
      }

      const validatedPayments = [];
      for (let j = 0; j < rawLoan.payments.length; j++) {
        const rawPay = rawLoan.payments[j];
        if (!isPlainObject(rawPay)) {
          return { ok: false, error: `Payment #${j + 1} on loan "${rawLoan.name}" is corrupted.` };
        }
        if (!Number.isInteger(rawPay.id) || rawPay.id <= 0) {
          return { ok: false, error: `Payment #${j + 1} on loan "${rawLoan.name}" has an invalid ID.` };
        }
        if (seenPaymentIds.has(rawPay.id)) {
          return { ok: false, error: `Backup contains duplicate payment ID (${rawPay.id}).` };
        }
        seenPaymentIds.add(rawPay.id);

        if (typeof rawPay.amount !== "number" || !Number.isFinite(rawPay.amount) || rawPay.amount <= 0) {
          return { ok: false, error: `Payment #${rawPay.id} on loan "${rawLoan.name}" has an invalid amount.` };
        }
        if (
          typeof rawPay.dateMillis !== "number" ||
          !Number.isFinite(rawPay.dateMillis) ||
          rawPay.dateMillis <= 0
        ) {
          return { ok: false, error: `Payment #${rawPay.id} on loan "${rawLoan.name}" is missing a valid date.` };
        }
        if (rawPay.note !== undefined && typeof rawPay.note !== "string") {
          return { ok: false, error: `Payment #${rawPay.id} on loan "${rawLoan.name}" has an invalid note.` };
        }
        validatedPayments.push(clonePaymentPreservingFields(rawPay));
      }

      const clonedLoan = cloneLoanPreservingFields(rawLoan);
      clonedLoan.payments = validatedPayments;
      validatedLoans.push(clonedLoan);
    }

    let validatedPrefs = { currency: "INR", daysBeforeDue: 30 };
    if (root.data.preferences !== undefined && root.data.preferences !== null) {
      if (!isPlainObject(root.data.preferences)) {
        return { ok: false, error: "Backup preferences section is corrupted." };
      }
      const rawPrefs = root.data.preferences;
      const curValid = CURRENCIES.some((c) => c.code === rawPrefs.currency) ? rawPrefs.currency : "INR";
      const daysValid = Number.isFinite(rawPrefs.daysBeforeDue)
        ? Math.max(1, Math.min(90, Math.round(rawPrefs.daysBeforeDue)))
        : 30;
      validatedPrefs = {
        ...rawPrefs,
        currency: curValid,
        daysBeforeDue: daysValid,
      };
    }

    const lentLoans = validatedLoans.filter((l) => l.direction === "LENT").length;
    const borrowedLoans = validatedLoans.filter((l) => l.direction === "BORROWED").length;
    const totalPayments = validatedLoans.reduce((sum, l) => sum + l.payments.length, 0);

    return {
      ok: true,
      preview: {
        exportedAt: root.exportedAt,
        appVersion: typeof root.appVersion === "string" ? root.appVersion : "1.0",
        totalLoans: validatedLoans.length,
        lentLoans,
        borrowedLoans,
        totalPayments,
        isEmptyBackup: validatedLoans.length === 0,
        currency: validatedPrefs.currency,
        parsed: {
          loans: validatedLoans,
          preferences: validatedPrefs,
          demoSeeded: root.data.demoSeeded !== false,
        },
      },
    };
  }

  function persistBackupSnapshotSafely(nextLoans, nextPrefs, nextDemoSeeded = "true") {
    const prevLoansRaw = localStorage.getItem(STORAGE_KEY_LOANS);
    const prevPrefsRaw = localStorage.getItem(STORAGE_KEY_PREFS);
    const prevDemoRaw = localStorage.getItem(STORAGE_KEY_DEMO_SEEDED);
    const prevLoansState = state.loans;
    const prevPrefsState = state.prefs;

    try {
      localStorage.setItem(STORAGE_KEY_LOANS, JSON.stringify(nextLoans));
      localStorage.setItem(STORAGE_KEY_PREFS, JSON.stringify(nextPrefs));
      localStorage.setItem(STORAGE_KEY_DEMO_SEEDED, String(nextDemoSeeded));
      state.loans = nextLoans;
      state.prefs = nextPrefs;
      return { ok: true };
    } catch (err) {
      // Atomic rollback of all existing keys + runtime state on QuotaExceededError or write failure
      try {
        if (prevLoansRaw === null) localStorage.removeItem(STORAGE_KEY_LOANS);
        else localStorage.setItem(STORAGE_KEY_LOANS, prevLoansRaw);

        if (prevPrefsRaw === null) localStorage.removeItem(STORAGE_KEY_PREFS);
        else localStorage.setItem(STORAGE_KEY_PREFS, prevPrefsRaw);

        if (prevDemoRaw === null) localStorage.removeItem(STORAGE_KEY_DEMO_SEEDED);
        else localStorage.setItem(STORAGE_KEY_DEMO_SEEDED, prevDemoRaw);
      } catch {
        // Best-effort rollback
      }
      state.loans = prevLoansState;
      state.prefs = prevPrefsState;
      const isQuota = err && (err.name === "QuotaExceededError" || err.code === 22 || err.code === 1014);
      return {
        ok: false,
        error: isQuota
          ? "Browser storage limit reached. Your existing data was preserved untouched."
          : err?.message || "Failed to save restored data. Existing data was preserved.",
      };
    }
  }

  function mergePwaBackup(parsedBackup) {
    const workingLoans = readRawStorageLoansOrState();
    const existingById = new Map();
    const existingPaymentsById = new Map();

    for (const loan of workingLoans) {
      existingById.set(loan.id, loan);
      for (const pay of loan.payments || []) {
        existingPaymentsById.set(pay.id, { loanId: loan.id, payment: pay });
      }
    }

    let addedLoans = 0;
    let addedPayments = 0;
    let skippedDuplicatePayments = 0;
    let skippedConflicts = 0;

    for (const incomingLoan of parsedBackup.loans) {
      const existing = existingById.get(incomingLoan.id);
      if (!existing) {
        const cleanLoan = cloneLoanPreservingFields(incomingLoan);
        const acceptedPayments = [];
        for (const p of cleanLoan.payments) {
          if (existingPaymentsById.has(p.id)) {
            skippedConflicts++;
          } else {
            const clonedPay = clonePaymentPreservingFields(p);
            acceptedPayments.push(clonedPay);
            existingPaymentsById.set(clonedPay.id, { loanId: cleanLoan.id, payment: clonedPay });
            addedPayments++;
          }
        }
        cleanLoan.payments = acceptedPayments;
        workingLoans.push(cleanLoan);
        existingById.set(cleanLoan.id, cleanLoan);
        addedLoans++;
      } else {
        const sameIdentity =
          existing.name.trim().toLowerCase() === incomingLoan.name.trim().toLowerCase() &&
          (existing.direction || "LENT") === (incomingLoan.direction || "LENT");

        if (!sameIdentity) {
          skippedConflicts++;
          skippedConflicts += (incomingLoan.payments || []).length;
        } else {
          existing.payments = Array.isArray(existing.payments) ? existing.payments : [];
          for (const p of incomingLoan.payments || []) {
            const existingEntry = existingPaymentsById.get(p.id);
            if (existingEntry) {
              const ep = existingEntry.payment;
              const matches =
                existingEntry.loanId === existing.id &&
                Math.abs(Number(ep.amount) - Number(p.amount)) < 0.01 &&
                Number(ep.dateMillis) === Number(p.dateMillis) &&
                String(ep.note || "").trim() === String(p.note || "").trim();
              if (matches) skippedDuplicatePayments++;
              else skippedConflicts++;
            } else {
              const clonedPay = clonePaymentPreservingFields(p);
              existing.payments.push(clonedPay);
              existingPaymentsById.set(clonedPay.id, { loanId: existing.id, payment: clonedPay });
              addedPayments++;
            }
          }
        }
      }
    }

    const currentPrefs = readRawStoragePrefsOrState();
    const persistResult = persistBackupSnapshotSafely(workingLoans, currentPrefs, "true");
    if (!persistResult.ok) {
      return persistResult;
    }

    return {
      ok: true,
      summary: {
        mode: "MERGE",
        addedLoans,
        addedPayments,
        skippedDuplicatePayments,
        skippedConflicts,
        totalLoans: workingLoans.length,
      },
    };
  }

  function replacePwaBackup(parsedBackup, safetyExporter = () => exportPwaBackupFile("LendBook-Safety-Backup")) {
    // Safety backup MUST succeed before any existing record is modified
    const safetyRes = safetyExporter();
    if (!safetyRes || !safetyRes.ok) {
      return {
        ok: false,
        error:
          safetyRes?.error ||
          "Could not save pre-replace safety backup. Replace aborted and existing data was kept untouched.",
      };
    }

    const nextLoans = parsedBackup.loans.map(cloneLoanPreservingFields);
    const nextPrefs = { ...parsedBackup.preferences };
    const persistResult = persistBackupSnapshotSafely(nextLoans, nextPrefs, "true");
    if (!persistResult.ok) {
      return persistResult;
    }

    const totalPayments = nextLoans.reduce((sum, l) => sum + l.payments.length, 0);
    return {
      ok: true,
      safetyFileName: safetyRes.fileName,
      summary: {
        mode: "REPLACE",
        totalLoans: nextLoans.length,
        totalPayments,
      },
    };
  }

  function formatBackupTimestamp(isoStr) {
    try {
      const d = new Date(isoStr);
      if (Number.isNaN(d.getTime())) return isoStr;
      return d.toLocaleString(undefined, {
        day: "2-digit",
        month: "short",
        year: "numeric",
        hour: "2-digit",
        minute: "2-digit",
      });
    } catch {
      return isoStr;
    }
  }

  function openBackupModal(initialState = {}) {
    let modalState = {
      preview: initialState.preview || null,
      fileName: initialState.fileName || "",
      mode: initialState.mode || "MERGE", // MERGE | REPLACE
      confirmingReplace: false,
      status: initialState.status || null, // { tone: 'success'|'info'|'error', text: string }
    };

    function renderBackupSheet() {
      const lastMeta = loadLastBackupMeta();
      const lastText = lastMeta
        ? `Last backup: ${formatBackupTimestamp(lastMeta.exportedAt)} (${lastMeta.loanCount} loans, ${lastMeta.paymentCount} payments)`
        : "Last backup: No backup saved yet";

      const p = modalState.preview;

      els.modalRoot.classList.remove("hidden");
      els.modalRoot.innerHTML = `
        <div class="modal-sheet">
          <h3 class="modal-title">Data & Backup</h3>
          <p class="modal-desc">Save or restore your LendBook records locally on your device.</p>

          ${
            modalState.status
              ? `<div id="bk-status" class="backup-status ${modalState.status.tone}">${escapeHtml(modalState.status.text)}</div>`
              : ""
          }

          <div class="backup-section">
            <h4 class="backup-section-title">Backup</h4>
            <p class="backup-info-text">Includes all Lent & Borrowed loans, contact info, payment history, notes, currency, and app settings.</p>
            <div class="backup-last-meta" id="bk-last-meta">${escapeHtml(lastText)}</div>
            <button type="button" id="bk-create-btn" class="btn-primary" style="min-height:48px;">Create Backup</button>
            <div class="backup-security-note">Backup files are unencrypted JSON. Keep them in a safe folder or private drive.</div>
          </div>

          <div class="backup-section" style="margin-bottom:14px;">
            <h4 class="backup-section-title">Restore</h4>
            <p class="backup-info-text">Select a LendBook JSON backup file to preview and merge or replace your records.</p>
            <input id="bk-file-input" type="file" accept=".json,application/json" class="hidden" />
            <button type="button" id="bk-select-btn" class="btn-secondary-tonal">Select Backup File</button>

            ${
              p
                ? `
              <div class="backup-preview-card" id="bk-preview">
                <div class="backup-preview-title">Preview Backup${modalState.fileName ? ` • ${escapeHtml(modalState.fileName)}` : ""}</div>
                <div class="backup-preview-meta">Exported: ${escapeHtml(formatBackupTimestamp(p.exportedAt))} • v${escapeHtml(p.appVersion)}</div>
                <div class="backup-preview-counts">
                  ${
                    p.isEmptyBackup
                      ? "Empty backup (0 loans, 0 payments)"
                      : `${p.totalLoans} loans (${p.lentLoans} Lent, ${p.borrowedLoans} Borrowed) • ${p.totalPayments} payments • ${escapeHtml(p.currency)}`
                  }
                </div>
                ${
                  p.isEmptyBackup
                    ? `<div class="helper-text" style="color:var(--due-soon-fg);margin:0 0 10px;">Restoring an empty backup will not auto-add demo loans.</div>`
                    : ""
                }

                <div class="field" style="margin-bottom:10px;">
                  <label>Restore Mode</label>
                  <div class="segmented">
                    <button type="button" class="seg-btn ${modalState.mode === "MERGE" ? "selected" : ""}" data-rmode="MERGE">Merge (Recommended)</button>
                    <button type="button" class="seg-btn ${modalState.mode === "REPLACE" ? "selected" : ""}" data-rmode="REPLACE">Replace All</button>
                  </div>
                </div>

                ${
                  modalState.mode === "MERGE"
                    ? `
                      <div class="helper-text" style="margin:0 0 10px;">Keeps your current loans untouched and safely adds missing loans and payments without duplicates.</div>
                      <button type="button" id="bk-merge-btn" class="btn-primary" style="min-height:48px;">Merge with Existing Data</button>
                    `
                    : !modalState.confirmingReplace
                    ? `
                      <div class="helper-text" style="color:var(--danger);margin:0 0 10px;">Replaces all current loans, payments, and preferences after saving a safety backup first.</div>
                      <button type="button" id="bk-replace-btn" class="btn-danger-outline">Replace Existing Data</button>
                    `
                    : `
                      <div class="backup-status error" style="margin-bottom:10px;">
                        <strong>Confirm Replace:</strong> All existing records will be replaced by ${p.totalLoans} loan(s) and ${p.totalPayments} payment(s). A safety backup will be downloaded first; if it fails, nothing is changed.
                      </div>
                      <div style="display:flex;gap:8px;">
                        <button type="button" id="bk-replace-cancel" class="btn-outline" style="flex:1;">Cancel</button>
                        <button type="button" id="bk-replace-confirm" class="btn-danger" style="flex:2;">Save Safety Backup & Replace</button>
                      </div>
                    `
                }
              </div>
            `
                : ""
            }
          </div>

          <button type="button" id="bk-close-btn" class="btn-outline" style="width:100%;">Close</button>
        </div>
      `;

      document.getElementById("bk-close-btn").addEventListener("click", closeModal);

      document.getElementById("bk-create-btn").addEventListener("click", () => {
        const res = exportPwaBackupFile("LendBook-Backup");
        if (res.ok) {
          modalState.status = {
            tone: "success",
            text: `Backup downloaded as ${res.fileName} (${res.meta.loanCount} loans, ${res.meta.paymentCount} payments).`,
          };
          showToast("Backup file downloaded");
        } else {
          modalState.status = { tone: "error", text: res.error };
        }
        renderBackupSheet();
      });

      const fileInput = document.getElementById("bk-file-input");
      document.getElementById("bk-select-btn").addEventListener("click", () => {
        fileInput.click();
      });
      fileInput.addEventListener("change", async (e) => {
        const file = e.target.files?.[0];
        if (!file) return;
        try {
          const text = await file.text();
          const parsedRes = parseAndValidatePwaBackup(text);
          if (parsedRes.ok) {
            modalState.preview = parsedRes.preview;
            modalState.fileName = file.name || "";
            modalState.mode = "MERGE";
            modalState.confirmingReplace = false;
            modalState.status = null;
          } else {
            modalState.preview = null;
            modalState.fileName = "";
            modalState.confirmingReplace = false;
            modalState.status = { tone: "error", text: parsedRes.error };
          }
        } catch {
          modalState.preview = null;
          modalState.status = { tone: "error", text: "Could not read the selected file." };
        }
        renderBackupSheet();
      });

      els.modalRoot.querySelectorAll("[data-rmode]").forEach((btn) =>
        btn.addEventListener("click", () => {
          modalState.mode = btn.dataset.rmode;
          modalState.confirmingReplace = false;
          renderBackupSheet();
        })
      );

      document.getElementById("bk-merge-btn")?.addEventListener("click", () => {
        if (!modalState.preview) return;
        const res = mergePwaBackup(modalState.preview.parsed);
        if (res.ok) {
          const s = res.summary;
          let msg = `Merge complete: ${s.addedLoans} loan(s) added, ${s.addedPayments} payment(s) added`;
          if (s.skippedDuplicatePayments > 0) msg += `, ${s.skippedDuplicatePayments} duplicate(s) skipped`;
          if (s.skippedConflicts > 0) msg += `, ${s.skippedConflicts} conflict(s) preserved`;
          msg += ".";
          modalState.preview = null;
          modalState.confirmingReplace = false;
          modalState.status = { tone: "success", text: msg };
          state.search = "";
          state.filter = "ALL";
          render();
          showToast("Backup merged");
        } else {
          modalState.status = { tone: "error", text: res.error };
        }
        renderBackupSheet();
      });

      document.getElementById("bk-replace-btn")?.addEventListener("click", () => {
        modalState.confirmingReplace = true;
        renderBackupSheet();
      });

      document.getElementById("bk-replace-cancel")?.addEventListener("click", () => {
        modalState.confirmingReplace = false;
        renderBackupSheet();
      });

      document.getElementById("bk-replace-confirm")?.addEventListener("click", () => {
        if (!modalState.preview) return;
        const res = replacePwaBackup(modalState.preview.parsed);
        if (res.ok) {
          modalState.preview = null;
          modalState.mode = "MERGE";
          modalState.confirmingReplace = false;
          modalState.status = {
            tone: "success",
            text: `Safety backup (${res.safetyFileName}) saved and data replaced (${res.summary.totalLoans} loans, ${res.summary.totalPayments} payments restored).`,
          };
          state.search = "";
          state.filter = "ALL";
          render();
          showToast("Data replaced cleanly");
        } else {
          modalState.confirmingReplace = false;
          modalState.status = { tone: "error", text: res.error };
        }
        renderBackupSheet();
      });
    }

    renderBackupSheet();
  }

  function openIosInstallGuide() {
    els.modalRoot.classList.remove("hidden");
    els.modalRoot.innerHTML = `
      <div class="modal-sheet">
        <h3 class="modal-title">Add LendBook to Home Screen</h3>
        <p class="modal-desc">Install LendBook as a full-screen app on iPhone or iPad:</p>
        <ol style="padding-left:20px;line-height:1.7;font-size:15px;margin:0 0 18px;">
          <li>Tap the <strong>Share</strong> icon in Safari's bottom bar.</li>
          <li>Scroll down and tap <strong>Add to Home Screen</strong>.</li>
          <li>Tap <strong>Add</strong> in the top-right corner.</li>
        </ol>
        <button type="button" id="ios-close" class="btn-primary">Got it</button>
      </div>
    `;
    document.getElementById("ios-close").addEventListener("click", closeModal);
  }

  // --- Wire Shell Events ---
  els.modalRoot.addEventListener("click", (e) => {
    if (e.target === els.modalRoot) closeModal();
  });
  els.navLent.addEventListener("click", () => {
    state.selectedDirection = "LENT";
    state.search = "";
    state.filter = "ALL";
    state.screen = "home";
    render();
    window.scrollTo(0, 0);
  });
  els.navBorrowed.addEventListener("click", () => {
    state.selectedDirection = "BORROWED";
    state.search = "";
    state.filter = "ALL";
    state.screen = "home";
    render();
    window.scrollTo(0, 0);
  });
  els.navSummary.addEventListener("click", () => {
    state.screen = "summary";
    render();
    window.scrollTo(0, 0);
  });
  els.navCalc.addEventListener("click", () => {
    state.screen = "calculator";
    render();
    window.scrollTo(0, 0);
  });
  els.fabAdd.addEventListener("click", () => {
    if (!requireOnlineForWrite()) return;
    openAddEdit(null, null, state.selectedDirection);
  });

  // Online / Offline handling
  window.addEventListener("online", () => {
    state.online = true;
    render();
  });
  window.addEventListener("offline", () => {
    state.online = false;
    render();
  });

  // PWA Installation (Android/Desktop native prompt + iOS Safari guide)
  const isStandalone =
    window.matchMedia("(display-mode: standalone)").matches ||
    window.navigator.standalone === true;
  const isIos = /iPad|iPhone|iPod/.test(navigator.userAgent) && !window.MSStream;

  window.addEventListener("beforeinstallprompt", (event) => {
    event.preventDefault();
    state.deferredInstallPrompt = event;
    if (!isStandalone && !state.installDismissed) {
      els.installSubtitle.textContent = "Install for a fast, app-like experience";
      els.installActionBtn.textContent = "Install";
      els.installBanner.classList.remove("hidden");
    }
  });

  if (isIos && !isStandalone) {
    els.installSubtitle.textContent = "Tap Share → Add to Home Screen";
    els.installActionBtn.textContent = "How";
    els.installBanner.classList.remove("hidden");
  }

  els.installActionBtn.addEventListener("click", async () => {
    if (state.deferredInstallPrompt) {
      state.deferredInstallPrompt.prompt();
      await state.deferredInstallPrompt.userChoice;
      state.deferredInstallPrompt = null;
      els.installBanner.classList.add("hidden");
    } else if (isIos) {
      openIosInstallGuide();
    }
  });

  els.installDismissBtn.addEventListener("click", () => {
    state.installDismissed = true;
    els.installBanner.classList.add("hidden");
  });

  window.addEventListener("appinstalled", () => {
    els.installBanner.classList.add("hidden");
    showToast("LendBook installed!");
  });

  // Safe Service Worker registration
  if ("serviceWorker" in navigator) {
    window.addEventListener("load", () => {
      navigator.serviceWorker
        .register("./sw.js", { updateViaCache: "none" })
        .then((registration) => {
          // Check the deployed worker on every app load so installed PWAs receive updates.
          registration.update().catch(() => {
            // Keep the installed app usable when the update check is temporarily unavailable.
          });
        })
        .catch(() => {
          // Safely ignore registration errors so the app keeps working normally.
        });
    });
  }

  // Seed realistic demo loans once on empty browser storage
  seedDemoDataIfEmpty();

  // Optional test hook for Node unit tests (no effect in browser runtime)
  if (typeof globalThis !== "undefined" && globalThis.__LENDBOOK_ENABLE_TEST_HOOK__) {
    globalThis.__LENDBOOK_TEST_API__ = {
      STORAGE_KEY_LOANS,
      STORAGE_KEY_PREFS,
      STORAGE_KEY_DEMO_SEEDED,
      STORAGE_KEY_LAST_BACKUP,
      getState: () => state,
      seedDemoDataIfEmpty,
      buildPwaBackupPayload,
      exportPwaBackupFile,
      parseAndValidatePwaBackup,
      mergePwaBackup,
      replacePwaBackup,
      persistBackupSnapshotSafely,
    };
  }

  // Initial render
  render();
})();
