/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  const users = app.findCollectionByNameOrId("users");
  const kitchens = app.findCollectionByNameOrId("kitchens");
  const gatherings = new Collection({
    name: "gatherings", type: "base",
    listRule: null, viewRule: null, createRule: null, updateRule: null, deleteRule: null,
    fields: [
      { name: "hostId", type: "relation", required: true, collectionId: users.id, maxSelect: 1 },
      { name: "kitchenId", type: "relation", required: true, collectionId: kitchens.id, maxSelect: 1 },
      { name: "title", type: "text", required: true, min: 1, max: 80 },
      { name: "visibility", type: "select", required: true, maxSelect: 1, values: ["PRIVATE", "CONTACTS", "PUBLIC"] },
      { name: "status", type: "select", required: true, maxSelect: 1, values: ["ACTIVE", "ENDED"] },
      { name: "inviteCode", type: "text", required: true, hidden: true, min: 12, max: 12, pattern: "^[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{12}$" },
      { name: "startsAt", type: "date", required: true },
      { name: "endsAt", type: "date" },
      { name: "created", type: "autodate", onCreate: true },
      { name: "updated", type: "autodate", onCreate: true, onUpdate: true },
    ],
  });
  gatherings.addIndex("idx_gatherings_invite_unique", true, "inviteCode", "");
  gatherings.addIndex("idx_gatherings_host", false, "hostId, status", "");
  app.save(gatherings);

  const members = new Collection({
    name: "gathering_members", type: "base",
    listRule: null, viewRule: null, createRule: null, updateRule: null, deleteRule: null,
    fields: [
      { name: "gatheringId", type: "relation", required: true, collectionId: gatherings.id, maxSelect: 1 },
      { name: "userId", type: "relation", required: true, collectionId: users.id, maxSelect: 1 },
      { name: "role", type: "select", required: true, maxSelect: 1, values: ["HOST", "PARTICIPANT"] },
      { name: "status", type: "select", required: true, maxSelect: 1, values: ["ACTIVE", "LEFT"] },
      { name: "created", type: "autodate", onCreate: true },
      { name: "updated", type: "autodate", onCreate: true, onUpdate: true },
    ],
  });
  members.addIndex("idx_gathering_member_unique", true, "gatheringId, userId", "");
  members.addIndex("idx_gathering_member_user", false, "userId, status", "");
  app.save(members);

  const recipes = app.findCollectionByNameOrId("recipes");
  recipes.fields.getByName("visibility").values = ["PRIVATE", "KITCHEN", "GATHERING"];
  app.save(recipes);
  const orders = app.findCollectionByNameOrId("orders");
  orders.fields.add(new Field({ name: "gatheringId", type: "relation", collectionId: gatherings.id, maxSelect: 1 }));
  orders.addIndex("idx_orders_gathering_owner", false, "gatheringId, ownerId", "");
  orders.addIndex("idx_orders_source_pickup", true, "kitchenId, gatheringId, pickupCode", "");
  app.save(orders);
  const batches = app.findCollectionByNameOrId("order_batches");
  batches.fields.add(new Field({ name: "gatheringId", type: "relation", collectionId: gatherings.id, maxSelect: 1 }));
  batches.addIndex("idx_order_batches_gathering_owner", false, "gatheringId, ownerId", "");
  app.save(batches);
}, (app) => {
  const orders = app.findCollectionByNameOrId("orders");
  orders.removeIndex("idx_orders_gathering_owner");
  orders.removeIndex("idx_orders_source_pickup");
  orders.fields.removeByName("gatheringId");
  app.save(orders);
  const batches = app.findCollectionByNameOrId("order_batches");
  batches.removeIndex("idx_order_batches_gathering_owner");
  batches.fields.removeByName("gatheringId");
  app.save(batches);
  const recipes = app.findCollectionByNameOrId("recipes");
  recipes.fields.getByName("visibility").values = ["PRIVATE", "KITCHEN"];
  app.save(recipes);
  for (const name of ["gathering_members", "gatherings"]) {
    try { app.delete(app.findCollectionByNameOrId(name)); } catch (_) {}
  }
});
