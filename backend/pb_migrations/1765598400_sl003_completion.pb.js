/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  const recipes = app.findCollectionByNameOrId("recipes");
  const visibility = recipes.fields.getByName("visibility");
  visibility.values = ["PRIVATE", "KITCHEN"];
  const recipeFields = [
    new Field({ name: "coverUrl", type: "text", max: 2048 }),
    new Field({ name: "rating", type: "number", min: 0, max: 5 }),
    new Field({ name: "tagsJson", type: "text", max: 20000 }),
    new Field({ name: "ingredientsJson", type: "text", max: 100000 }),
    new Field({ name: "stepsJson", type: "text", max: 100000 }),
    new Field({ name: "specsJson", type: "text", max: 100000 }),
    new Field({ name: "nutritionJson", type: "text", max: 20000 }),
    new Field({ name: "minutes", type: "number", min: 1, max: 999 }),
    new Field({ name: "difficulty", type: "text", max: 40 }),
    new Field({ name: "servings", type: "number", min: 1, max: 999 }),
    new Field({ name: "position", type: "number", min: 0 }),
    new Field({ name: "mustOrder", type: "bool" }),
    new Field({ name: "deletedAt", type: "text", max: 40 }),
  ];
  for (const field of recipeFields) recipes.fields.add(field);
  recipes.addIndex("idx_recipes_kitchen_position", false, "kitchenId, position", "");
  app.save(recipes);

  const existing = app.findRecordsByFilter("recipes", "", "created", 0, 0, {});
  const positions = {};
  for (const recipe of existing) {
    const kitchenId = recipe.getString("kitchenId");
    positions[kitchenId] = (positions[kitchenId] || 0) + 1;
    recipe.set("rating", 5);
    recipe.set("tagsJson", "[]");
    recipe.set("ingredientsJson", "[]");
    recipe.set("stepsJson", "[]");
    recipe.set("specsJson", "[]");
    recipe.set("nutritionJson", "{}");
    recipe.set("minutes", 30);
    recipe.set("difficulty", "家常");
    recipe.set("servings", 1);
    recipe.set("position", positions[kitchenId]);
    recipe.set("mustOrder", false);
    recipe.set("deletedAt", "");
    app.save(recipe);
  }

  const orders = app.findCollectionByNameOrId("orders");
  orders.fields.add(new Field({ name: "deletedAt", type: "text", max: 40 }));
  app.save(orders);
}, (app) => {
  const recipes = app.findCollectionByNameOrId("recipes");
  for (const name of ["coverUrl", "rating", "tagsJson", "ingredientsJson", "stepsJson", "specsJson", "nutritionJson", "minutes", "difficulty", "servings", "position", "mustOrder", "deletedAt"]) {
    try { recipes.fields.remove(recipes.fields.getByName(name)); } catch (_) {}
  }
  const visibility = recipes.fields.getByName("visibility");
  visibility.values = ["PRIVATE"];
  app.save(recipes);
  const orders = app.findCollectionByNameOrId("orders");
  try { orders.fields.remove(orders.fields.getByName("deletedAt")); } catch (_) {}
  app.save(orders);
});
