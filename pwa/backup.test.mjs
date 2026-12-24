import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";

function createTestEnvironment({ throwQuotaOnWrite = false, preSeed = null } = {}) {
  const store = new Map();
  if (preSeed) {
    for (const [k, v] of Object.entries(preSeed)) {
      store.set(k, v);
    }
  }

  let failNextLoansWrite = false;
  const localStorage = {
    getItem(key) {
      return store.has(key) ? store.get(key) : null;
    },
    setItem(key, value) {
      if ((throwQuotaOnWrite || failNextLoansWrite) && key === "lendbook_pwa_loans_v1") {
        const err = new Error("Quota exceeded");
        err.name = "QuotaExceededError";
        throw err;
      }
      store.set(key, String(value));
    },
    removeItem(key) {
      store.delete(key);
    },
    clear() {
      throw new Error("localStorage.clear() must NEVER be called!");
    },
  };

  const downloads = [];
  const fakeEl = () => ({
    classList: { add() {}, remove() {}, toggle() {} },
    addEventListener() {},
    setAttribute() {},
    querySelectorAll() {
      return [];
    },
    style: {},
    innerHTML: "",
    textContent: "",
    value: "",
    click() {
      if (this.download) {
        downloads.push({ fileName: this.download, href: this.href });
      }
    },
  });

  const document = {
    body: { appendChild() {}, removeChild() {} },
    getElementById() {
      return fakeEl();
    },
    createElement() {
      return fakeEl();
    },
  };

  const windowObj = {
    addEventListener() {},
    matchMedia() {
      return { matches: false };
    },
    navigator: { onLine: true, userAgent: "node-test" },
    scrollTo() {},
  };

  const context = vm.createContext({
    console,
    Date,
    Math,
    Number,
    String,
    Boolean,
    Array,
    Object,
    Set,
    Map,
    JSON,
    URL: {
      createObjectURL: () => "blob:test-url",
      revokeObjectURL: () => {},
    },
    Blob: class FakeBlob {
      constructor(parts, opts) {
        this.parts = parts;
        this.type = opts?.type;
      }
    },
    setTimeout: () => 0,
    clearTimeout: () => {},
    encodeURIComponent,
    localStorage,
    document,
    window: windowObj,
    navigator: windowObj.navigator,
    __LENDBOOK_ENABLE_TEST_HOOK__: true,
  });

  const code = fs.readFileSync(path.resolve("pwa/app.js"), "utf8");
  vm.runInContext(code, context);

  return {
    api: context.__LENDBOOK_TEST_API__,
    store,
    downloads,
    setFailNextLoansWrite(val) {
      failNextLoansWrite = val;
    },
  };
}

test("PWA exports all Lent & Borrowed loans, unknown fields, payments, and preferences", () => {
  const customLoans = [
    {
      id: 11,
      contactKey: "alice|111",
      direction: "LENT",
      name: "Alice",
      phone: "111",
      principalAmount: 50000,
      annualInterestRate: 14,
      interestType: "SIMPLE",
      interestMode: "FIXED",
      tenureMonths: 12,
      startDateMillis: 1700000000000,
      notes: "Business",
      futureLoanMeta: "keep-me-v2",
      payments: [
        { id: 101, amount: 5000, dateMillis: 1705000000000, note: "UPI", futurePayMeta: 42 },
      ],
    },
    {
      id: 12,
      contactKey: "bob|222",
      direction: "BORROWED",
      name: "Bob",
      phone: "222",
      principalAmount: 30000,
      annualInterestRate: 10,
      interestType: "COMPOUND",
      interestMode: "REDUCING",
      tenureMonths: 6,
      startDateMillis: 1701000000000,
      notes: "Short loan",
      payments: [],
    },
  ];

  const { api } = createTestEnvironment({
    preSeed: {
      lendbook_pwa_loans_v1: JSON.stringify(customLoans),
      lendbook_pwa_prefs_v1: JSON.stringify({ currency: "USD", daysBeforeDue: 15, futurePref: "abc" }),
      lendbook_pwa_demo_seeded_v1: "true",
    },
  });

  const { json, meta } = api.buildPwaBackupPayload();
  assert.equal(meta.loanCount, 2);
  assert.equal(meta.paymentCount, 1);

  const parsedJson = JSON.parse(json);
  assert.equal(parsedJson.format, "lendbook-backup");
  assert.equal(parsedJson.schemaVersion, 1);
  assert.equal(parsedJson.platform, "pwa");
  assert.equal(parsedJson.data.loans[0].futureLoanMeta, "keep-me-v2");
  assert.equal(parsedJson.data.loans[0].payments[0].futurePayMeta, 42);
  assert.equal(parsedJson.data.preferences.currency, "USD");
  assert.equal(parsedJson.data.preferences.futurePref, "abc");
});

test("PWA rejects corrupted, Android-platform, wrong-version, and incomplete backups", () => {
  const { api } = createTestEnvironment();

  assert.equal(api.parseAndValidatePwaBackup("").ok, false);
  assert.equal(api.parseAndValidatePwaBackup("{broken json").ok, false);
  assert.equal(api.parseAndValidatePwaBackup("[]").ok, false);

  const androidFile = JSON.stringify({
    format: "lendbook-backup",
    schemaVersion: 1,
    platform: "android",
    exportedAt: "2026-12-24T00:00:00Z",
    data: { borrowers: [] },
  });
  const androidRes = api.parseAndValidatePwaBackup(androidFile);
  assert.equal(androidRes.ok, false);
  assert.match(androidRes.error, /Android/);

  const badVersion = JSON.stringify({
    format: "lendbook-backup",
    schemaVersion: 9,
    platform: "pwa",
    exportedAt: "2026-12-24T00:00:00Z",
    data: { loans: [] },
  });
  const verRes = api.parseAndValidatePwaBackup(badVersion);
  assert.equal(verRes.ok, false);
  assert.match(verRes.error, /Unsupported backup version/);

  const badLoan = JSON.stringify({
    format: "lendbook-backup",
    schemaVersion: 1,
    platform: "pwa",
    exportedAt: "2026-12-24T00:00:00Z",
    data: { loans: [{ id: 1, name: "", principalAmount: 100 }] },
  });
  assert.equal(api.parseAndValidatePwaBackup(badLoan).ok, false);
});

test("PWA merge adds missing loans/payments, is idempotent on double-restore, and preserves conflicts", () => {
  const existing = [
    {
      id: 1,
      contactKey: "alice|111",
      direction: "LENT",
      name: "Alice",
      phone: "111",
      principalAmount: 10000,
      annualInterestRate: 12,
      interestType: "SIMPLE",
      interestMode: "FIXED",
      tenureMonths: 12,
      startDateMillis: 1700000000000,
      notes: "Local note preserved",
      payments: [{ id: 51, amount: 2000, dateMillis: 1702000000000, note: "Cash" }],
    },
  ];
  const { api } = createTestEnvironment({
    preSeed: {
      lendbook_pwa_loans_v1: JSON.stringify(existing),
      lendbook_pwa_prefs_v1: JSON.stringify({ currency: "INR", daysBeforeDue: 30 }),
      lendbook_pwa_demo_seeded_v1: "true",
    },
  });

  const backupJson = JSON.stringify({
    format: "lendbook-backup",
    schemaVersion: 1,
    platform: "pwa",
    exportedAt: "2026-12-24T00:00:00Z",
    appVersion: "1.0",
    data: {
      loans: [
        {
          id: 1,
          contactKey: "alice|111",
          direction: "LENT",
          name: "Alice",
          phone: "999",
          principalAmount: 10000,
          annualInterestRate: 12,
          interestType: "SIMPLE",
          interestMode: "FIXED",
          tenureMonths: 12,
          startDateMillis: 1700000000000,
          notes: "Old note",
          payments: [
            { id: 51, amount: 2000, dateMillis: 1702000000000, note: "Cash" },
            { id: 52, amount: 3000, dateMillis: 1703000000000, note: "UPI" },
          ],
        },
        {
          id: 2,
          contactKey: "bob|222",
          direction: "BORROWED",
          name: "Bob",
          phone: "222",
          principalAmount: 20000,
          annualInterestRate: 10,
          interestType: "SIMPLE",
          interestMode: "FIXED",
          tenureMonths: 12,
          startDateMillis: 1701000000000,
          notes: "New borrowed loan",
          payments: [],
        },
      ],
      preferences: { currency: "USD", daysBeforeDue: 7 },
      demoSeeded: true,
    },
  });

  const parsed = api.parseAndValidatePwaBackup(backupJson);
  assert.equal(parsed.ok, true);

  const first = api.mergePwaBackup(parsed.preview.parsed);
  assert.equal(first.ok, true);
  assert.equal(first.summary.addedLoans, 1);
  assert.equal(first.summary.addedPayments, 1);
  assert.equal(first.summary.skippedDuplicatePayments, 1);
  assert.equal(api.getState().loans.length, 2);
  assert.equal(api.getState().loans[0].notes, "Local note preserved");
  assert.equal(api.getState().loans[0].payments.length, 2);
  assert.equal(api.getState().prefs.currency, "INR"); // Merge keeps existing prefs

  // Double restore creates zero duplicates
  const second = api.mergePwaBackup(parsed.preview.parsed);
  assert.equal(second.ok, true);
  assert.equal(second.summary.addedLoans, 0);
  assert.equal(second.summary.addedPayments, 0);
  assert.equal(second.summary.skippedDuplicatePayments, 2);
});

test("PWA replace aborts if safety backup fails, rolls back on quota error, and blocks demo re-seeding on empty restore", () => {
  const initialLoans = [
    {
      id: 1,
      contactKey: "alice|111",
      direction: "LENT",
      name: "Alice",
      phone: "111",
      principalAmount: 10000,
      annualInterestRate: 12,
      interestType: "SIMPLE",
      interestMode: "FIXED",
      tenureMonths: 12,
      startDateMillis: 1700000000000,
      notes: "Original",
      payments: [],
    },
  ];

  const env = createTestEnvironment({
    preSeed: {
      lendbook_pwa_loans_v1: JSON.stringify(initialLoans),
      lendbook_pwa_prefs_v1: JSON.stringify({ currency: "INR", daysBeforeDue: 30 }),
      lendbook_pwa_demo_seeded_v1: "true",
    },
  });

  const emptyBackup = env.api.parseAndValidatePwaBackup(
    JSON.stringify({
      format: "lendbook-backup",
      schemaVersion: 1,
      platform: "pwa",
      exportedAt: "2026-12-24T00:00:00Z",
      data: {
        loans: [],
        preferences: { currency: "EUR", daysBeforeDue: 10, extraPref: "kept" },
        demoSeeded: false,
      },
    })
  );
  assert.equal(emptyBackup.ok, true);
  assert.equal(emptyBackup.preview.isEmptyBackup, true);

  // 1) Safety backup failure aborts replace cleanly
  const aborted = env.api.replacePwaBackup(emptyBackup.preview.parsed, () => ({
    ok: false,
    error: "Download blocked",
  }));
  assert.equal(aborted.ok, false);
  assert.equal(env.api.getState().loans.length, 1);

  // 2) Storage quota failure rolls back all keys cleanly
  env.setFailNextLoansWrite(true);
  const quotaFail = env.api.replacePwaBackup(emptyBackup.preview.parsed);
  assert.equal(quotaFail.ok, false);
  assert.equal(env.api.getState().loans.length, 1);
  assert.equal(JSON.parse(env.store.get("lendbook_pwa_loans_v1"))[0].name, "Alice");
  assert.equal(JSON.parse(env.store.get("lendbook_pwa_prefs_v1")).currency, "INR");

  // 3) Successful replace after safety backup downloads safety file and keeps demoSeeded="true" on empty restore
  env.setFailNextLoansWrite(false);
  const replaced = env.api.replacePwaBackup(emptyBackup.preview.parsed);
  assert.equal(replaced.ok, true);
  assert.ok(env.downloads.some((d) => d.fileName.startsWith("LendBook-Safety-Backup-")));
  assert.equal(env.api.getState().loans.length, 0);
  assert.equal(env.api.getState().prefs.currency, "EUR");
  assert.equal(env.api.getState().prefs.extraPref, "kept");
  assert.equal(env.store.get("lendbook_pwa_demo_seeded_v1"), "true");

  // Re-running seedDemoDataIfEmpty must NOT re-populate demo loans after intentionally empty restore
  env.api.seedDemoDataIfEmpty();
  assert.equal(env.api.getState().loans.length, 0);
});
