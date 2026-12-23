const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_EMAIL = "ayazbugti100@gmail.com";
const ADMIN_UID = "admin_ayaz";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

function futureDate(msAhead = 86400000) {
  return new Date(Date.now() + msAhead);
}

test("Unauthenticated users denied everywhere", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("config").doc("app_banner").get());
  await assertFails(db.collection("announcements").get());
  await assertFails(db.collection("usernames").doc("alice").get());
});

test("Atomic username reservation prevents hijacking & enforces format", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertFails(aliceDb.collection("usernames").doc("ab").set({ uid: ALICE_UID, createdAt: now }));
  await assertFails(aliceDb.collection("usernames").doc("Alice").set({ uid: ALICE_UID, createdAt: now }));
  await assertFails(aliceDb.collection("usernames").doc(".alice").set({ uid: ALICE_UID, createdAt: now }));
  await assertFails(aliceDb.collection("usernames").doc("ali..ce").set({ uid: ALICE_UID, createdAt: now }));
  await assertSucceeds(aliceDb.collection("usernames").doc("alice.01").set({ uid: ALICE_UID, createdAt: now }));
  await assertSucceeds(aliceDb.collection("usernames").doc("alice_01").set({ uid: ALICE_UID, createdAt: now }));
  // Updating own username reservation succeeds; Bob cannot overwrite or read-fail on invalid format
  await assertSucceeds(aliceDb.collection("usernames").doc("alice_01").set({ uid: ALICE_UID, createdAt: pastDate(500) }));
  await assertSucceeds(bobDb.collection("usernames").doc("nonexistent_user").get());
  await assertFails(bobDb.collection("usernames").doc("alice_01").set({ uid: BOB_UID, createdAt: now }));
  await assertFails(bobDb.collection("usernames").doc("alice_01").delete());
  await assertSucceeds(aliceDb.collection("usernames").doc("alice_01").delete());
  // Deleting already-missing username doc does not crash rules
  await assertSucceeds(aliceDb.collection("usernames").doc("already_gone").delete());
});

test("Legacy user doc missing role/isBanned/createdAt can update username & create chat without escalation", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice Legacy",
      username: "alice_old",
      usernameLower: "alice_old",
      email: "alice@example.com",
      profileVersion: 1,
      updatedAt: pastDate(5000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate();

  // Cannot backfill role to ADMIN
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      username: "alice_new",
      usernameLower: "alice_new",
      role: "ADMIN",
      isBanned: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid backfill of USER + isBanned=false + createdAt succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      username: "alice_new",
      usernameLower: "alice_new",
      role: "USER",
      isBanned: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Creating a chat works even before or after backfill
  await assertSucceeds(
    aliceDb.collection("chats").doc(`${ALICE_UID}__${BOB_UID}`).set({
      participantIds: [ALICE_UID, BOB_UID],
      lastMessageText: "",
      lastMessageSenderId: ALICE_UID,
      unreadCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Querying empty messages subcollection immediately after chat creation must succeed
  await assertSucceeds(
    aliceDb
      .collection("chats")
      .doc(`${ALICE_UID}__${BOB_UID}`)
      .collection("messages")
      .where("participantIds", "array-contains", ALICE_UID)
      .get()
  );

  // Legacy user doc with null/empty uid, role, isBanned, createdAt can update username cleanly
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(BOB_UID).set({
      uid: "",
      displayName: "Bob NullLegacy",
      username: "bob_old",
      usernameLower: "bob_old",
      email: "bob@example.com",
      role: null,
      isBanned: null,
      createdAt: null,
      profileVersion: 1,
      updatedAt: pastDate(5000),
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).update({
      uid: BOB_UID,
      username: "bob_new",
      usernameLower: "bob_new",
      role: "USER",
      isBanned: false,
      createdAt: now,
      profileVersion: 2,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      role: "ADMIN",
      updatedAt: pastDate(100),
    })
  );
});

test("Users cannot self-unban or escalate role; sole verified admin can ban", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const fakeAdminDb = testEnv.authenticatedContext("fake", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      username: "alice_01",
      usernameLower: "alice_01",
      email: "alice@example.com",
      bio: "",
      avatarUrl: "",
      avatarMediaPath: "",
      avatarMediaVersion: 0,
      profileVersion: 1,
      role: "USER",
      isBanned: false,
      online: true,
      darkModeEnabled: true,
      notificationsEnabled: true,
      readReceiptsEnabled: true,
      lastSeen: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice cannot self-escalate role, self-ban, or self-verify
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ role: "ADMIN", updatedAt: pastDate(500) }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ isBanned: true, updatedAt: pastDate(500) }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ verified: true, updatedAt: pastDate(500) }));

  // Unverified spoofed admin cannot ban or verify
  await assertFails(fakeAdminDb.collection("users").doc(ALICE_UID).update({ isBanned: true, updatedAt: pastDate(500) }));
  await assertFails(fakeAdminDb.collection("users").doc(ALICE_UID).update({ verified: true, updatedAt: pastDate(500) }));

  // Alice can update valid privacy settings; invalid visibility or negative maxRejected
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      showOnlineStatus: false,
      profileVisibility: "selected",
      profileMaxAllowed: 5,
      profileAllowedUids: [BOB_UID],
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      profileVisibility: "public_all",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      profileMaxAllowed: -1,
      updatedAt: pastDate(500),
    })
  );

  // Verified sole admin can verify and ban Alice
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).update({ verified: true, updatedAt: pastDate(500) }));
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).update({ verified: false, updatedAt: pastDate(500) }));
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).update({ isBanned: true, updatedAt: pastDate(500) }));

  // Alice is now blocked from creating chats/stories and cannot self-unban
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ isBanned: false, updatedAt: pastDate(100) }));
  await assertFails(
    aliceDb.collection("stories").doc("s1").set({
      authorId: ALICE_UID,
      storyType: "TEXT",
      text: "Blocked!",
      gradientIndex: 0,
      createdAt: pastDate(100),
      expiresAt: futureDate(),
    })
  );
});

test("Chat participants only; messages dedup & media size caps enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext("eve_999").firestore();
  const now = pastDate();

  // Checking a brand-new (non-existent) chat before creation must succeed
  await assertSucceeds(aliceDb.collection("chats").doc("alice_123__bob_456").get());

  await assertSucceeds(
    aliceDb.collection("chats").doc("c1").set({
      participantIds: [ALICE_UID, BOB_UID],
      lastMessageText: "",
      lastMessageSenderId: ALICE_UID,
      lastMessageStatus: "sent",
      unreadCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("chats").where("participantIds", "array-contains", ALICE_UID).get());
  await assertFails(outsiderDb.collection("chats").doc("c1").get());

  await assertSucceeds(
    aliceDb.collection("chats").doc("c1").collection("messages").doc("m1").set({
      chatId: "c1",
      senderId: ALICE_UID,
      participantIds: [ALICE_UID, BOB_UID],
      text: "Hello Bob!",
      clientTempId: "tmp_1",
      status: "sent",
      createdAt: now,
    })
  );

  // Delivery receipt (double grey check) & Read receipt (double blue check)
  await assertSucceeds(
    bobDb.collection("chats").doc("c1").collection("messages").doc("m1").update({
      status: "delivered",
      deliveredAt: pastDate(700),
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("c1").update({
      lastMessageStatus: "delivered",
      updatedAt: pastDate(700),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc("c1").update({
      lastMessageStatus: "invalid_status",
      updatedAt: pastDate(600),
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("c1").collection("messages").doc("m1").update({
      status: "read",
      readAt: pastDate(500),
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("c1").update({
      lastMessageStatus: "read",
      unreadCount: 0,
      unreadBy: "",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    outsiderDb.collection("chats").doc("c1").collection("messages").doc("m1").update({
      status: "read",
      readAt: pastDate(400),
    })
  );

  // Star, pin, and translation allowed for participants; text edit restricted to sender
  await assertSucceeds(
    bobDb.collection("chats").doc("c1").collection("messages").doc("m1").update({
      starred: true,
      pinned: true,
      translation: "Urdu: ہیلو باب",
    })
  );
  await assertFails(
    bobDb.collection("chats").doc("c1").collection("messages").doc("m1").update({
      text: "Bob hacked Alice message",
      edited: true,
      editedAt: pastDate(300),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc("c1").collection("messages").doc("m1").update({
      text: "Hello Bob (edited)",
      edited: true,
      editedAt: pastDate(300),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc("c1").collection("messages").doc("m1").update({
      deleted: true,
      text: "",
      imageUrl: "",
      mediaDocPath: "",
      messageType: "TEXT",
      translation: "",
      pinned: false,
      starred: false,
    })
  );

  // View-once message: Bob (receiver) can lock openedByReceiver=true once; cannot unlock back to false; Alice cannot spoof
  await assertSucceeds(
    aliceDb.collection("chats").doc("c1").collection("messages").doc("m_once").set({
      chatId: "c1",
      senderId: ALICE_UID,
      participantIds: [ALICE_UID, BOB_UID],
      text: "Secret 1-seen text",
      messageType: "TEXT",
      viewOnce: true,
      openedByReceiver: false,
      clientTempId: "tmp_once",
      status: "sent",
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("chats").doc("c1").collection("messages").doc("m_once").update({
      openedByReceiver: true,
      openedAt: pastDate(400),
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("c1").collection("messages").doc("m_once").update({
      openedByReceiver: true,
      openedAt: pastDate(400),
      status: "read",
      readAt: pastDate(400),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc("c1").collection("messages").doc("m_once").update({
      openedByReceiver: false,
    })
  );

  await assertFails(outsiderDb.collection("chats").doc("c1").collection("messages").doc("m1").get());

  // Oversized media blob > 350000 chars rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("media").doc("avatar").set({
      ownerId: ALICE_UID,
      mimeType: "image/webp",
      base64Data: "A".repeat(360000),
      byteSize: 220000,
      mediaVersion: 1,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("media").doc("avatar").set({
      ownerId: ALICE_UID,
      mimeType: "image/webp",
      base64Data: "QUJDRA==",
      byteSize: 4,
      mediaVersion: 1,
      updatedAt: now,
    })
  );
});

test("Stories seen receipts & admin-only banner, announcements, and inbox", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("stories").doc("st1").set({
      authorId: ALICE_UID,
      storyType: "IMAGE",
      text: "Neon vibes",
      rotationDeg: 90,
      cropContain: true,
      audience: "CLOSE_FRIENDS",
      createdAt: now,
      expiresAt: futureDate(),
    })
  );

  // Invalid audience rejected
  await assertFails(
    aliceDb.collection("stories").doc("st_bad").set({
      authorId: ALICE_UID,
      storyType: "TEXT",
      text: "Bad",
      audience: "PUBLIC_WORLD",
      createdAt: now,
      expiresAt: futureDate(),
    })
  );

  // Bob writes own seen receipt & reactions; cannot spoof Alice's receipt
  await assertSucceeds(
    bobDb.collection("stories").doc("st1").collection("viewers").doc(BOB_UID).set({
      viewerUid: BOB_UID,
      viewedAt: pastDate(500),
      liked: true,
      followed: true,
      sticker: "🔥",
      lastReply: "Nice!",
      interactedAt: pastDate(400),
    })
  );
  await assertFails(
    bobDb.collection("stories").doc("st1").collection("viewers").doc(ALICE_UID).set({
      viewerUid: ALICE_UID,
      viewedAt: pastDate(500),
    })
  );

  // Banner & announcements locked strictly to verified sole admin
  await assertFails(
    aliceDb.collection("config").doc("app_banner").set({
      title: "Hijack",
      mediaVersion: 1,
      active: true,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("config").doc("app_banner").set({
      title: "Welcome to Neon Chat",
      subtitle: "Live update!",
      imageUrl: "",
      mediaDocPath: "config/app_banner_media",
      mediaVersion: 1,
      active: true,
      updatedBy: ADMIN_UID,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("config").doc("app_banner").get());

  // Admin inbox: users can submit, only admin can read
  await assertSucceeds(
    aliceDb.collection("admin_inbox").doc("rep1").set({
      reporterUid: ALICE_UID,
      reporterEmail: "alice@example.com",
      category: "FEEDBACK",
      subject: "Love Neon Chat",
      details: "Super fast!",
      resolved: false,
      createdAt: now,
    })
  );
  await assertFails(aliceDb.collection("admin_inbox").get());
  await assertSucceeds(adminDb.collection("admin_inbox").get());
});

test("Mutual blocking syncs across participants and blocks messages, media, and new chats either way", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext("eve_999").firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("chats").doc("c_blk").set({
      participantIds: [ALICE_UID, BOB_UID],
      lastMessageText: "",
      lastMessageSenderId: ALICE_UID,
      unreadCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  const blockId = `${ALICE_UID}__${BOB_UID}`;
  // Eve cannot spoof Alice blocking Bob
  await assertFails(
    eveDb.collection("blocks").doc(blockId).set({
      blockerUid: ALICE_UID,
      blockedUid: BOB_UID,
      participantIds: [ALICE_UID, BOB_UID],
      blocked: true,
      updatedAt: now,
    })
  );

  // Alice blocks Bob
  await assertSucceeds(
    aliceDb.collection("blocks").doc(blockId).set({
      blockerUid: ALICE_UID,
      blockedUid: BOB_UID,
      participantIds: [ALICE_UID, BOB_UID],
      blocked: true,
      updatedAt: now,
    })
  );

  // Bob can observe the block targeting him; Eve cannot
  await assertSucceeds(bobDb.collection("blocks").doc(blockId).get());
  await assertSucceeds(bobDb.collection("blocks").where("participantIds", "array-contains", BOB_UID).get());
  await assertFails(eveDb.collection("blocks").doc(blockId).get());

  // Neither Alice nor Bob can send messages or media while blocked either way
  await assertFails(
    bobDb.collection("chats").doc("c_blk").collection("messages").doc("m_blocked_bob").set({
      chatId: "c_blk",
      senderId: BOB_UID,
      participantIds: [ALICE_UID, BOB_UID],
      text: "Blocked msg",
      clientTempId: "tmp_b1",
      status: "sent",
      createdAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("chats").doc("c_blk").collection("messages").doc("m_blocked_alice").set({
      chatId: "c_blk",
      senderId: ALICE_UID,
      participantIds: [ALICE_UID, BOB_UID],
      text: "Blocked msg",
      clientTempId: "tmp_a1",
      status: "sent",
      createdAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc("c_blk").collection("media").doc("img_blocked").set({
      ownerId: BOB_UID,
      mimeType: "image/webp",
      base64Data: "QUJD",
      byteSize: 3,
      mediaVersion: 1,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc("c_blk_new").set({
      participantIds: [ALICE_UID, BOB_UID],
      lastMessageText: "",
      lastMessageSenderId: BOB_UID,
      unreadCount: 0,
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Bob cannot delete Alice's block; Alice unblocks Bob -> messaging resumes
  await assertFails(bobDb.collection("blocks").doc(blockId).delete());
  await assertSucceeds(aliceDb.collection("blocks").doc(blockId).delete());

  await assertSucceeds(
    bobDb.collection("chats").doc("c_blk").collection("messages").doc("m_unblocked").set({
      chatId: "c_blk",
      senderId: BOB_UID,
      participantIds: [ALICE_UID, BOB_UID],
      text: "Back in chat!",
      clientTempId: "tmp_ok1",
      status: "sent",
      createdAt: pastDate(200),
    })
  );
});

test("profileCompleted persistence and admin-only banReason rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      username: "alice_ok",
      usernameLower: "alice_ok",
      email: "alice@example.com",
      isBanned: false,
      profileCompleted: true,
      profileVersion: 1,
      role: "USER",
      createdAt: pastDate(2000),
      updatedAt: pastDate(1000),
    })
  );

  // Alice cannot set her own banReason or unban/ban herself
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      banReason: "fake",
      updatedAt: pastDate(500),
    })
  );

  // Admin can ban with banReason
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      isBanned: true,
      banReason: "Policy violation",
      updatedAt: pastDate(500),
    })
  );

  // Alice cannot clear her banReason or isBanned
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isBanned: false,
      banReason: "",
      updatedAt: pastDate(200),
    })
  );

  // Admin can unban and clear banReason
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      isBanned: false,
      banReason: "",
      updatedAt: pastDate(100),
    })
  );
});

test("Group chats route messages, photos, and voice strictly to group members and enforce permissions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieUid = "charlie_789";
  const charlieDb = testEnv.authenticatedContext(charlieUid).firestore();
  const outsiderDb = testEnv.authenticatedContext("eve_999").firestore();
  const now = pastDate();
  const groupMembers = [ALICE_UID, BOB_UID, charlieUid];

  // Alice creates a 3-member group chat with disappearing messages & permissions
  await assertSucceeds(
    aliceDb.collection("chats").doc("grp_1").set({
      participantIds: groupMembers,
      threadType: "GROUP",
      groupName: "Weekend Squad",
      groupAvatarUrl: "",
      groupAvatarMediaPath: "",
      groupAvatarMediaVersion: 0,
      adminIds: [ALICE_UID],
      createdBy: ALICE_UID,
      disappearingSeconds: 86400,
      allowMembersEditInfo: true,
      allowMembersSendMessages: true,
      allowMembersAddMembers: true,
      unreadUids: [],
      lastMessageText: "",
      lastMessageSenderId: ALICE_UID,
      lastMessageStatus: "",
      typingUid: "",
      unreadBy: "",
      unreadCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Synced group avatar media creation & chat update succeed for members, fail for outsiders
  await assertSucceeds(
    aliceDb.collection("chats").doc("grp_1").collection("media").doc("grp_avatar_v1").set({
      ownerId: ALICE_UID,
      mimeType: "image/webp",
      base64Data: "QUJDRA==",
      byteSize: 4,
      mediaVersion: 1,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc("grp_1").update({
      groupAvatarMediaPath: "chats/grp_1/media/grp_avatar_v1",
      groupAvatarMediaVersion: 1,
      updatedAt: pastDate(900),
    })
  );
  await assertFails(outsiderDb.collection("chats").doc("grp_1").collection("media").doc("grp_avatar_v1").get());
  await assertSucceeds(charlieDb.collection("chats").doc("grp_1").collection("media").doc("grp_avatar_v1").get());

  // Group text/voice/photo message must include exact group participantIds
  await assertSucceeds(
    bobDb.collection("chats").doc("grp_1").collection("messages").doc("gm_1").set({
      chatId: "grp_1",
      senderId: BOB_UID,
      senderName: "Bob",
      participantIds: groupMembers,
      text: "Hey squad!",
      messageType: "TEXT",
      clientTempId: "tmp_gm_1",
      status: "sent",
      expiresAt: futureDate(),
      createdAt: now,
    })
  );

  // Spoofing subset of members or outsider reading group message is denied
  await assertFails(
    bobDb.collection("chats").doc("grp_1").collection("messages").doc("gm_bad").set({
      chatId: "grp_1",
      senderId: BOB_UID,
      participantIds: [ALICE_UID, BOB_UID],
      text: "Leaked partial",
      clientTempId: "tmp_gm_bad",
      status: "sent",
      createdAt: now,
    })
  );
  await assertFails(outsiderDb.collection("chats").doc("grp_1").get());
  await assertFails(outsiderDb.collection("chats").doc("grp_1").collection("messages").doc("gm_1").get());

  // Admin can restrict sending to admins only; non-admin Bob is then blocked from sending messages
  await assertFails(
    bobDb.collection("chats").doc("grp_1").update({
      allowMembersSendMessages: false,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc("grp_1").update({
      allowMembersSendMessages: false,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc("grp_1").collection("messages").doc("gm_2").set({
      chatId: "grp_1",
      senderId: BOB_UID,
      participantIds: groupMembers,
      text: "Should fail for non-admin",
      clientTempId: "tmp_gm_2",
      status: "sent",
      createdAt: pastDate(400),
    })
  );
  // Admin Alice can still send when admin-only send is active
  await assertSucceeds(
    aliceDb.collection("chats").doc("grp_1").collection("messages").doc("gm_3").set({
      chatId: "grp_1",
      senderId: ALICE_UID,
      participantIds: groupMembers,
      text: "Admin announcement",
      clientTempId: "tmp_gm_3",
      status: "sent",
      createdAt: pastDate(300),
    })
  );

  // Add member dave_111 -> succeeds for Alice; non-member eve_999 still blocked
  const daveUid = "dave_111";
  await assertSucceeds(
    aliceDb.collection("chats").doc("grp_1").update({
      participantIds: [...groupMembers, daveUid],
      updatedAt: pastDate(200),
    })
  );
  await assertFails(outsiderDb.collection("chats").doc("grp_1").get());

  // Charlie leaves the group voluntarily
  await assertSucceeds(
    charlieDb.collection("chats").doc("grp_1").update({
      participantIds: [ALICE_UID, BOB_UID, daveUid],
      adminIds: [ALICE_UID],
      updatedAt: pastDate(100),
    })
  );
});



