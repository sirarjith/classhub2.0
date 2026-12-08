const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_EMAIL = "sir.arjith1@gmail.com";
const ADMIN_UID = "admin_uid_1";
const STUDENT_A_UID = "student_a_1";
const STUDENT_B_UID = "student_b_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function studentAContext() {
  return testEnv.authenticatedContext(STUDENT_A_UID, {
    email: "student.a@college.edu",
    email_verified: true,
  });
}

function studentBContext() {
  return testEnv.authenticatedContext(STUDENT_B_UID, {
    email: "student.b@college.edu",
    email_verified: true,
  });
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

test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("colleges").get());
  await assertFails(unauthDb.collection("colleges").doc("NIT101").get());
  await assertFails(unauthDb.collection("students").doc(STUDENT_A_UID).get());
});

test("Admin: can create college & subject, student cannot", async () => {
  const now = new Date(Date.now() - 1000);
  const adminDb = adminContext().firestore();
  const studentDb = studentAContext().firestore();

  await assertFails(
    studentDb.collection("colleges").doc("NIT101").set({
      code: "NIT101",
      name: "National Tech",
      active: true,
      createdByUid: STUDENT_A_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("colleges").doc("NIT101").set({
      code: "NIT101",
      name: "National Tech",
      active: true,
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb
      .collection("colleges")
      .doc("NIT101")
      .collection("subjects")
      .doc("sub_ds")
      .set({
        collegeCode: "NIT101",
        name: "Data Structures",
        normalizedName: "data structures",
        createdByUid: ADMIN_UID,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Student can list subjects for their college with aligned query
  await assertSucceeds(
    studentDb
      .collection("colleges")
      .doc("NIT101")
      .collection("subjects")
      .where("collegeCode", "==", "NIT101")
      .get()
  );

  // Unverified spoofed email cannot act as admin
  const spoofDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
  await assertFails(
    spoofDb.collection("colleges").doc("FAKE01").set({
      code: "FAKE01",
      name: "Fake College",
      active: true,
      createdByUid: "spoof_uid",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Students: PII isolation, valid upload, no self-approval, cannot delete approved note", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("colleges").doc("NIT101").set({
      code: "NIT101",
      name: "National Tech",
      active: true,
      createdByUid: ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    });
    await db
      .collection("colleges")
      .doc("NIT101")
      .collection("subjects")
      .doc("sub_ds")
      .set({
        collegeCode: "NIT101",
        name: "Data Structures",
        normalizedName: "data structures",
        createdByUid: ADMIN_UID,
        createdAt: created,
        updatedAt: created,
      });
  });

  const aDb = studentAContext().firestore();
  const bDb = studentBContext().firestore();
  const admDb = adminContext().firestore();

  // Register Student A
  await assertSucceeds(
    aDb.collection("students").doc(STUDENT_A_UID).set({
      userId: STUDENT_A_UID,
      name: "Aarav",
      normalizedName: "aarav",
      phone: "9876543210",
      email: "student.a@college.edu",
      collegeCode: "NIT101",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Student B cannot read Student A's PII
  await assertFails(bDb.collection("students").doc(STUDENT_A_UID).get());

  // Student A uploads chunk + submission + slot
  const subRef = aDb
    .collection("colleges")
    .doc("NIT101")
    .collection("submissions")
    .doc("subm_1");

  await assertSucceeds(
    subRef.collection("chunks").doc("0").set({
      userId: STUDENT_A_UID,
      chunkIndex: 0,
      dataBase64: "SGVsbG8=",
      createdAt: created,
    })
  );

  await assertSucceeds(
    subRef.set({
      userId: STUDENT_A_UID,
      studentName: "Aarav",
      collegeCode: "NIT101",
      subjectId: "sub_ds",
      subjectName: "Data Structures",
      unit: 1,
      topic: "Binary Trees",
      classDate: "2026-12-06",
      fileType: "IMAGE",
      originalFileName: "trees.jpg",
      fileSizeBytes: 1024,
      chunkCount: 1,
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aDb
      .collection("colleges")
      .doc("NIT101")
      .collection("class_slots")
      .doc("sub_ds_u1_2026-12-06")
      .set({
        collegeCode: "NIT101",
        subjectId: "sub_ds",
        unit: 1,
        classDate: "2026-12-06",
        submissionCount: 1,
        submitterUids: [STUDENT_A_UID],
        createdAt: created,
        updatedAt: created,
      })
  );

  // Student A cannot self-approve
  await assertFails(
    subRef.update({
      status: "APPROVED",
      reviewedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin approves
  await assertSucceeds(
    admDb
      .collection("colleges")
      .doc("NIT101")
      .collection("submissions")
      .doc("subm_1")
      .update({
        status: "APPROVED",
        reviewedAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Student A cannot delete approved note
  await assertFails(subRef.delete());
});

test("App Releases: admin can publish direct HTTPS APK release, rejects non-APK GitHub pages, student can read only", async () => {
  const now = new Date(Date.now() - 1000);
  const admDb = adminContext().firestore();
  const studentDb = studentAContext().firestore();
  const releaseRef = admDb.collection("app_releases").doc("current");

  // Student cannot publish
  await assertFails(
    studentDb.collection("app_releases").doc("current").set({
      latestVersionCode: 2,
      latestVersionName: "1.1",
      downloadUrl: "https://github.com/example/classhub/releases/download/v1.1/ClassHub-v1.1.apk",
      releaseNotes: "Cloud update",
      forceUpdate: false,
      updatedByUid: STUDENT_A_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin cannot publish non-HTTPS URL
  await assertFails(
    releaseRef.set({
      latestVersionCode: 2,
      latestVersionName: "1.1",
      downloadUrl: "http://insecure.example.com/app.apk",
      releaseNotes: "Cloud update",
      forceUpdate: false,
      updatedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin cannot publish github.com homepage, tag page, or blob page
  for (const badUrl of [
    "https://github.com/",
    "https://github.com/example/classhub",
    "https://github.com/example/classhub/releases/tag/v1.1",
    "https://github.com/example/classhub/blob/main/ClassHub.apk",
  ]) {
    await assertFails(
      releaseRef.set({
        latestVersionCode: 2,
        latestVersionName: "1.1",
        downloadUrl: badUrl,
        releaseNotes: "Cloud update",
        forceUpdate: false,
        updatedByUid: ADMIN_UID,
        createdAt: now,
        updatedAt: now,
      })
    );
  }

  // Admin publishes valid direct GitHub Release asset APK URL
  await assertSucceeds(
    releaseRef.set({
      latestVersionCode: 2,
      latestVersionName: "1.1",
      downloadUrl: "https://github.com/example/classhub/releases/download/v1.1/ClassHub-v1.1.apk",
      releaseNotes: "Bug fixes and faster PDF sync",
      forceUpdate: false,
      updatedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Student can read current release doc
  await assertSucceeds(studentDb.collection("app_releases").doc("current").get());
});

