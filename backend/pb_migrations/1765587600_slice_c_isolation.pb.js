/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  const users = app.findCollectionByNameOrId("users");
  const kitchens = app.findCollectionByNameOrId("kitchens");
  const members = app.findCollectionByNameOrId("kitchen_members");

  kitchens.listRule = "@request.auth.id != '' && ownerId = @request.auth.id";
  kitchens.viewRule = kitchens.listRule;
  kitchens.updateRule = kitchens.listRule;
  app.save(kitchens);

  members.listRule = "@request.auth.id != '' && (userId = @request.auth.id || kitchenId.ownerId = @request.auth.id)";
  members.viewRule = members.listRule;
  app.save(members);

  const recipes = new Collection({
    name: "recipes",
    type: "base",
    listRule: null,
    viewRule: null,
    createRule: null,
    updateRule: null,
    deleteRule: null,
    fields: [
      {
        name: "kitchenId",
        type: "relation",
        required: true,
        collectionId: kitchens.id,
        maxSelect: 1,
      },
      {
        name: "createdBy",
        type: "relation",
        required: true,
        collectionId: users.id,
        maxSelect: 1,
      },
      {
        name: "title",
        type: "text",
        required: true,
        min: 1,
        max: 120,
      },
      {
        name: "description",
        type: "text",
        max: 5000,
      },
      {
        name: "status",
        type: "select",
        required: true,
        maxSelect: 1,
        values: ["PUBLISHED", "HIDDEN"],
      },
      {
        name: "visibility",
        type: "select",
        required: true,
        maxSelect: 1,
        values: ["PRIVATE"],
      },
      {
        name: "created",
        type: "autodate",
        onCreate: true,
      },
      {
        name: "updated",
        type: "autodate",
        onCreate: true,
        onUpdate: true,
      },
    ],
  });
  recipes.addIndex("idx_recipes_kitchen_status", false, "kitchenId, status", "");
  recipes.addIndex("idx_recipes_creator", false, "createdBy", "");
  app.save(recipes);
}, (app) => {
  try {
    app.delete(app.findCollectionByNameOrId("recipes"));
  } catch (_) {
    // The collection was already absent.
  }

  const kitchens = app.findCollectionByNameOrId("kitchens");
  kitchens.listRule = "@request.auth.id != '' && ownerId = @request.auth.id";
  kitchens.viewRule = kitchens.listRule;
  kitchens.updateRule = null;
  app.save(kitchens);

  const members = app.findCollectionByNameOrId("kitchen_members");
  members.listRule = "@request.auth.id != '' && userId = @request.auth.id";
  members.viewRule = members.listRule;
  app.save(members);
});
