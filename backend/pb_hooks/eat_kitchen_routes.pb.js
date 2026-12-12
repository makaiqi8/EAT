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
  const utils = require(__hooks + "/eat_auth_utils.js");
  const kitchenId = e.request.pathValue("kitchenId");
  const role = utils.kitchenRole(e.app, e.auth.id, kitchenId);
  if (!role) return e.json(404, { status: 404, message: "请求的内容不存在或无权访问。", data: {} });

  const manager = role === "OWNER" || role === "ADMIN";
  const filter = manager ? "kitchenId = {:kitchenId}" : "kitchenId = {:kitchenId} && status = 'PUBLISHED'";
  const records = e.app.findRecordsByFilter("recipes", filter, "-created", 0, 0, { kitchenId });
  return e.json(200, { page: 1, perPage: records.length, totalItems: records.length, totalPages: 1, items: records });
});

routerAdd("POST", "/api/eat/kitchens/{kitchenId}/recipes", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_auth_utils.js");
  const kitchenId = e.request.pathValue("kitchenId");
  const role = utils.kitchenRole(e.app, e.auth.id, kitchenId);
  if (role !== "OWNER" && role !== "ADMIN") {
    return e.json(404, { status: 404, message: "请求的内容不存在或无权访问。", data: {} });
  }

  const body = e.requestInfo().body || {};
  const title = typeof body.title === "string" ? body.title.trim() : "";
  const status = body.status === "HIDDEN" ? "HIDDEN" : "PUBLISHED";
  if (!title || body.visibility !== "PRIVATE") {
    return e.json(400, { status: 400, message: "菜谱名称或公开范围无效。", data: {} });
  }

  const recipes = e.app.findCollectionByNameOrId("recipes");
  const recipe = new Record(recipes);
  recipe.set("kitchenId", kitchenId);
  recipe.set("createdBy", e.auth.id);
  recipe.set("title", title);
  recipe.set("description", typeof body.description === "string" ? body.description.trim() : "");
  recipe.set("category", typeof body.category === "string" && body.category.trim() ? body.category.trim().slice(0, 50) : "未分类");
  recipe.set("status", status);
  recipe.set("visibility", "PRIVATE");
  e.app.save(recipe);
  return e.json(200, recipe);
});

routerAdd("GET", "/api/eat/recipes/{recipeId}", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_auth_utils.js");
  let recipe;
  try {
    recipe = e.app.findRecordById("recipes", e.request.pathValue("recipeId"));
  } catch (_) {
    return e.json(404, { status: 404, message: "请求的内容不存在或无权访问。", data: {} });
  }
  const role = utils.kitchenRole(e.app, e.auth.id, recipe.getString("kitchenId"));
  const manager = role === "OWNER" || role === "ADMIN";
  if (!role || (!manager && recipe.getString("status") !== "PUBLISHED")) {
    return e.json(404, { status: 404, message: "请求的内容不存在或无权访问。", data: {} });
  }
  return e.json(200, recipe);
});

routerAdd("PATCH", "/api/eat/recipes/{recipeId}", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_auth_utils.js");
  let recipe;
  try {
    recipe = e.app.findRecordById("recipes", e.request.pathValue("recipeId"));
  } catch (_) {
    return e.json(404, { status: 404, message: "请求的内容不存在或无权访问。", data: {} });
  }
  const role = utils.kitchenRole(e.app, e.auth.id, recipe.getString("kitchenId"));
  if (role !== "OWNER" && role !== "ADMIN") {
    return e.json(404, { status: 404, message: "请求的内容不存在或无权访问。", data: {} });
  }

  const body = e.requestInfo().body || {};
  if (Object.prototype.hasOwnProperty.call(body, "kitchenId")
    || Object.prototype.hasOwnProperty.call(body, "createdBy")) {
    return e.forbiddenError("菜谱归属不能修改。", {});
  }
  if (Object.prototype.hasOwnProperty.call(body, "title")) {
    const title = typeof body.title === "string" ? body.title.trim() : "";
    if (!title) return e.json(400, { status: 400, message: "菜谱名称不能为空。", data: {} });
    recipe.set("title", title);
  }
  if (Object.prototype.hasOwnProperty.call(body, "description")) {
    recipe.set("description", typeof body.description === "string" ? body.description.trim() : "");
  }
  if (Object.prototype.hasOwnProperty.call(body, "category")) {
    const category = typeof body.category === "string" ? body.category.trim() : "";
    if (!category || category.length > 50) return e.json(400, { status: 400, message: "菜谱分类无效。", data: {} });
    recipe.set("category", category);
  }
  if (Object.prototype.hasOwnProperty.call(body, "status")) {
    if (body.status !== "PUBLISHED" && body.status !== "HIDDEN") {
      return e.json(400, { status: 400, message: "菜谱状态无效。", data: {} });
    }
    recipe.set("status", body.status);
  }
  if (Object.prototype.hasOwnProperty.call(body, "visibility") && body.visibility !== "PRIVATE") {
    return e.json(400, { status: 400, message: "公开范围无效。", data: {} });
  }
  e.app.save(recipe);
  return e.json(200, recipe);
});
