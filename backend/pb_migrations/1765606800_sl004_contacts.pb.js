/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  const users = app.findCollectionByNameOrId("users");
  const contacts = new Collection({
    name: "contacts",
    type: "base",
    listRule: null,
    viewRule: null,
    createRule: null,
    updateRule: null,
    deleteRule: null,
    fields: [
      { name: "requesterId", type: "relation", required: true, collectionId: users.id, maxSelect: 1 },
      { name: "addresseeId", type: "relation", required: true, collectionId: users.id, maxSelect: 1 },
      { name: "pairKey", type: "text", required: true, min: 3, max: 80 },
      { name: "status", type: "select", required: true, maxSelect: 1, values: ["PENDING", "ACCEPTED"] },
      { name: "created", type: "autodate", onCreate: true },
      { name: "updated", type: "autodate", onCreate: true, onUpdate: true },
    ],
  });
  contacts.addIndex("idx_contacts_pair_unique", true, "pairKey", "");
  contacts.addIndex("idx_contacts_requester", false, "requesterId, status", "");
  contacts.addIndex("idx_contacts_addressee", false, "addresseeId, status", "");
  app.save(contacts);
}, (app) => {
  try { app.delete(app.findCollectionByNameOrId("contacts")); } catch (_) {}
});
