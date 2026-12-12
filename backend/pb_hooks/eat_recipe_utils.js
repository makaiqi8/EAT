function has(body, key) {
  return Object.prototype.hasOwnProperty.call(body, key);
}

function cleanText(value, max, allowEmpty = true) {
  if (typeof value !== "string") throw new Error("文本字段无效");
  const result = value.trim();
  if ((!allowEmpty && !result) || result.length > max) throw new Error("文本字段长度无效");
  return result;
}

function cleanStrings(value, maxItems, maxLength) {
  if (!Array.isArray(value) || value.length > maxItems) throw new Error("列表字段无效");
  return value.map((item) => cleanText(item, maxLength, false));
}

function cleanIngredients(value) {
  if (!Array.isArray(value) || value.length > 200) throw new Error("食材列表无效");
  return value.map((item) => {
    if (!item || typeof item !== "object") throw new Error("食材无效");
    return {
      name: cleanText(item.name, 120, false),
      amount: cleanText(typeof item.amount === "string" ? item.amount : "", 80),
    };
  });
}

function cleanSpecs(value) {
  if (!Array.isArray(value) || value.length > 50) throw new Error("规格列表无效");
  return value.map((item) => {
    if (!item || typeof item !== "object") throw new Error("规格无效");
    return {
      name: cleanText(item.name, 80, false),
      serving: cleanText(typeof item.serving === "string" ? item.serving : "", 40),
      ingredients: cleanIngredients(Array.isArray(item.ingredients) ? item.ingredients : []),
    };
  });
}

function cleanNutrition(value) {
  if (!value || typeof value !== "object" || Array.isArray(value)) throw new Error("营养信息无效");
  const result = {};
  for (const key of ["calories", "protein", "carbs", "fat"]) {
    const number = Number(value[key] == null || value[key] === "" ? 0 : value[key]);
    if (!Number.isFinite(number) || number < 0 || number > 100000) throw new Error("营养信息数值无效");
    result[key] = number;
  }
  return result;
}

function applyRecipeFields(recipe, body, creating) {
  const apply = (key) => creating || has(body, key);
  if (apply("title")) recipe.set("title", cleanText(body.title, 120, false));
  if (apply("description")) recipe.set("description", cleanText(typeof body.description === "string" ? body.description : "", 5000));
  if (apply("category")) recipe.set("category", cleanText(typeof body.category === "string" && body.category.trim() ? body.category : "未分类", 50, false));
  if (apply("status")) {
    if (!["PUBLISHED", "HIDDEN"].includes(body.status)) throw new Error("菜谱状态无效");
    recipe.set("status", body.status);
  }
  if (apply("visibility")) {
    if (!["PRIVATE", "KITCHEN", "GATHERING"].includes(body.visibility)) throw new Error("公开范围无效");
    recipe.set("visibility", body.visibility);
  }
  if (apply("coverUrl")) {
    const coverUrl = cleanText(typeof body.coverUrl === "string" ? body.coverUrl : "", 2048);
    if (coverUrl && !/^https?:\/\//i.test(coverUrl)) throw new Error("封面地址无效");
    recipe.set("coverUrl", coverUrl);
  }
  if (apply("rating")) {
    const rating = Number(body.rating == null ? 5 : body.rating);
    if (!Number.isFinite(rating) || rating < 0 || rating > 5) throw new Error("推荐星级无效");
    recipe.set("rating", rating);
  }
  if (apply("tags")) recipe.set("tagsJson", JSON.stringify(cleanStrings(Array.isArray(body.tags) ? body.tags : [], 30, 40)));
  if (apply("ingredients")) recipe.set("ingredientsJson", JSON.stringify(cleanIngredients(Array.isArray(body.ingredients) ? body.ingredients : [])));
  if (apply("steps")) recipe.set("stepsJson", JSON.stringify(cleanStrings(Array.isArray(body.steps) ? body.steps : [], 100, 2000)));
  if (apply("specs")) recipe.set("specsJson", JSON.stringify(cleanSpecs(Array.isArray(body.specs) ? body.specs : [])));
  if (apply("nutrition")) recipe.set("nutritionJson", JSON.stringify(cleanNutrition(body.nutrition || {})));
  if (apply("minutes")) {
    const minutes = Number(body.minutes == null ? 30 : body.minutes);
    if (!Number.isInteger(minutes) || minutes < 1 || minutes > 999) throw new Error("烹饪时间无效");
    recipe.set("minutes", minutes);
  }
  if (apply("difficulty")) recipe.set("difficulty", cleanText(typeof body.difficulty === "string" && body.difficulty.trim() ? body.difficulty : "家常", 40, false));
  if (apply("servings")) {
    const servings = Number(body.servings == null ? 1 : body.servings);
    if (!Number.isInteger(servings) || servings < 1 || servings > 999) throw new Error("份量无效");
    recipe.set("servings", servings);
  }
  if (apply("mustOrder")) recipe.set("mustOrder", body.mustOrder === true);
}

function jsonArray(value) {
  try {
    const parsed = JSON.parse(value || "[]");
    return Array.isArray(parsed) ? parsed : [];
  } catch (_) {
    return [];
  }
}

function nutrition(value) {
  try {
    const parsed = JSON.parse(value || "{}");
    return parsed && typeof parsed === "object" && !Array.isArray(parsed) ? parsed : {};
  } catch (_) {
    return {};
  }
}

function sales(app, recipeId) {
  const items = app.findRecordsByFilter("order_items", "recipeId = {:recipeId} && status = 'ACTIVE'", "", 0, 0, { recipeId });
  let total = 0;
  for (const item of items) {
    try {
      const batch = app.findRecordById("order_batches", item.getString("batchId"));
      const order = app.findRecordById("orders", batch.getString("orderId"));
      if (order.getString("status") === "COMPLETED" && !order.getString("deletedAt")) total += item.getInt("quantity");
    } catch (_) {}
  }
  return total;
}

function serializeRecipe(app, recipe) {
  return {
    id: recipe.id,
    kitchenId: recipe.getString("kitchenId"),
    createdBy: recipe.getString("createdBy"),
    title: recipe.getString("title"),
    description: recipe.getString("description"),
    category: recipe.getString("category") || "未分类",
    status: recipe.getString("status"),
    visibility: recipe.getString("visibility"),
    coverUrl: recipe.getString("coverUrl"),
    rating: recipe.get("rating") == null ? 5 : Number(recipe.get("rating")),
    tags: jsonArray(recipe.getString("tagsJson")),
    ingredients: jsonArray(recipe.getString("ingredientsJson")),
    steps: jsonArray(recipe.getString("stepsJson")),
    specs: jsonArray(recipe.getString("specsJson")),
    nutrition: nutrition(recipe.getString("nutritionJson")),
    minutes: recipe.getInt("minutes") || 30,
    difficulty: recipe.getString("difficulty") || "家常",
    servings: recipe.getInt("servings") || 1,
    position: recipe.getInt("position"),
    mustOrder: recipe.getBool("mustOrder"),
    sales: sales(app, recipe.id),
    created: recipe.getString("created"),
    updated: recipe.getString("updated"),
  };
}

function listRecipes(app, kitchenId, manager) {
  const filter = manager
    ? "kitchenId = {:kitchenId} && deletedAt = ''"
    : "kitchenId = {:kitchenId} && deletedAt = '' && status = 'PUBLISHED' && visibility != 'GATHERING'";
  const records = app.findRecordsByFilter("recipes", filter, "position,-created", 0, 0, { kitchenId });
  return records.map((record) => serializeRecipe(app, record));
}

module.exports = { applyRecipeFields, serializeRecipe, listRecipes };
