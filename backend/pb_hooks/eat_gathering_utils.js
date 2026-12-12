const ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";

function error(e, status, message) {
  return e.json(status, { status, message, data: {} });
}
function findGathering(app, id) {
  try { return app.findRecordById("gatherings", id); } catch (_) { return null; }
}
function memberRecord(app, gatheringId, userId) {
  try {
    return app.findFirstRecordByFilter("gathering_members", "gatheringId = {:gatheringId} && userId = {:userId}", { gatheringId, userId });
  } catch (_) { return null; }
}
function memberRole(app, gatheringId, userId) {
  const member = memberRecord(app, gatheringId, userId);
  return member && member.getString("status") === "ACTIVE" ? member.getString("role") : null;
}
function canView(app, gathering, userId) {
  if (memberRole(app, gathering.id, userId)) return true;
  if (gathering.getString("visibility") === "PUBLIC") return true;
  if (gathering.getString("visibility") !== "CONTACTS") return false;
  const contacts = require(__hooks + "/eat_contact_utils.js");
  return contacts.areContacts(app, gathering.getString("hostId"), userId);
}
function serializeGathering(app, gathering, viewerId) {
  const active = memberRole(app, gathering.id, viewerId);
  const members = [];
  if (active) {
    const records = app.findRecordsByFilter("gathering_members", "gatheringId = {:gatheringId}", "created", 0, 0, { gatheringId: gathering.id });
    records.sort((a, b) => (a.getString("role") === "HOST" ? 0 : 1) - (b.getString("role") === "HOST" ? 0 : 1));
    for (const member of records) {
      try {
        const user = app.findRecordById("users", member.getString("userId"));
        members.push({
          userId: user.id,
          publicCode: user.getString("publicCode"),
          nickname: user.getString("name"),
          role: member.getString("role"),
          status: member.getString("status"),
        });
      } catch (_) {}
    }
  }
  return {
    id: gathering.id,
    hostId: gathering.getString("hostId"),
    kitchenId: gathering.getString("kitchenId"),
    title: gathering.getString("title"),
    visibility: gathering.getString("visibility"),
    status: gathering.getString("status"),
    inviteCode: gathering.getString("hostId") === viewerId ? gathering.getString("inviteCode") : "",
    startsAt: gathering.getString("startsAt"),
    endsAt: gathering.getString("endsAt"),
    members,
  };
}
function assertRequiredRecipes(app, gathering, userId, roleValue, inputItems) {
  if (roleValue === "HOST") return;
  const kitchenId = gathering.getString("kitchenId");
  const required = app.findRecordsByFilter("recipes", "kitchenId = {:kitchenId} && status = 'PUBLISHED' && visibility = 'GATHERING' && mustOrder = true && deletedAt = ''", "", 0, 0, { kitchenId });
  if (!required.length) return;
  const included = new Set(inputItems.map((item) => item && item.recipeId).filter(Boolean));
  const orders = app.findRecordsByFilter("orders", "gatheringId = {:gatheringId} && ownerId = {:ownerId} && deletedAt = ''", "", 0, 0, { gatheringId: gathering.id, ownerId: userId });
  for (const order of orders) {
    const batches = app.findRecordsByFilter("order_batches", "orderId = {:orderId}", "", 0, 0, { orderId: order.id });
    for (const batch of batches) {
      const items = app.findRecordsByFilter("order_items", "batchId = {:batchId} && status = 'ACTIVE'", "", 0, 0, { batchId: batch.id });
      for (const item of items) included.add(item.getString("recipeId"));
    }
  }
  if (required.some((recipe) => !included.has(recipe.id))) throw new Error("required recipes");
}

function newInviteCode(app) {
  for (let attempt = 0; attempt < 12; attempt++) {
    const code = $security.randomStringWithAlphabet(12, ALPHABET);
    try { app.findFirstRecordByData("gatherings", "inviteCode", code); } catch (_) { return code; }
  }
  throw new Error("gathering invite collision budget exhausted");
}
module.exports = { error, findGathering, memberRecord, memberRole, canView, serializeGathering, newInviteCode, assertRequiredRecipes };
