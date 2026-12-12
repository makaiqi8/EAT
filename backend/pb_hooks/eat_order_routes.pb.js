/// <reference path="../pb_data/types.d.ts" />

routerAdd("GET", "/api/eat/kitchens/{kitchenId}/categories", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_order_utils.js");
  const kitchenId = e.request.pathValue("kitchenId");
  if (!utils.role(e.app, e.auth.id, kitchenId)) return utils.notFound(e);
  const records = e.app.findRecordsByFilter("categories", "kitchenId = {:kitchenId}", "position", 0, 0, { kitchenId });
  return e.json(200, { items: records });
});

routerAdd("POST", "/api/eat/kitchens/{kitchenId}/categories", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_order_utils.js");
  const kitchenId = e.request.pathValue("kitchenId");
  if (!utils.isManager(utils.role(e.app, e.auth.id, kitchenId))) return utils.notFound(e);
  const body = e.requestInfo().body || {};
  const name = typeof body.name === "string" ? body.name.trim() : "";
  if (!name || name.length > 24) return utils.badRequest(e, "分类名称需为 1～24 字。");
  const latest = e.app.findRecordsByFilter("categories", "kitchenId = {:kitchenId}", "-position", 1, 0, { kitchenId });
  const category = new Record(e.app.findCollectionByNameOrId("categories"));
  category.set("kitchenId", kitchenId);
  category.set("name", name);
  category.set("position", latest.length ? latest[0].getInt("position") + 1 : 1);
  e.app.save(category);
  return e.json(200, category);
});

routerAdd("PATCH", "/api/eat/categories/{categoryId}", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_order_utils.js");
  let category;
  try {
    category = e.app.findRecordById("categories", e.request.pathValue("categoryId"));
  } catch (_) {
    return utils.notFound(e);
  }
  if (!utils.isManager(utils.role(e.app, e.auth.id, category.getString("kitchenId")))) return utils.notFound(e);
  const body = e.requestInfo().body || {};
  if (typeof body.name === "string") {
    const name = body.name.trim();
    if (!name || name.length > 24) return utils.badRequest(e, "分类名称需为 1～24 字。");
    category.set("name", name);
  }
  if (body.direction === "UP" || body.direction === "DOWN") {
    const position = category.getInt("position");
    const target = body.direction === "UP" ? position - 1 : position + 1;
    const kitchenId = category.getString("kitchenId");
    const neighbors = e.app.findRecordsByFilter("categories", "kitchenId = {:kitchenId} && position = {:position}", "", 1, 0, { kitchenId, position: target });
    if (!neighbors.length) return utils.badRequest(e, "分类已经在边界位置。");
    e.app.runInTransaction((txApp) => {
      const current = txApp.findRecordById("categories", category.id);
      const neighbor = txApp.findRecordById("categories", neighbors[0].id);
      current.set("position", target);
      neighbor.set("position", position);
      txApp.save(current);
      txApp.save(neighbor);
      category = current;
    });
  }
  e.app.save(category);
  return e.json(200, category);
});

routerAdd("DELETE", "/api/eat/categories/{categoryId}", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_order_utils.js");
  let category;
  try {
    category = e.app.findRecordById("categories", e.request.pathValue("categoryId"));
  } catch (_) {
    return utils.notFound(e);
  }
  const kitchenId = category.getString("kitchenId");
  if (!utils.isManager(utils.role(e.app, e.auth.id, kitchenId))) return utils.notFound(e);
  const recipes = e.app.findRecordsByFilter("recipes", "kitchenId = {:kitchenId} && category = {:category} && deletedAt = ''", "", 1, 0, { kitchenId, category: category.getString("name") });
  if (recipes.length) return utils.conflict(e, "分类仍有菜谱，请先移动内容后再删除。");
  e.app.delete(category);
  return e.json(200, { deleted: true });
});

routerAdd("GET", "/api/eat/kitchens/{kitchenId}/orders", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_order_utils.js");
  const kitchenId = e.request.pathValue("kitchenId");
  const role = utils.role(e.app, e.auth.id, kitchenId);
  if (!role) return utils.notFound(e);
  const manager = utils.isManager(role);
  const filter = manager ? "kitchenId = {:kitchenId} && gatheringId = '' && deletedAt = ''" : "kitchenId = {:kitchenId} && gatheringId = '' && ownerId = {:ownerId} && deletedAt = ''";
  const records = e.app.findRecordsByFilter("orders", filter, "-created", 0, 0, { kitchenId, ownerId: e.auth.id });
  return e.json(200, { items: records.map((order) => utils.serializeOrder(e.app, order)) });
});

routerAdd("POST", "/api/eat/kitchens/{kitchenId}/order-batches", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_order_utils.js");
  const kitchenId = e.request.pathValue("kitchenId");
  const role = utils.role(e.app, e.auth.id, kitchenId);
  if (!role) return utils.notFound(e);
  const body = e.requestInfo().body || {};
  const clientOpId = body.clientOpId;
  if (!utils.validClientOpId(clientOpId) || !Array.isArray(body.items) || !body.items.length || body.items.length > 100) {
    return utils.badRequest(e, "订单批次或幂等标识无效。");
  }
  try {
    const duplicate = e.app.findFirstRecordByFilter("order_batches", "clientOpId = {:clientOpId}", { clientOpId });
    if (duplicate) {
      if (duplicate.getString("ownerId") !== e.auth.id || duplicate.getString("kitchenId") !== kitchenId || duplicate.getString("gatheringId")) return utils.conflict(e, "幂等标识已被其他订单使用。");
      const order = e.app.findRecordById("orders", duplicate.getString("orderId"));
      return e.json(200, utils.serializeOrder(e.app, order));
    }
  } catch (_) {}

  let result;
  try {
    e.app.runInTransaction((txApp) => {
      utils.assertRequiredRecipes(txApp, kitchenId, e.auth.id, role, body.items);
      const sanitized = [];
      for (const input of body.items) {
        const quantity = Number(input.quantity);
        if (!Number.isInteger(quantity) || quantity < 1 || quantity > 9999) throw new Error("invalid quantity");
        let recipe;
        try {
          recipe = txApp.findRecordById("recipes", input.recipeId);
        } catch (_) {
          throw new Error("invalid recipe");
        }
        if (recipe.getString("kitchenId") !== kitchenId || recipe.getString("status") !== "PUBLISHED") throw new Error("invalid recipe");
        sanitized.push({
          recipeId: recipe.id,
          titleSnapshot: recipe.getString("title"),
          specSnapshot: typeof input.specSnapshot === "string" ? input.specSnapshot.trim().slice(0, 120) : "",
          quantity,
        });
      }

      let order;
      const existing = txApp.findRecordsByFilter("orders", "kitchenId = {:kitchenId} && gatheringId = '' && ownerId = {:ownerId} && deletedAt = ''", "-created", 1, 0, { kitchenId, ownerId: e.auth.id });
      if (existing.length) {
        order = existing[0];
        if (order.getString("status") === "CANCELLED") throw new Error("cancelled order");
        if (order.getString("status") === "COMPLETED") {
          order.set("status", "ACCEPTED");
          txApp.save(order);
        }
      } else {
        const latest = txApp.findRecordsByFilter("orders", "kitchenId = {:kitchenId} && gatheringId = ''", "-pickupCode", 1, 0, { kitchenId });
        order = new Record(txApp.findCollectionByNameOrId("orders"));
        order.set("kitchenId", kitchenId);
        order.set("gatheringId", "");
        order.set("ownerId", e.auth.id);
        order.set("pickupCode", latest.length ? latest[0].getInt("pickupCode") + 1 : 1000);
        order.set("status", "PENDING");
        txApp.save(order);
      }

      const previous = txApp.findRecordsByFilter("order_batches", "orderId = {:orderId}", "", 0, 0, { orderId: order.id });
      const batch = new Record(txApp.findCollectionByNameOrId("order_batches"));
      batch.set("orderId", order.id);
      batch.set("kitchenId", kitchenId);
      batch.set("gatheringId", "");
      batch.set("ownerId", e.auth.id);
      batch.set("clientOpId", clientOpId);
      batch.set("batchNumber", previous.length + 1);
      txApp.save(batch);
      for (const item of sanitized) {
        const record = new Record(txApp.findCollectionByNameOrId("order_items"));
        record.set("batchId", batch.id);
        record.set("recipeId", item.recipeId);
        record.set("titleSnapshot", item.titleSnapshot);
        record.set("specSnapshot", item.specSnapshot);
        record.set("quantity", item.quantity);
        record.set("status", "ACTIVE");
        txApp.save(record);
      }
      result = utils.serializeOrder(txApp, order);
    });
  } catch (error) {
    try {
      const duplicate = e.app.findFirstRecordByFilter("order_batches", "clientOpId = {:clientOpId}", { clientOpId });
      if (duplicate && duplicate.getString("ownerId") === e.auth.id && duplicate.getString("kitchenId") === kitchenId) {
        const order = e.app.findRecordById("orders", duplicate.getString("orderId"));
        return e.json(200, utils.serializeOrder(e.app, order));
      }
    } catch (_) {}
    if (String(error).includes("required recipes")) return utils.conflict(e, "普通成员的订单必须包含全部必点菜。");
    if (String(error).includes("cancelled order")) return utils.conflict(e, "已取消订单不能继续加菜。");
    return utils.badRequest(e, "订单明细、菜谱状态或数量无效，未创建批次。");
  }
  return e.json(200, result);
});

routerAdd("POST", "/api/eat/orders/{orderId}/status", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_order_utils.js");
  let order;
  try {
    order = e.app.findRecordById("orders", e.request.pathValue("orderId"));
  } catch (_) {
    return utils.notFound(e);
  }
  if (order.getString("deletedAt") || !utils.canManageOrder(e.app, e.auth.id, order)) return utils.notFound(e);
  const body = e.requestInfo().body || {};
  if (!["PENDING", "ACCEPTED", "COMPLETED", "CANCELLED"].includes(body.status)) return utils.badRequest(e, "订单状态无效。");
  try { utils.assertOrderWritable(e.app, order); } catch (_) { return utils.conflict(e, "聚会已结束，历史订单只读。"); }
  order.set("status", body.status);
  e.app.save(order);
  return e.json(200, utils.serializeOrder(e.app, order));
});

routerAdd("POST", "/api/eat/order-items/{itemId}/cancellation", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_order_utils.js");
  let item;
  let batch;
  let order;
  try {
    item = e.app.findRecordById("order_items", e.request.pathValue("itemId"));
    batch = e.app.findRecordById("order_batches", item.getString("batchId"));
    order = e.app.findRecordById("orders", batch.getString("orderId"));
  } catch (_) {
    return utils.notFound(e);
  }
  if (order.getString("deletedAt") || !utils.canManageOrder(e.app, e.auth.id, order)) return utils.notFound(e);
  try { utils.assertOrderWritable(e.app, order); } catch (_) { return utils.conflict(e, "聚会已结束，历史订单只读。"); }
  const body = e.requestInfo().body || {};
  const cancelled = body.cancelled === true;
  let result;
  e.app.runInTransaction((txApp) => {
    const current = txApp.findRecordById("order_items", item.id);
    current.set("status", cancelled ? "CANCELLED" : "ACTIVE");
    txApp.save(current);
    const batches = txApp.findRecordsByFilter("order_batches", "orderId = {:orderId}", "", 0, 0, { orderId: order.id });
    let activeCount = 0;
    for (const currentBatch of batches) {
      activeCount += txApp.findRecordsByFilter("order_items", "batchId = {:batchId} && status = 'ACTIVE'", "", 0, 0, { batchId: currentBatch.id }).length;
    }
    const currentOrder = txApp.findRecordById("orders", order.id);
    if (activeCount === 0) {
      currentOrder.set("status", "CANCELLED");
    } else if (currentOrder.getString("status") === "CANCELLED") {
      currentOrder.set("status", "ACCEPTED");
    }
    txApp.save(currentOrder);
    result = utils.serializeOrder(txApp, currentOrder);
  });
  return e.json(200, result);
});
