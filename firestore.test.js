const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_EMAIL = "krishbaraiya0011@gmail.com";
const ADMIN_UID = "admin_kb_001";
const ALICE_UID = "alice_customer_1";
const BOB_UID = "bob_customer_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext(verified = true) {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: verified,
  });
}

function makeProduct(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    title: "Bandhani Cotton Kurti",
    description: "Soft breathable Gujarati print kurti for daily and festive wear.",
    category: "Kurtis",
    price: 499,
    mrp: 999,
    imageUrl: "preset:kurti",
    sizes: ["S", "M", "L", "XL"],
    stockCount: 25,
    rating: 4.5,
    active: true,
    freeDelivery: true,
    createdBy: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function makeOrder(userId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    orderCode: "KBM-4821",
    userId,
    userEmail: "alice@example.com",
    customerName: "Priya Patel",
    customerPhone: "9876543210",
    deliveryAddress: "12 CG Road, Navrangpura, Ahmedabad",
    pincode: "380009",
    itemsSummary: "1x Bandhani Cotton Kurti (M) - ₹499",
    items: [
      {
        productId: "prod_1",
        title: "Bandhani Cotton Kurti",
        size: "M",
        qty: 1,
        unitPrice: 499,
      },
    ],
    subtotal: 499,
    deliveryCharge: 0,
    totalAmount: 499,
    paymentMethod: "COD",
    status: "PLACED",
    note: "Call before delivery",
    whatsappSent: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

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

test("Unauthenticated users cannot read or write store data", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("products").where("active", "==", true).get());
  await assertFails(db.collection("store_config").doc("main").get());
  await assertFails(db.collection("orders").doc("order_1").set(makeOrder(ALICE_UID)));
});

test("Admin email spoofing with unverified email is rejected", async () => {
  const spoofDb = adminContext(false).firestore();
  await assertFails(spoofDb.collection("products").doc("prod_1").set(makeProduct()));
  await assertFails(
    spoofDb.collection("store_config").doc("main").set({
      storeName: "Fake Mart",
      whatsappNumber: "8238545206",
      countryCode: "91",
      tagline: "Test",
      announcement: "",
      deliveryCharge: 0,
      freeDeliveryAbove: 499,
      codEnabled: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Verified admin can CRUD products and manage store_config", async () => {
  const db = adminContext(true).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    db.collection("store_config").doc("main").set({
      storeName: "KB Mart",
      whatsappNumber: "8238545206",
      countryCode: "91",
      tagline: "Direct WhatsApp Store",
      announcement: "Free Delivery on orders above ₹499",
      deliveryCharge: 49,
      freeDeliveryAbove: 499,
      codEnabled: true,
      updatedAt: created,
    })
  );

  await assertSucceeds(db.collection("products").doc("prod_1").set(makeProduct({ createdAt: created, updatedAt: created })));

  // Reject ghost field & @DocumentId 'id'
  await assertFails(db.collection("products").doc("prod_2").set(makeProduct({ id: "prod_2" })));
  // Reject future timestamp
  await assertFails(db.collection("products").doc("prod_3").set(makeProduct({ createdAt: new Date(Date.now() + 60000) })));

  // Partial update preserving createdBy & createdAt
  await assertSucceeds(
    db.collection("products").doc("prod_1").update({
      price: 449,
      active: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject createdAt mutation
  await assertFails(
    db.collection("products").doc("prod_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin can list all products including inactive
  await assertSucceeds(db.collection("products").get());
  await assertSucceeds(db.collection("products").doc("prod_1").delete());
});

test("Customers can browse active products only and cannot modify catalog", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const root = ctx.firestore();
    await root.collection("products").doc("active_p").set(makeProduct({ active: true }));
    await root.collection("products").doc("hidden_p").set(makeProduct({ active: false }));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("products").where("active", "==", true).get());
  await assertFails(aliceDb.collection("products").get());
  await assertFails(aliceDb.collection("products").doc("hidden_p").get());
  await assertFails(aliceDb.collection("products").doc("new_p").set(makeProduct({ createdBy: ALICE_UID })));
  await assertFails(aliceDb.collection("products").doc("active_p").update({ price: 1, updatedAt: new Date(Date.now() - 1000) }));
});

test("Orders: customer creates own, updates whatsappSent or cancels PLACED; admin updates status; cross-user blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const admDb = adminContext(true).firestore();

  await assertSucceeds(aliceDb.collection("orders").doc("ord_1").set(makeOrder(ALICE_UID)));

  // Reject forged userId or pre-confirmed status
  await assertFails(aliceDb.collection("orders").doc("ord_2").set(makeOrder(BOB_UID)));
  await assertFails(aliceDb.collection("orders").doc("ord_3").set(makeOrder(ALICE_UID, { status: "CONFIRMED" })));
  // Reject tampered totalAmount
  await assertFails(aliceDb.collection("orders").doc("ord_4").set(makeOrder(ALICE_UID, { totalAmount: 1 })));

  // Customer marks whatsappSent
  await assertSucceeds(
    aliceDb.collection("orders").doc("ord_1").update({
      whatsappSent: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Customer cannot self-approve to SHIPPED
  await assertFails(
    aliceDb.collection("orders").doc("ord_1").update({
      status: "SHIPPED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Customer filtered list succeeds; unfiltered list fails
  await assertSucceeds(aliceDb.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("orders").get());

  // Bob cannot read or mutate Alice's order
  await assertFails(bobDb.collection("orders").doc("ord_1").get());
  await assertFails(bobDb.collection("orders").doc("ord_1").update({ status: "CANCELLED", updatedAt: new Date(Date.now() - 1000) }));

  // Admin can list all orders and update status
  await assertSucceeds(admDb.collection("orders").get());
  await assertSucceeds(
    admDb.collection("orders").doc("ord_1").update({
      status: "CONFIRMED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Once CONFIRMED, customer cannot cancel
  await assertFails(
    aliceDb.collection("orders").doc("ord_1").update({
      status: "CANCELLED",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("User cart, profile PII, and wishlist are strictly owner-isolated", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cart").doc("item_1").set({
      productId: "prod_1",
      title: "Bandhani Cotton Kurti",
      price: 499,
      mrp: 999,
      size: "M",
      qty: 2,
      imageUrl: "preset:kurti",
      freeDelivery: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("cart").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("cart").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("profile").doc("info").set({
      fullName: "Priya Patel",
      phone: "9876543210",
      address: "Ahmedabad",
      pincode: "380009",
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("profile").doc("info").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("wishlist").doc("prod_1").set({
      productId: "prod_1",
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("wishlist").doc("prod_1").get());
});
