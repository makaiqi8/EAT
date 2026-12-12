const PUBLIC_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
const RECOVERY_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";

function error(message) {
  return { status: 400, message, data: {} };
}

function normalizePhone(value) {
  if (typeof value !== "string") {
    return "";
  }

  let normalized = value.trim().replace(/[\s()\-]/g, "");
  if (normalized.startsWith("+86")) {
    normalized = normalized.slice(3);
  } else if (normalized.startsWith("0086")) {
    normalized = normalized.slice(4);
  }
  if (normalized.startsWith("+")) {
    normalized = normalized.slice(1);
  }

  return /^[0-9]{5,15}$/.test(normalized) ? normalized : "";
}

function findByData(app, collection, key, value) {
  try {
    return app.findFirstRecordByData(collection, key, value);
  } catch (_) {
    return null;
  }
}

function newPublicCode(app) {
  for (let attempt = 0; attempt < 12; attempt++) {
    const code = $security.randomStringWithAlphabet(12, PUBLIC_ALPHABET);
    if (!findByData(app, "users", "publicCode", code)) {
      return code;
    }
  }
  throw new Error("public code collision budget exhausted");
}

function createRecovery(app, userId) {
  const code = $security.randomStringWithAlphabet(32, RECOVERY_ALPHABET);
  const expiresAt = new DateTime().addDate(0, 0, 30);
  const collection = app.findCollectionByNameOrId("recovery_codes");
  const record = new Record(collection);
  record.set("userId", userId);
  record.set("codeHash", $security.sha256(code));
  record.set("expiresAt", expiresAt.string());
  record.set("usedAt", "");
  app.save(record);
  return { code, record };
}

function validRecovery(record, now) {
  return record
    && !record.getString("usedAt")
    && record.getDateTime("expiresAt").after(now);
}

module.exports = {
  error,
  normalizePhone,
  findByData,
  newPublicCode,
  createRecovery,
  validRecovery,
};


function kitchenRole(app, userId, kitchenId) {
  try {
    const kitchen = app.findRecordById("kitchens", kitchenId);
    if (kitchen.getString("ownerId") === userId) {
      return "OWNER";
    }
  } catch (_) {
    return null;
  }

  try {
    const membership = app.findFirstRecordByFilter(
      "kitchen_members",
      "kitchenId = {:kitchenId} && userId = {:userId}",
      { kitchenId, userId },
    );
    return membership.getString("role") || null;
  } catch (_) {
    return null;
  }
}

module.exports.kitchenRole = kitchenRole;
