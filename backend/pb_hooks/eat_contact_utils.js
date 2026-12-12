const CODE_PATTERN = /^[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{12}$/;

function normalizeCode(value) {
  return typeof value === "string" ? value.trim().toUpperCase() : "";
}
function validCode(value) {
  return CODE_PATTERN.test(normalizeCode(value));
}
function pairKey(a, b) {
  return [a, b].sort().join(":");
}
function error(e, status, message) {
  return e.json(status, { status, message, data: {} });
}
function publicUser(user) {
  return { userId: user.id, publicCode: user.getString("publicCode"), nickname: user.getString("name") };
}
function findByPublicCode(app, code) {
  try {
    return app.findFirstRecordByData("users", "publicCode", normalizeCode(code));
  } catch (_) {
    return null;
  }
}
function findByPair(app, a, b) {
  try {
    return app.findFirstRecordByFilter("contacts", "pairKey = {:pairKey}", { pairKey: pairKey(a, b) });
  } catch (_) {
    return null;
  }
}
function serializeContact(app, contact, viewerId) {
  const incoming = contact.getString("addresseeId") === viewerId;
  const otherId = incoming ? contact.getString("requesterId") : contact.getString("addresseeId");
  try {
    const other = app.findRecordById("users", otherId);
    return {
      id: contact.id,
      userId: otherId,
      publicCode: other.getString("publicCode"),
      nickname: other.getString("name"),
      status: contact.getString("status"),
      direction: contact.getString("status") === "ACCEPTED" ? "CONTACT" : (incoming ? "INCOMING" : "OUTGOING"),
    };
  } catch (_) {
    return null;
  }
}
function areContacts(app, a, b) {
  const record = findByPair(app, a, b);
  return Boolean(record && record.getString("status") === "ACCEPTED");
}

module.exports = { normalizeCode, validCode, pairKey, error, publicUser, findByPublicCode, findByPair, serializeContact, areContacts };
