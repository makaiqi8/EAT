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
  return {
    id: order.id,
    kitchenId: order.getString("kitchenId"),
    ownerId: order.getString("ownerId"),
    pickupCode: order.getInt("pickupCode"),
    status: order.getString("status"),
    created: order.getString("created"),
    batches: serializedBatches,
  };
}

function validClientOpId(value) {
  return typeof value === "string" && /^[A-Za-z0-9_-]{8,80}$/.test(value);
}

module.exports = { notFound, badRequest, conflict, role, isManager, serializeOrder, validClientOpId };
