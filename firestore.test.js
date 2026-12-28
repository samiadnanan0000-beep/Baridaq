const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice123456";
const BOB_UID = "bob789012";
const CHARLIE_UID = "charlie3456";
const ALICE_NUM = "482913";
const BOB_NUM = "739204";
const CONV_ID = ALICE_UID < BOB_UID ? `${ALICE_UID}_${BOB_UID}` : `${BOB_UID}_${ALICE_UID}`;

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(msAgo = 1000) {
  return new Date(Date.now() - msAgo);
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

// --- 1. Unauthenticated Denials ---
test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("virtualNumbers").doc(ALICE_NUM).get());
  await assertFails(unauth.collection("conversations").doc(CONV_ID).get());
  await assertFails(
    unauth.collection("conversations").doc(CONV_ID).collection("messages").doc("msg1").get()
  );
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Hacker",
      virtualNumber: ALICE_NUM,
      aboutText: "",
      avatarColorIndex: 0,
      createdAt: pastTime(),
      updatedAt: pastTime(),
    })
  );
});

// --- 2. User Profiles & Virtual Number Directory ---
test("User can create own profile and unique 6-digit virtual number atomically", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastTime(2000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "سارة",
      virtualNumber: ALICE_NUM,
      aboutText: "متاحة للرسائل",
      avatarColorIndex: 2,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    alice.collection("virtualNumbers").doc(ALICE_NUM).set({
      uid: ALICE_UID,
      virtualNumber: ALICE_NUM,
      displayName: "سارة",
      aboutText: "متاحة للرسائل",
      avatarColorIndex: 2,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Update allowed profile fields
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      displayName: "سارة أحمد",
      aboutText: "في العمل",
      updatedAt: pastTime(500),
    })
  );

  // Reject changing immutable virtualNumber
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      virtualNumber: "999888",
      updatedAt: pastTime(200),
    })
  );

  // Reject future timestamp
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      displayName: "مستقبل",
      updatedAt: new Date(Date.now() + 120000),
    })
  );

  // Reject listing users or virtualNumbers (anti-scraping)
  await assertFails(alice.collection("users").get());
  await assertFails(alice.collection("virtualNumbers").get());

  // Reject invalid virtual number format (not 6 digits or starts with 0)
  await assertFails(
    alice.collection("virtualNumbers").doc("012345").set({
      uid: ALICE_UID,
      virtualNumber: "012345",
      displayName: "سارة",
      aboutText: "",
      avatarColorIndex: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    alice.collection("virtualNumbers").doc("12345").set({
      uid: ALICE_UID,
      virtualNumber: "12345",
      displayName: "سارة",
      aboutText: "",
      avatarColorIndex: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Cross-user isolation on profiles and virtual number hijacking prevention", async () => {
  const now = pastTime(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "سارة",
      virtualNumber: ALICE_NUM,
      aboutText: "",
      avatarColorIndex: 1,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("virtualNumbers").doc(ALICE_NUM).set({
      uid: ALICE_UID,
      virtualNumber: ALICE_NUM,
      displayName: "سارة",
      aboutText: "",
      avatarColorIndex: 1,
      createdAt: now,
      updatedAt: now,
    });
  });

  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  // Bob can look up Alice's exact 6-digit number to start a chat
  await assertSucceeds(bob.collection("virtualNumbers").doc(ALICE_NUM).get());
  // Bob cannot read Alice's private user profile doc
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  // Bob cannot overwrite or hijack Alice's virtual number entry
  await assertFails(
    bob.collection("virtualNumbers").doc(ALICE_NUM).update({
      displayName: "محتال",
      updatedAt: pastTime(500),
    })
  );
  await assertFails(
    bob.collection("virtualNumbers").doc(ALICE_NUM).set({
      uid: BOB_UID,
      virtualNumber: ALICE_NUM,
      displayName: "محتال",
      aboutText: "",
      avatarColorIndex: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
});

// --- 3. Saved Contacts ---
test("Owner can CRUD saved contacts; others are denied", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastTime(3000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("contacts").doc(BOB_NUM).set({
      virtualNumber: BOB_NUM,
      contactUid: BOB_UID,
      nickname: "أحمد",
      avatarColorIndex: 3,
      addedAt: now,
      updatedAt: now,
    })
  );

  // Listing own contacts works (even if unfiltered)
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("contacts").get());

  // Updating nickname works
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("contacts").doc(BOB_NUM).update({
      nickname: "أحمد صديقي",
      updatedAt: pastTime(500),
    })
  );

  // Cross-user read/write/delete denied
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("contacts").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("contacts").doc(BOB_NUM).delete()
  );

  // Owner can delete contact
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("contacts").doc(BOB_NUM).delete()
  );
});

// --- 4. Conversations & Messages (Batch Create, Reply, Reactions, Read Receipts) ---
test("Participants can create conversation, send reply messages, react, and mark read; outsiders denied", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastTime(5000);

  // Non-existent conversation lookup allowed only for participant UID in ID
  await assertSucceeds(alice.collection("conversations").doc(CONV_ID).get());
  await assertFails(charlie.collection("conversations").doc(CONV_ID).get());

  // Non-canonical conversationId rejected
  const wrongConvId = `${BOB_UID}_${ALICE_UID}`;
  await assertFails(
    alice.collection("conversations").doc(wrongConvId).set({
      participantUids: [ALICE_UID, BOB_UID],
      participantNumbers: { [ALICE_UID]: ALICE_NUM, [BOB_UID]: BOB_NUM },
      participantNames: { [ALICE_UID]: "سارة", [BOB_UID]: "أحمد" },
      participantColors: { [ALICE_UID]: 2, [BOB_UID]: 4 },
      lastMessageText: "مرحباً",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: now,
      unreadCounts: { [ALICE_UID]: 0, [BOB_UID]: 1 },
      createdAt: now,
      updatedAt: now,
    })
  );

  // Batch create conversation + first message
  const batch = alice.batch();
  const convRef = alice.collection("conversations").doc(CONV_ID);
  const msg1Ref = convRef.collection("messages").doc("msg1");

  batch.set(convRef, {
    participantUids: [ALICE_UID, BOB_UID],
    participantNumbers: { [ALICE_UID]: ALICE_NUM, [BOB_UID]: BOB_NUM },
    participantNames: { [ALICE_UID]: "سارة", [BOB_UID]: "أحمد" },
    participantColors: { [ALICE_UID]: 2, [BOB_UID]: 4 },
    lastMessageText: "مرحباً أحمد!",
    lastMessageSenderId: ALICE_UID,
    lastMessageAt: now,
    unreadCounts: { [ALICE_UID]: 0, [BOB_UID]: 1 },
    createdAt: now,
    updatedAt: now,
  });

  batch.set(msg1Ref, {
    senderId: ALICE_UID,
    participantUids: [ALICE_UID, BOB_UID],
    text: "مرحباً أحمد!",
    reactions: {},
    readBy: [ALICE_UID],
    createdAt: now,
  });

  await assertSucceeds(batch.commit());

  // Filtered Kotlin query alignment succeeds; unfiltered list fails
  await assertSucceeds(
    alice.collection("conversations").where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(alice.collection("conversations").get());

  await assertSucceeds(
    bob
      .collection("conversations")
      .doc(CONV_ID)
      .collection("messages")
      .where("participantUids", "array-contains", BOB_UID)
      .get()
  );
  await assertFails(
    bob.collection("conversations").doc(CONV_ID).collection("messages").get()
  );

  // Bob reacts to Alice's message with ❤️
  await assertSucceeds(
    bob.collection("conversations").doc(CONV_ID).collection("messages").doc("msg1").update({
      [`reactions.${BOB_UID}`]: "❤️",
    })
  );

  // Bob cannot tamper with Alice's reaction slot or text
  await assertFails(
    bob.collection("conversations").doc(CONV_ID).collection("messages").doc("msg1").update({
      [`reactions.${ALICE_UID}`]: "😡",
    })
  );
  await assertFails(
    bob.collection("conversations").doc(CONV_ID).collection("messages").doc("msg1").update({
      text: "تم التعديل",
    })
  );

  // Bob marks message read & clears unread count
  await assertSucceeds(
    bob.collection("conversations").doc(CONV_ID).collection("messages").doc("msg1").update({
      readBy: [ALICE_UID, BOB_UID],
    })
  );
  await assertSucceeds(
    bob.collection("conversations").doc(CONV_ID).update({
      [`unreadCounts.${BOB_UID}`]: 0,
      updatedAt: pastTime(500),
    })
  );

  // Bob sends a reply message
  await assertSucceeds(
    bob.collection("conversations").doc(CONV_ID).collection("messages").doc("msg2").set({
      senderId: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      text: "أهلاً سارة! كيف حالك؟",
      replyToMessageId: "msg1",
      replyToText: "مرحباً أحمد!",
      replyToSenderId: ALICE_UID,
      reactions: {},
      readBy: [BOB_UID],
      createdAt: pastTime(400),
    })
  );

  // Reject ghost field on message
  await assertFails(
    bob.collection("conversations").doc(CONV_ID).collection("messages").doc("msg3").set({
      senderId: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      text: "Ghost",
      isAdmin: true,
      reactions: {},
      readBy: [BOB_UID],
      createdAt: pastTime(300),
    })
  );

  // Outsider Charlie denied everywhere
  await assertFails(charlie.collection("conversations").doc(CONV_ID).get());
  await assertFails(
    charlie
      .collection("conversations")
      .doc(CONV_ID)
      .collection("messages")
      .where("participantUids", "array-contains", CHARLIE_UID)
      .get()
  );
  await assertFails(
    charlie.collection("conversations").doc(CONV_ID).collection("messages").doc("msg1").update({
      [`reactions.${CHARLIE_UID}`]: "👍",
    })
  );

  // Sender can delete own message; other participant cannot
  await assertFails(
    alice.collection("conversations").doc(CONV_ID).collection("messages").doc("msg2").delete()
  );
  await assertSucceeds(
    bob.collection("conversations").doc(CONV_ID).collection("messages").doc("msg2").delete()
  );
});
