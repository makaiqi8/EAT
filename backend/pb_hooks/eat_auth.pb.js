/// <reference path="../pb_data/types.d.ts" />

routerAdd("POST", "/api/eat/auth/register", (e) => {
  const utils = require(__hooks + "/eat_auth_utils.js");
  const body = e.requestInfo().body || {};
  const phone = utils.normalizePhone(body.phone);
  const password = typeof body.password === "string" ? body.password : "";
  const passwordConfirm = typeof body.passwordConfirm === "string" ? body.passwordConfirm : "";

  if (!phone) {
    return e.json(400, utils.error("手机号格式无效。"));
  }
  if (password.length < 10 || password.length > 71 || password !== passwordConfirm) {
    return e.json(400, utils.error("密码需为 10～71 个字符，且两次输入一致。"));
  }

  let user;
  let kitchen;
  let recovery;
  try {
    e.app.runInTransaction((txApp) => {
      if (utils.findByData(txApp, "users", "username", phone)
        || utils.findByData(txApp, "users", "phone", phone)) {
        throw new Error("duplicate normalized phone");
      }

      const users = txApp.findCollectionByNameOrId("users");
      user = new Record(users);
      user.set("username", phone);
      user.set("phone", phone);
      user.set("publicCode", utils.newPublicCode(txApp));
      user.set("name", typeof body.nickname === "string" ? body.nickname.trim().slice(0, 80) : "");
      user.set("email", "");
      user.set("emailVisibility", false);
      user.set("verified", false);
      user.setPassword(password);
      txApp.save(user);

      const kitchens = txApp.findCollectionByNameOrId("kitchens");
      kitchen = new Record(kitchens);
      kitchen.set("name", "我的厨房");
      kitchen.set("ownerId", user.id);
      kitchen.set("visibility", "PRIVATE");
      txApp.save(kitchen);

      const members = txApp.findCollectionByNameOrId("kitchen_members");
      const member = new Record(members);
      member.set("kitchenId", kitchen.id);
      member.set("userId", user.id);
      member.set("role", "OWNER");
      txApp.save(member);

      recovery = utils.createRecovery(txApp, user.id);
    });
  } catch (_) {
    return e.json(400, utils.error("注册失败，请检查手机号是否已注册。"));
  }

  let token;
  try {
    token = user.newAuthToken();
  } catch (_) {
    return e.json(500, { status: 500, message: "账号已创建，请改用登录流程。", data: {} });
  }

  return e.json(201, {
    token,
    user: {
      id: user.id,
      publicCode: user.getString("publicCode"),
      phone,
    },
    defaultKitchen: {
      id: kitchen.id,
      name: kitchen.getString("name"),
      ownerId: user.id,
      visibility: "PRIVATE",
    },
    recoveryCode: recovery.code,
  });
});

routerAdd("POST", "/api/eat/auth/recovery-token", (e) => {
  const utils = require(__hooks + "/eat_auth_utils.js");
  const body = e.requestInfo().body || {};
  const phone = utils.normalizePhone(body.phone);
  const code = typeof body.recoveryCode === "string" ? body.recoveryCode.trim() : "";
  if (!phone || !/^[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{32}$/.test(code)) {
    return e.json(400, utils.error("恢复码无效或已过期。"));
  }

  let resetToken;
  let rotated;
  try {
    const user = utils.findByData(e.app, "users", "username", phone);
    if (!user) {
      throw new Error("recovery rejected");
    }

    const codeHash = $security.sha256(code);
    const candidate = e.app.findFirstRecordByFilter(
      "recovery_codes",
      "userId = {:userId} && codeHash = {:codeHash}",
      { userId: user.id, codeHash },
    );
    if (!utils.validRecovery(candidate, new DateTime())) {
      throw new Error("recovery rejected");
    }

    e.app.runInTransaction((txApp) => {
      const current = txApp.findRecordById("recovery_codes", candidate.id);
      if (!utils.validRecovery(current, new DateTime())) {
        throw new Error("recovery rejected");
      }
      current.set("usedAt", new DateTime().string());
      txApp.save(current);
      rotated = utils.createRecovery(txApp, user.id);
    });
    resetToken = user.newPasswordResetToken();
  } catch (_) {
    return e.json(400, utils.error("恢复码无效或已过期。"));
  }

  return e.json(200, {
    resetToken,
    newRecoveryCode: rotated.code,
  });
});


for (const collection of ["users", "kitchens", "kitchen_members", "recipes"]) {
  onRecordsListRequest((e) => {
    if (!e.auth) {
      return e.unauthorizedError("需要登录后继续。", {});
    }
    e.next();
  }, collection);

  onRecordViewRequest((e) => {
    if (!e.auth) {
      return e.unauthorizedError("需要登录后继续。", {});
    }
    e.next();
  }, collection);
}


onRecordUpdateRequest((e) => {
  const body = e.requestInfo().body || {};
  const protectedFields = [
    "id",
    "username",
    "phone",
    "publicCode",
    "email",
    "emailVisibility",
    "verified",
    "tokenKey",
  ];
  for (const field of protectedFields) {
    if (Object.prototype.hasOwnProperty.call(body, field)) {
      return e.forbiddenError("账号标识与认证字段不能通过此接口修改。", {});
    }
  }
  e.next();
}, "users");


onRecordUpdateRequest((e) => {
  const body = e.requestInfo().body || {};
  for (const field of ["kitchenId", "createdBy"]) {
    if (Object.prototype.hasOwnProperty.call(body, field)) {
      return e.forbiddenError("菜谱归属不能通过此接口修改。", {});
    }
  }
  e.next();
}, "recipes");
