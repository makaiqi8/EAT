/// <reference path="../pb_data/types.d.ts" />

routerAdd("PATCH", "/api/eat/order-items/{itemId}", (e) => {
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
  const quantity = Number((e.requestInfo().body || {}).quantity);
  if (!Number.isInteger(quantity) || quantity < 1 || quantity > 9999) return utils.badRequest(e, "明细数量需为 1～9999。 ");
  let result;
  e.app.runInTransaction((txApp) => {
    const current = txApp.findRecordById("order_items", item.id);
    current.set("quantity", quantity);
    txApp.save(current);
    const currentOrder = utils.synchronizeOrderStatus(txApp, order.id);
    result = utils.serializeOrder(txApp, currentOrder);
  });
  return e.json(200, result);
});

routerAdd("DELETE", "/api/eat/order-items/{itemId}", (e) => {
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
  let result;
  e.app.runInTransaction((txApp) => {
    const current = txApp.findRecordById("order_items", item.id);
    txApp.delete(current);
    const currentOrder = utils.synchronizeOrderStatus(txApp, order.id);
    result = utils.serializeOrder(txApp, currentOrder);
  });
  return e.json(200, result);
});

routerAdd("POST", "/api/eat/kitchens/{kitchenId}/orders/bulk", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_order_utils.js");
  const kitchenId = e.request.pathValue("kitchenId");
  if (!utils.isManager(utils.role(e.app, e.auth.id, kitchenId))) return utils.notFound(e);
  const body = e.requestInfo().body || {};
  if (!Array.isArray(body.orderIds) || !body.orderIds.length || body.orderIds.length > 200 || !["COMPLETED", "CANCELLED", "ACCEPTED", "DELETE"].includes(body.status)) {
    return utils.badRequest(e, "批量订单或操作无效。");
  }
  const orderIds = [...new Set(body.orderIds.filter((id) => typeof id === "string" && id))];
  if (!orderIds.length) return utils.badRequest(e, "请选择订单。");
  try {
    e.app.runInTransaction((txApp) => {
      for (const orderId of orderIds) {
        const order = txApp.findRecordById("orders", orderId);
        if (order.getString("kitchenId") !== kitchenId || order.getString("gatheringId")) throw new Error("wrong kitchen");
        if (body.status === "DELETE") order.set("deletedAt", new Date().toISOString());
        else order.set("status", body.status);
        txApp.save(order);
      }
    });
  } catch (_) {
    return utils.conflict(e, "批量操作失败，订单归属已变化。 ");
  }
  const records = e.app.findRecordsByFilter("orders", "kitchenId = {:kitchenId} && gatheringId = '' && deletedAt = ''", "-created", 0, 0, { kitchenId });
  return e.json(200, { items: records.map((order) => utils.serializeOrder(e.app, order)) });
});

routerAdd("POST", "/api/eat/recipes/{recipeId}/sort", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_order_utils.js");
  const recipeUtils = require(__hooks + "/eat_recipe_utils.js");
  let recipe;
  try {
    recipe = e.app.findRecordById("recipes", e.request.pathValue("recipeId"));
  } catch (_) {
    return utils.notFound(e);
  }
  const kitchenId = recipe.getString("kitchenId");
  if (recipe.getString("deletedAt") || !utils.isManager(utils.role(e.app, e.auth.id, kitchenId))) return utils.notFound(e);
  const direction = (e.requestInfo().body || {}).direction;
  if (!["UP", "DOWN"].includes(direction)) return utils.badRequest(e, "排序方向无效。");
  const records = e.app.findRecordsByFilter("recipes", "kitchenId = {:kitchenId} && deletedAt = ''", "position,-created", 0, 0, { kitchenId });
  const index = records.findIndex((item) => item.id === recipe.id);
  const target = direction === "UP" ? index - 1 : index + 1;
  if (index < 0 || target < 0 || target >= records.length) return utils.badRequest(e, "菜谱已经在边界位置。");
  let result;
  e.app.runInTransaction((txApp) => {
    const current = txApp.findRecordById("recipes", recipe.id);
    const neighbor = txApp.findRecordById("recipes", records[target].id);
    const position = current.getInt("position");
    current.set("position", neighbor.getInt("position"));
    neighbor.set("position", position);
    txApp.save(current);
    txApp.save(neighbor);
    result = recipeUtils.serializeRecipe(txApp, current);
  });
  return e.json(200, result);
});

routerAdd("POST", "/api/eat/kitchens/{kitchenId}/recipes/bulk", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_order_utils.js");
  const recipeUtils = require(__hooks + "/eat_recipe_utils.js");
  const kitchenId = e.request.pathValue("kitchenId");
  if (!utils.isManager(utils.role(e.app, e.auth.id, kitchenId))) return utils.notFound(e);
  const body = e.requestInfo().body || {};
  if (!Array.isArray(body.recipeIds) || !body.recipeIds.length || body.recipeIds.length > 500 || !["PUBLISHED", "HIDDEN", "DELETE"].includes(body.status)) {
    return utils.badRequest(e, "批量菜谱或操作无效。");
  }
  const recipeIds = [...new Set(body.recipeIds.filter((id) => typeof id === "string" && id))];
  if (!recipeIds.length) return utils.badRequest(e, "请选择菜谱。");
  try {
    e.app.runInTransaction((txApp) => {
      for (const recipeId of recipeIds) {
        const recipe = txApp.findRecordById("recipes", recipeId);
        if (recipe.getString("kitchenId") !== kitchenId || recipe.getString("deletedAt")) throw new Error("wrong kitchen");
        if (body.status === "DELETE") recipe.set("deletedAt", new Date().toISOString());
        else recipe.set("status", body.status);
        txApp.save(recipe);
      }
    });
  } catch (_) {
    return utils.conflict(e, "批量操作失败，菜谱归属已变化。 ");
  }
  return e.json(200, { items: recipeUtils.listRecipes(e.app, kitchenId, true) });
});

routerAdd("DELETE", "/api/eat/recipes/{recipeId}", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_order_utils.js");
  let recipe;
  try {
    recipe = e.app.findRecordById("recipes", e.request.pathValue("recipeId"));
  } catch (_) {
    return utils.notFound(e);
  }
  if (recipe.getString("deletedAt") || !utils.isManager(utils.role(e.app, e.auth.id, recipe.getString("kitchenId")))) return utils.notFound(e);
  recipe.set("deletedAt", new Date().toISOString());
  e.app.save(recipe);
  return e.json(200, { deleted: true });
});
