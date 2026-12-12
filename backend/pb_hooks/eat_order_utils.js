function notFound(e) {
  return e.json(404, { status: 404, message: "请求的内容不存在或无权访问。", data: {} });
}

function badRequest(e, message = "请求参数无效。") {
  return e.json(400, { status: 400, message, data: {} });
}

function conflict(e, message = "订单状态发生冲突，请刷新后重试。") {
  return e.json(409, { status: 409, message, data: {} });
}

function role(app, userId, kitchenId) {
  const utils = require(__hooks + "/eat_auth_utils.js");
  return utils.kitchenRole(app, userId, kitchenId);
}

function isManager(value) {
  return value === "OWNER" || value === "ADMIN";
}

function serializeOrder(app, order) {
  const batches = app.findRecordsByFilter("order_batches", "orderId = {:orderId}", "batchNumber", 0, 0, { orderId: order.id });
  const serializedBatches = [];
  for (const batch of batches) {
    const items = app.findRecordsByFilter("order_items", "batchId = {:batchId}", "created", 0, 0, { batchId: batch.id });
    serializedBatches.push({
      id: batch.id,
      batchNumber: batch.getInt("batchNumber"),
      clientOpId: batch.getString("clientOpId"),
      created: batch.getString("created"),
      items: items.map((item) => ({
        id: item.id,
        recipeId: item.getString("recipeId"),
        titleSnapshot: item.getString("titleSnapshot"),
        specSnapshot: item.getString("specSnapshot"),
        quantity: item.getInt("quantity"),
        status: item.getString("status"),
      })),
    });
  }
  let ownerDisplayName = "";
  try { ownerDisplayName = app.findRecordById("users", order.getString("ownerId")).getString("name"); } catch (_) {}
  return {
    id: order.id,
    kitchenId: order.getString("kitchenId"),
    gatheringId: order.getString("gatheringId"),
    ownerId: order.getString("ownerId"),
    ownerDisplayName,
    pickupCode: order.getInt("pickupCode"),
    status: order.getString("status"),
    created: order.getString("created"),
    batches: serializedBatches,
  };
}

function synchronizeOrderStatus(app, orderId) {
  const batches = app.findRecordsByFilter("order_batches", "orderId = {:orderId}", "", 0, 0, { orderId });
  let activeCount = 0;
  for (const batch of batches) {
    activeCount += app.findRecordsByFilter("order_items", "batchId = {:batchId} && status = 'ACTIVE'", "", 0, 0, { batchId: batch.id }).length;
  }
  const order = app.findRecordById("orders", orderId);
  if (activeCount === 0) order.set("status", "CANCELLED");
  else if (order.getString("status") === "CANCELLED") order.set("status", "ACCEPTED");
  app.save(order);
  return order;
}

function assertRequiredRecipes(app, kitchenId, ownerId, role, inputItems) {
  if (isManager(role)) return;
  const required = app.findRecordsByFilter("recipes", "kitchenId = {:kitchenId} && status = 'PUBLISHED' && visibility != 'GATHERING' && mustOrder = true && deletedAt = ''", "", 0, 0, { kitchenId });
  if (!required.length) return;
  const included = new Set(inputItems.map((item) => item && item.recipeId).filter(Boolean));
  const orders = app.findRecordsByFilter("orders", "kitchenId = {:kitchenId} && gatheringId = '' && ownerId = {:ownerId} && deletedAt = ''", "", 0, 0, { kitchenId, ownerId });
  for (const order of orders) {
    const batches = app.findRecordsByFilter("order_batches", "orderId = {:orderId}", "", 0, 0, { orderId: order.id });
    for (const batch of batches) {
      const items = app.findRecordsByFilter("order_items", "batchId = {:batchId} && status = 'ACTIVE'", "", 0, 0, { batchId: batch.id });
      for (const item of items) included.add(item.getString("recipeId"));
    }
  }
  if (required.some((recipe) => !included.has(recipe.id))) throw new Error("required recipes");
}

function canManageOrder(app, userId, order) {
  const gatheringId = order.getString("gatheringId");
  if (!gatheringId) return isManager(role(app, userId, order.getString("kitchenId")));
  try {
    const gathering = app.findRecordById("gatherings", gatheringId);
    return gathering.getString("hostId") === userId;
  } catch (_) { return false; }
}
function assertOrderWritable(app, order) {
  const gatheringId = order.getString("gatheringId");
  if (!gatheringId) return;
  const gathering = app.findRecordById("gatherings", gatheringId);
  if (gathering.getString("status") !== "ACTIVE") throw new Error("gathering read only");
}

function validClientOpId(value) {
  return typeof value === "string" && /^[A-Za-z0-9_-]{8,80}$/.test(value);
}

module.exports = { notFound, badRequest, conflict, role, isManager, serializeOrder, validClientOpId, synchronizeOrderStatus, assertRequiredRecipes, canManageOrder, assertOrderWritable };
