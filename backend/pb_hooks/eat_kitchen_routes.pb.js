/// <reference path="../pb_data/types.d.ts" />

routerAdd("GET", "/api/eat/kitchens", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const memberships = e.app.findRecordsByFilter(
    "kitchen_members",
    "userId = {:userId}",
    "created",
    0,
    0,
    { userId: e.auth.id },
  );
  const kitchens = [];
  for (const membership of memberships) {
    try {
      kitchens.push(e.app.findRecordById("kitchens", membership.getString("kitchenId")));
    } catch (_) {
      // Skip a dangling membership instead of exposing another kitchen.
    }
  }
  return e.json(200, { page: 1, perPage: kitchens.length, totalItems: kitchens.length, totalPages: 1, items: kitchens });
});

routerAdd("GET", "/api/eat/kitchens/{kitchenId}/members", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_auth_utils.js");
  const kitchenId = e.request.pathValue("kitchenId");
  const role = utils.kitchenRole(e.app, e.auth.id, kitchenId);
  if (!role) return e.json(404, { status: 404, message: "请求的内容不存在或无权访问。", data: {} });

  let records;
  if (role === "OWNER" || role === "ADMIN") {
    records = e.app.findRecordsByFilter("kitchen_members", "kitchenId = {:kitchenId}", "created", 0, 0, { kitchenId });
  } else {
    records = e.app.findRecordsByFilter(
      "kitchen_members",
      "kitchenId = {:kitchenId} && userId = {:userId}",
      "created",
      0,
      0,
      { kitchenId, userId: e.auth.id },
    );
  }
  return e.json(200, { page: 1, perPage: records.length, totalItems: records.length, totalPages: 1, items: records });
});

routerAdd("GET", "/api/eat/kitchens/{kitchenId}/recipes", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const auth = require(__hooks + "/eat_auth_utils.js");
  const recipes = require(__hooks + "/eat_recipe_utils.js");
  const kitchenId = e.request.pathValue("kitchenId");
  const role = auth.kitchenRole(e.app, e.auth.id, kitchenId);
  if (!role) return e.json(404, { status: 404, message: "请求的内容不存在或无权访问。", data: {} });
  const manager = role === "OWNER" || role === "ADMIN";
  const items = recipes.listRecipes(e.app, kitchenId, manager);
  return e.json(200, { page: 1, perPage: items.length, totalItems: items.length, totalPages: 1, items });
});

routerAdd("POST", "/api/eat/kitchens/{kitchenId}/recipes", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const auth = require(__hooks + "/eat_auth_utils.js");
  const recipeUtils = require(__hooks + "/eat_recipe_utils.js");
  const kitchenId = e.request.pathValue("kitchenId");
  const role = auth.kitchenRole(e.app, e.auth.id, kitchenId);
  if (role !== "OWNER" && role !== "ADMIN") {
    return e.json(404, { status: 404, message: "请求的内容不存在或无权访问。", data: {} });
  }
  const body = e.requestInfo().body || {};
  try {
    const recipe = new Record(e.app.findCollectionByNameOrId("recipes"));
    recipe.set("kitchenId", kitchenId);
    recipe.set("createdBy", e.auth.id);
    const latest = e.app.findRecordsByFilter("recipes", "kitchenId = {:kitchenId}", "-position", 1, 0, { kitchenId });
    recipe.set("position", latest.length ? latest[0].getInt("position") + 1 : 1);
    recipe.set("deletedAt", "");
    recipeUtils.applyRecipeFields(recipe, body, true);
    e.app.save(recipe);
    return e.json(200, recipeUtils.serializeRecipe(e.app, recipe));
  } catch (error) {
    return e.json(400, { status: 400, message: String(error && error.message ? error.message : error), data: {} });
  }
});

routerAdd("GET", "/api/eat/recipes/{recipeId}", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const auth = require(__hooks + "/eat_auth_utils.js");
  const recipeUtils = require(__hooks + "/eat_recipe_utils.js");
  let recipe;
  try {
    recipe = e.app.findRecordById("recipes", e.request.pathValue("recipeId"));
  } catch (_) {
    return e.json(404, { status: 404, message: "请求的内容不存在或无权访问。", data: {} });
  }
  const role = auth.kitchenRole(e.app, e.auth.id, recipe.getString("kitchenId"));
  const manager = role === "OWNER" || role === "ADMIN";
  if (!role || recipe.getString("deletedAt") || (!manager && (recipe.getString("status") !== "PUBLISHED" || recipe.getString("visibility") === "GATHERING"))) {
    return e.json(404, { status: 404, message: "请求的内容不存在或无权访问。", data: {} });
  }
  return e.json(200, recipeUtils.serializeRecipe(e.app, recipe));
});

routerAdd("PATCH", "/api/eat/recipes/{recipeId}", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const auth = require(__hooks + "/eat_auth_utils.js");
  const recipeUtils = require(__hooks + "/eat_recipe_utils.js");
  let recipe;
  try {
    recipe = e.app.findRecordById("recipes", e.request.pathValue("recipeId"));
  } catch (_) {
    return e.json(404, { status: 404, message: "请求的内容不存在或无权访问。", data: {} });
  }
  const role = auth.kitchenRole(e.app, e.auth.id, recipe.getString("kitchenId"));
  if (role !== "OWNER" && role !== "ADMIN") {
    return e.json(404, { status: 404, message: "请求的内容不存在或无权访问。", data: {} });
  }
  const body = e.requestInfo().body || {};
  if (Object.prototype.hasOwnProperty.call(body, "kitchenId")
    || Object.prototype.hasOwnProperty.call(body, "createdBy")) {
    return e.forbiddenError("菜谱归属不能修改。", {});
  }
  try {
    recipeUtils.applyRecipeFields(recipe, body, false);
    e.app.save(recipe);
    return e.json(200, recipeUtils.serializeRecipe(e.app, recipe));
  } catch (error) {
    return e.json(400, { status: 400, message: String(error && error.message ? error.message : error), data: {} });
  }
});
