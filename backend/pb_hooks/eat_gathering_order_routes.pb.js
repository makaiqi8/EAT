/// <reference path="../pb_data/types.d.ts" />

routerAdd("GET", "/api/eat/gatherings/{gatheringId}/recipes", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_gathering_utils.js");
  const recipes = require(__hooks + "/eat_recipe_utils.js");
  const gathering = utils.findGathering(e.app, e.request.pathValue("gatheringId"));
  if (!gathering || !utils.memberRole(e.app, gathering.id, e.auth.id)) return utils.error(e, 404, "聚会不存在或无权查看。");
  const records = e.app.findRecordsByFilter("recipes", "kitchenId = {:kitchenId} && status = 'PUBLISHED' && visibility = 'GATHERING' && deletedAt = ''", "position,-created", 0, 0, { kitchenId: gathering.getString("kitchenId") });
  return e.json(200, { items: records.map((recipe) => recipes.serializeRecipe(e.app, recipe)) });
});

routerAdd("GET", "/api/eat/gatherings/{gatheringId}/orders", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_gathering_utils.js");
  const orders = require(__hooks + "/eat_order_utils.js");
  const gathering = utils.findGathering(e.app, e.request.pathValue("gatheringId"));
  if (!gathering || !utils.memberRole(e.app, gathering.id, e.auth.id)) return utils.error(e, 404, "聚会不存在或无权查看。");
  const records = e.app.findRecordsByFilter("orders", "gatheringId = {:gatheringId} && deletedAt = ''", "-created", 0, 0, { gatheringId: gathering.id });
  return e.json(200, { items: records.map((order) => orders.serializeOrder(e.app, order)) });
});

routerAdd("POST", "/api/eat/gatherings/{gatheringId}/order-batches", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const gatheringUtils = require(__hooks + "/eat_gathering_utils.js");
  const orderUtils = require(__hooks + "/eat_order_utils.js");
  const gatheringId = e.request.pathValue("gatheringId");
  let gathering = gatheringUtils.findGathering(e.app, gatheringId);
  if (!gathering) return gatheringUtils.error(e, 404, "聚会不存在。");
  if (gathering.getString("status") !== "ACTIVE") return gatheringUtils.error(e, 409, "聚会已结束，历史订单只读。");
  const roleValue = gatheringUtils.memberRole(e.app, gatheringId, e.auth.id);
  if (!roleValue) return gatheringUtils.error(e, 404, "不是聚会参与者。");
  const body = e.requestInfo().body || {};
  const clientOpId = body.clientOpId;
  if (!orderUtils.validClientOpId(clientOpId) || !Array.isArray(body.items) || !body.items.length || body.items.length > 100) {
    return gatheringUtils.error(e, 400, "订单批次或幂等标识无效。");
  }
  try {
    const duplicate = e.app.findFirstRecordByFilter("order_batches", "clientOpId = {:clientOpId}", { clientOpId });
    if (duplicate) {
      if (duplicate.getString("ownerId") !== e.auth.id || duplicate.getString("gatheringId") !== gatheringId) {
        return gatheringUtils.error(e, 409, "幂等标识已被其他订单使用。");
      }
      return e.json(200, orderUtils.serializeOrder(e.app, e.app.findRecordById("orders", duplicate.getString("orderId"))));
    }
  } catch (_) {}
  let result;
  try {
    e.app.runInTransaction((txApp) => {
      gathering = txApp.findRecordById("gatherings", gatheringId);
      if (gathering.getString("status") !== "ACTIVE") throw new Error("gathering read only");
      if (!gatheringUtils.memberRole(txApp, gatheringId, e.auth.id)) throw new Error("not a member");
      gatheringUtils.assertRequiredRecipes(txApp, gathering, e.auth.id, roleValue, body.items);
      const kitchenId = gathering.getString("kitchenId");
      const sanitized = [];
      for (const input of body.items) {
        const quantity = Number(input.quantity);
        if (!Number.isInteger(quantity) || quantity < 1 || quantity > 9999) throw new Error("invalid quantity");
        const recipe = txApp.findRecordById("recipes", input.recipeId);
        if (recipe.getString("kitchenId") !== kitchenId || recipe.getString("status") !== "PUBLISHED" || recipe.getString("visibility") !== "GATHERING" || recipe.getString("deletedAt")) {
          throw new Error("invalid recipe");
        }
        sanitized.push({ recipeId: recipe.id, titleSnapshot: recipe.getString("title"), specSnapshot: typeof input.specSnapshot === "string" ? input.specSnapshot.trim().slice(0, 120) : "", quantity });
      }
      let order;
      const existing = txApp.findRecordsByFilter("orders", "gatheringId = {:gatheringId} && ownerId = {:ownerId} && deletedAt = ''", "-created", 1, 0, { gatheringId, ownerId: e.auth.id });
      if (existing.length) {
        order = existing[0];
        if (order.getString("status") === "CANCELLED") throw new Error("cancelled order");
        if (order.getString("status") === "COMPLETED") { order.set("status", "ACCEPTED"); txApp.save(order); }
      } else {
        const latest = txApp.findRecordsByFilter("orders", "gatheringId = {:gatheringId}", "-pickupCode", 1, 0, { gatheringId });
        order = new Record(txApp.findCollectionByNameOrId("orders"));
        order.set("kitchenId", kitchenId);
        order.set("gatheringId", gatheringId);
        order.set("ownerId", e.auth.id);
        order.set("pickupCode", latest.length ? latest[0].getInt("pickupCode") + 1 : 1000);
        order.set("status", "PENDING");
        txApp.save(order);
      }
      const previous = txApp.findRecordsByFilter("order_batches", "orderId = {:orderId}", "", 0, 0, { orderId: order.id });
      const batch = new Record(txApp.findCollectionByNameOrId("order_batches"));
      batch.set("orderId", order.id);
      batch.set("kitchenId", kitchenId);
      batch.set("gatheringId", gatheringId);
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
      result = orderUtils.serializeOrder(txApp, order);
    });
  } catch (error) {
    const message = String(error);
    if (message.includes("required recipes")) return gatheringUtils.error(e, 409, "参与者的订单必须包含全部必点菜。");
    if (message.includes("cancelled order")) return gatheringUtils.error(e, 409, "已取消订单不能继续加菜。");
    if (message.includes("gathering read only")) return gatheringUtils.error(e, 409, "聚会已结束，历史订单只读。");
    return gatheringUtils.error(e, 400, "订单明细、菜谱状态或数量无效，未创建批次。");
  }
  return e.json(200, result);
});

routerAdd("POST", "/api/eat/gatherings/{gatheringId}/orders/bulk", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const gatheringUtils = require(__hooks + "/eat_gathering_utils.js");
  const orderUtils = require(__hooks + "/eat_order_utils.js");
  const gatheringId = e.request.pathValue("gatheringId");
  const gathering = gatheringUtils.findGathering(e.app, gatheringId);
  if (!gathering || gathering.getString("hostId") !== e.auth.id) return gatheringUtils.error(e, 404, "聚会不存在或无权管理。");
  if (gathering.getString("status") !== "ACTIVE") return gatheringUtils.error(e, 409, "聚会已结束，历史订单只读。");
  const body = e.requestInfo().body || {};
  if (!Array.isArray(body.orderIds) || !body.orderIds.length || body.orderIds.length > 200 || !["COMPLETED", "CANCELLED", "ACCEPTED", "DELETE"].includes(body.status)) {
    return gatheringUtils.error(e, 400, "批量订单或操作无效。");
  }
  const orderIds = [...new Set(body.orderIds.filter((id) => typeof id === "string" && id))];
  if (!orderIds.length) return gatheringUtils.error(e, 400, "请选择订单。");
  try {
    e.app.runInTransaction((txApp) => {
      const current = txApp.findRecordById("gatherings", gatheringId);
      if (current.getString("status") !== "ACTIVE") throw new Error("gathering read only");
      for (const orderId of orderIds) {
        const order = txApp.findRecordById("orders", orderId);
        if (order.getString("gatheringId") !== gatheringId) throw new Error("wrong gathering");
        if (body.status === "DELETE") order.set("deletedAt", new Date().toISOString());
        else order.set("status", body.status);
        txApp.save(order);
      }
    });
  } catch (error) {
    const readonly = String(error).includes("gathering read only");
    return gatheringUtils.error(e, readonly ? 409 : 400, readonly ? "聚会已结束，历史订单只读。" : "批量操作失败，订单归属已变化。");
  }
  const records = e.app.findRecordsByFilter("orders", "gatheringId = {:gatheringId} && deletedAt = ''", "-created", 0, 0, { gatheringId });
  return e.json(200, { items: records.map((order) => orderUtils.serializeOrder(e.app, order)) });
});
