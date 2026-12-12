/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  const users = app.findCollectionByNameOrId("users");
  const kitchens = app.findCollectionByNameOrId("kitchens");
  const recipes = app.findCollectionByNameOrId("recipes");
  recipes.fields.add(new Field({ name: "category", type: "text", max: 50 }));
  app.save(recipes);

  const categories = new Collection({
    name: "categories",
    type: "base",
    listRule: null,
    viewRule: null,
    createRule: null,
    updateRule: null,
    deleteRule: null,
    fields: [
      { name: "kitchenId", type: "relation", required: true, collectionId: kitchens.id, maxSelect: 1 },
      { name: "name", type: "text", required: true, min: 1, max: 24 },
      { name: "position", type: "number", required: true, min: 0 },
      { name: "created", type: "autodate", onCreate: true },
      { name: "updated", type: "autodate", onCreate: true, onUpdate: true },
    ],
  });
  categories.addIndex("idx_categories_kitchen_name", true, "kitchenId, name", "");
  categories.addIndex("idx_categories_kitchen_position", false, "kitchenId, position", "");
  app.save(categories);

  const orders = new Collection({
    name: "orders",
    type: "base",
    listRule: null,
    viewRule: null,
    createRule: null,
    updateRule: null,
    deleteRule: null,
    fields: [
      { name: "kitchenId", type: "relation", required: true, collectionId: kitchens.id, maxSelect: 1 },
      { name: "ownerId", type: "relation", required: true, collectionId: users.id, maxSelect: 1 },
      { name: "pickupCode", type: "number", required: true, min: 1000 },
      { name: "status", type: "select", required: true, maxSelect: 1, values: ["PENDING", "ACCEPTED", "COMPLETED", "CANCELLED"] },
      { name: "created", type: "autodate", onCreate: true },
      { name: "updated", type: "autodate", onCreate: true, onUpdate: true },
    ],
  });
  orders.addIndex("idx_orders_kitchen_pickup", true, "kitchenId, pickupCode", "");
  orders.addIndex("idx_orders_kitchen_owner", false, "kitchenId, ownerId", "");
  app.save(orders);

  const batches = new Collection({
    name: "order_batches",
    type: "base",
    listRule: null,
    viewRule: null,
    createRule: null,
    updateRule: null,
    deleteRule: null,
    fields: [
      { name: "orderId", type: "relation", required: true, collectionId: orders.id, maxSelect: 1 },
      { name: "kitchenId", type: "relation", required: true, collectionId: kitchens.id, maxSelect: 1 },
      { name: "ownerId", type: "relation", required: true, collectionId: users.id, maxSelect: 1 },
      { name: "clientOpId", type: "text", required: true, min: 8, max: 80 },
      { name: "batchNumber", type: "number", required: true, min: 1 },
      { name: "created", type: "autodate", onCreate: true },
      { name: "updated", type: "autodate", onCreate: true, onUpdate: true },
    ],
  });
  batches.addIndex("idx_order_batches_client_op", true, "clientOpId", "");
  batches.addIndex("idx_order_batches_number", true, "orderId, batchNumber", "");
  batches.addIndex("idx_order_batches_owner", false, "kitchenId, ownerId", "");
  app.save(batches);

  const items = new Collection({
    name: "order_items",
    type: "base",
    listRule: null,
    viewRule: null,
    createRule: null,
    updateRule: null,
    deleteRule: null,
    fields: [
      { name: "batchId", type: "relation", required: true, collectionId: batches.id, maxSelect: 1 },
      { name: "recipeId", type: "relation", required: true, collectionId: recipes.id, maxSelect: 1 },
      { name: "titleSnapshot", type: "text", required: true, min: 1, max: 120 },
      { name: "specSnapshot", type: "text", max: 120 },
      { name: "quantity", type: "number", required: true, min: 1, max: 9999 },
      { name: "status", type: "select", required: true, maxSelect: 1, values: ["ACTIVE", "CANCELLED"] },
      { name: "created", type: "autodate", onCreate: true },
      { name: "updated", type: "autodate", onCreate: true, onUpdate: true },
    ],
  });
  items.addIndex("idx_order_items_batch", false, "batchId", "");
  app.save(items);
}, (app) => {
  for (const name of ["order_items", "order_batches", "orders", "categories"]) {
    try { app.delete(app.findCollectionByNameOrId(name)); } catch (_) {}
  }
});
