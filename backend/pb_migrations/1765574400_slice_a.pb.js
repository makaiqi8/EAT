/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  const users = app.findCollectionByNameOrId("users");
  const selfRule = "@request.auth.id != '' && id = @request.auth.id";

  users.listRule = selfRule;
  users.viewRule = selfRule;
  users.createRule = null;
  users.updateRule = null;
  users.deleteRule = null;
  users.manageRule = null;
  users.passwordAuth.enabled = true;
  users.passwordAuth.identityFields = ["username"];
  users.oauth2.enabled = false;
  users.otp.enabled = false;
  users.mfa.enabled = false;
  users.authAlert.enabled = false;
  users.passwordResetToken.duration = 900;
  users.fields.getByName("email").required = false;
  users.fields.getByName("password").min = 10;
  users.fields.add(
    new TextField({
      name: "username",
      required: true,
      hidden: true,
      min: 5,
      max: 15,
      pattern: "^[0-9]+$",
    }),
    new TextField({
      name: "phone",
      required: true,
      hidden: true,
      min: 5,
      max: 15,
      pattern: "^[0-9]+$",
    }),
    new TextField({
      name: "publicCode",
      required: true,
      min: 12,
      max: 12,
      pattern: "^[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{12}$",
    }),
  );
  users.addIndex("idx_users_username_unique", true, "username", "");
  users.addIndex("idx_users_phone_unique", true, "phone", "");
  users.addIndex("idx_users_public_code_unique", true, "publicCode", "");
  app.save(users);

  const kitchens = new Collection({
    name: "kitchens",
    type: "base",
    listRule: "@request.auth.id != '' && ownerId = @request.auth.id",
    viewRule: "@request.auth.id != '' && ownerId = @request.auth.id",
    createRule: null,
    updateRule: null,
    deleteRule: null,
    fields: [
      {
        name: "name",
        type: "text",
        required: true,
        min: 1,
        max: 80,
      },
      {
        name: "ownerId",
        type: "relation",
        required: true,
        collectionId: users.id,
        maxSelect: 1,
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
  kitchens.addIndex("idx_kitchens_owner", false, "ownerId", "");
  app.save(kitchens);

  const members = new Collection({
    name: "kitchen_members",
    type: "base",
    listRule: "@request.auth.id != '' && userId = @request.auth.id",
    viewRule: "@request.auth.id != '' && userId = @request.auth.id",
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
        name: "userId",
        type: "relation",
        required: true,
        collectionId: users.id,
        maxSelect: 1,
      },
      {
        name: "role",
        type: "select",
        required: true,
        maxSelect: 1,
        values: ["OWNER", "ADMIN", "MEMBER"],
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
  members.addIndex("idx_kitchen_member_unique", true, "kitchenId, userId", "");
  members.addIndex("idx_kitchen_member_user", false, "userId", "");
  app.save(members);

  const recovery = new Collection({
    name: "recovery_codes",
    type: "base",
    listRule: null,
    viewRule: null,
    createRule: null,
    updateRule: null,
    deleteRule: null,
    fields: [
      {
        name: "userId",
        type: "relation",
        required: true,
        collectionId: users.id,
        maxSelect: 1,
      },
      {
        name: "codeHash",
        type: "text",
        required: true,
        hidden: true,
        min: 64,
        max: 64,
        pattern: "^[a-f0-9]{64}$",
      },
      {
        name: "expiresAt",
        type: "date",
        required: true,
      },
      {
        name: "usedAt",
        type: "date",
      },
      {
        name: "created",
        type: "autodate",
        onCreate: true,
      },
    ],
  });
  recovery.addIndex("idx_recovery_code_hash_unique", true, "codeHash", "");
  recovery.addIndex("idx_recovery_user", false, "userId", "");
  app.save(recovery);
}, (app) => {
  for (const name of ["recovery_codes", "kitchen_members", "kitchens"]) {
    try {
      app.delete(app.findCollectionByNameOrId(name));
    } catch (_) {
      // The collection was already absent.
    }
  }

  const users = app.findCollectionByNameOrId("users");
  users.removeIndex("idx_users_username_unique");
  users.removeIndex("idx_users_phone_unique");
  users.removeIndex("idx_users_public_code_unique");
  users.fields.removeByName("username");
  users.fields.removeByName("phone");
  users.fields.removeByName("publicCode");
  users.fields.getByName("email").required = true;
  users.fields.getByName("password").min = 8;
  users.passwordAuth.identityFields = ["email"];
  users.createRule = "";
  users.updateRule = "id = @request.auth.id";
  users.deleteRule = "id = @request.auth.id";
  app.save(users);
});
