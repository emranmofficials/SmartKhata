const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_123";
const BOB_UID = "bob_other_456";
const SHOP_ID = "shop_001";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

const pastDate = (offsetMs = 5000) => new Date(Date.now() - offsetMs);

test("Unauthenticated user: denied on all SmartKhata collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("shops").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("sales").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("shops")
      .doc(SHOP_ID)
      .set({
        userId: ALICE_UID,
        name: "Unauthorized Shop",
        ownerName: "Hacker",
        category: "Grocery",
        currencyCode: "BDT",
        openingCashBalance: 1000,
        createdAt: pastDate(),
        updatedAt: pastDate(),
      })
  );
});

test("Cross-user isolation: Bob cannot read or write Alice's shop or ledger", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("shops")
      .doc(SHOP_ID)
      .set({
        userId: ALICE_UID,
        name: "Rahman Enterprise",
        ownerName: "Karim Rahman",
        category: "Grocery",
        currencyCode: "BDT",
        openingCashBalance: 5000,
        createdAt: pastDate(10000),
        updatedAt: pastDate(10000),
      });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("shops").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("shops")
      .doc(SHOP_ID)
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("shops")
      .doc(SHOP_ID)
      .update({ name: "Hijacked", updatedAt: pastDate(1000) })
  );
});

test("Shop: valid create, partial update, list query, and security bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const shopsRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("shops");

  const created = pastDate(10000);
  await assertSucceeds(
    shopsRef.doc(SHOP_ID).set({
      userId: ALICE_UID,
      name: "Mayer Doa Store",
      ownerName: "Abdul Karim",
      phone: "+8801711000000",
      address: "Mirpur 10, Dhaka",
      category: "Grocery",
      currencyCode: "BDT",
      openingCashBalance: 25000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List subcollection succeeds for owner
  await assertSucceeds(shopsRef.get());

  // Partial update succeeds
  await assertSucceeds(
    shopsRef.doc(SHOP_ID).update({
      name: "Mayer Doa General Store",
      currencyCode: "USD",
      updatedAt: pastDate(1000),
    })
  );

  // Immutable createdAt mutation fails
  await assertFails(
    shopsRef.doc(SHOP_ID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Shadow/ghost field & @DocumentId 'id' injection fails
  await assertFails(
    shopsRef.doc("shop_002").set({
      id: "shop_002",
      userId: ALICE_UID,
      name: "Ghost Field Shop",
      ownerName: "Karim",
      category: "Grocery",
      currencyCode: "BDT",
      openingCashBalance: 100,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Future timestamp fails
  await assertFails(
    shopsRef.doc("shop_003").set({
      userId: ALICE_UID,
      name: "Future Shop",
      ownerName: "Karim",
      category: "Grocery",
      currencyCode: "BDT",
      openingCashBalance: 100,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Products, Customers, Suppliers: valid Kotlin payloads & updates succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userDoc = aliceDb.collection("users").doc(ALICE_UID);
  const ts = pastDate(8000);

  // Product
  const prodRef = userDoc.collection("products").doc("prod_01");
  await assertSucceeds(
    prodRef.set({
      userId: ALICE_UID,
      shopId: SHOP_ID,
      name: "Miniket Rice 5kg",
      sku: "RICE-5KG",
      category: "Grocery",
      unit: "Packet",
      purchasePrice: 360.0,
      sellingPrice: 410.0,
      currentStock: 25.0,
      minStockAlert: 5.0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    prodRef.update({
      currentStock: 20.0,
      purchasePrice: 365.5,
      updatedAt: pastDate(1000),
    })
  );
  // Negative stock rejected by rules
  await assertFails(
    prodRef.update({
      currentStock: -1.0,
      updatedAt: pastDate(500),
    })
  );

  // Customer
  const custRef = userDoc.collection("customers").doc("cust_01");
  await assertSucceeds(
    custRef.set({
      userId: ALICE_UID,
      shopId: SHOP_ID,
      name: "Md. Rahim",
      phone: "+8801812345678",
      openingBalance: 0.0,
      totalPurchase: 1200.0,
      totalPaid: 800.0,
      currentDue: 400.0,
      lastTransactionMillis: Date.now() - 5000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    custRef.update({
      totalPaid: 1000.0,
      currentDue: 200.0,
      lastTransactionMillis: Date.now() - 1000,
      updatedAt: pastDate(1000),
    })
  );

  // Supplier
  const suppRef = userDoc.collection("suppliers").doc("supp_01");
  await assertSucceeds(
    suppRef.set({
      userId: ALICE_UID,
      shopId: SHOP_ID,
      name: "Padma Distributors",
      openingBalance: 0.0,
      totalPurchase: 15000.0,
      totalPaid: 10000.0,
      currentPayable: 5000.0,
      lastTransactionMillis: Date.now() - 5000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(userDoc.collection("products").get());
  await assertSucceeds(userDoc.collection("customers").get());
  await assertSucceeds(userDoc.collection("suppliers").get());
});

test("Sales & Purchases: terminal state lock and audit-trail delete denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userDoc = aliceDb.collection("users").doc(ALICE_UID);
  const ts = pastDate(8000);

  const saleRef = userDoc.collection("sales").doc("sale_01");
  await assertSucceeds(
    saleRef.set({
      userId: ALICE_UID,
      shopId: SHOP_ID,
      transactionNumber: "SL-1001",
      customerId: "cust_01",
      customerName: "Md. Rahim",
      subtotal: 820.0,
      discount: 20.0,
      additionalCharge: 0.0,
      totalAmount: 800.0,
      totalCogs: 720.0,
      paidAmount: 500.0,
      dueAmount: 300.0,
      paymentMethod: "CASH",
      paymentAccount: "CASH",
      status: "COMPLETED",
      itemsSummary: "Miniket Rice 5kg x2",
      itemCount: 2,
      transactionDateMillis: Date.now() - 5000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid reversal: COMPLETED -> CANCELLED
  await assertSucceeds(
    saleRef.update({
      status: "CANCELLED",
      note: "Customer returned items",
      updatedAt: pastDate(1000),
    })
  );

  // Terminal state lock: CANCELLED -> COMPLETED must fail!
  await assertFails(
    saleRef.update({
      status: "COMPLETED",
      updatedAt: pastDate(500),
    })
  );

  // Direct deletion of confirmed/cancelled sale must fail (audit trail)
  await assertFails(saleRef.delete());

  // Purchase + return lock
  const purRef = userDoc.collection("purchases").doc("pur_01");
  await assertSucceeds(
    purRef.set({
      userId: ALICE_UID,
      shopId: SHOP_ID,
      transactionNumber: "PR-1001",
      supplierId: "supp_01",
      supplierName: "Padma Distributors",
      totalAmount: 3600.0,
      paidAmount: 2000.0,
      dueAmount: 1600.0,
      paymentMethod: "BANK",
      paymentAccount: "BANK",
      status: "COMPLETED",
      itemsSummary: "Miniket Rice 5kg x10",
      itemCount: 10,
      transactionDateMillis: Date.now() - 5000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    purRef.update({
      status: "RETURNED",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    purRef.update({
      status: "COMPLETED",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(purRef.delete());
});

test("Expenses, Payments, StockMovements, CashTransactions: strict validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userDoc = aliceDb.collection("users").doc(ALICE_UID);
  const ts = pastDate(5000);

  await assertSucceeds(
    userDoc.collection("expenses").doc("exp_01").set({
      userId: ALICE_UID,
      shopId: SHOP_ID,
      transactionNumber: "EX-1001",
      category: "Electricity Bill",
      title: "November DESCO Bill",
      amount: 1850.0,
      paymentAccount: "MOBILE",
      transactionDateMillis: Date.now() - 4000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    userDoc.collection("payments").doc("pay_01").set({
      userId: ALICE_UID,
      shopId: SHOP_ID,
      transactionNumber: "PM-1001",
      partyType: "CUSTOMER",
      partyId: "cust_01",
      partyName: "Md. Rahim",
      direction: "RECEIVE",
      amount: 300.0,
      paymentAccount: "CASH",
      transactionDateMillis: Date.now() - 3000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    userDoc.collection("stock_movements").doc("sm_01").set({
      userId: ALICE_UID,
      shopId: SHOP_ID,
      productId: "prod_01",
      productName: "Miniket Rice 5kg",
      movementType: "SALE",
      quantityDelta: -2.0,
      unitCost: 360.0,
      resultingStock: 23.0,
      reason: "Sale SL-1001",
      referenceId: "sale_01",
      createdAtMillis: Date.now() - 3000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    userDoc.collection("cash_transactions").doc("ct_01").set({
      userId: ALICE_UID,
      shopId: SHOP_ID,
      accountType: "CASH",
      direction: "IN",
      category: "SALE",
      amount: 500.0,
      description: "Cash received for SL-1001",
      referenceId: "sale_01",
      transactionDateMillis: Date.now() - 3000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Immutable ledger entries cannot be mutated
  await assertFails(
    userDoc.collection("cash_transactions").doc("ct_01").update({
      amount: 9999.0,
      updatedAt: pastDate(500),
    })
  );
});
