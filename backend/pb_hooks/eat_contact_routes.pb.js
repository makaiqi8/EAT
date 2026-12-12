/// <reference path="../pb_data/types.d.ts" />

routerAdd("POST", "/api/eat/contacts/search", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_contact_utils.js");
  const body = e.requestInfo().body || {};
  if (!utils.validCode(body.publicCode)) return utils.error(e, 400, "用户标识码格式无效。");
  const user = utils.findByPublicCode(e.app, body.publicCode);
  if (!user) return utils.error(e, 404, "未找到该用户。");
  if (user.id === e.auth.id) return utils.error(e, 400, "这是你自己的用户标识码。");
  return e.json(200, utils.publicUser(user));
});

routerAdd("POST", "/api/eat/contacts/requests", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_contact_utils.js");
  const body = e.requestInfo().body || {};
  if (!utils.validCode(body.publicCode)) return utils.error(e, 400, "用户标识码格式无效。");
  const target = utils.findByPublicCode(e.app, body.publicCode);
  if (!target) return utils.error(e, 404, "未找到该用户。");
  if (target.id === e.auth.id) return utils.error(e, 400, "不能添加自己为联系人。");
  let contact;
  try {
    e.app.runInTransaction((txApp) => {
      if (utils.findByPair(txApp, e.auth.id, target.id)) throw new Error("contact already exists");
      contact = new Record(txApp.findCollectionByNameOrId("contacts"));
      contact.set("requesterId", e.auth.id);
      contact.set("addresseeId", target.id);
      contact.set("pairKey", utils.pairKey(e.auth.id, target.id));
      contact.set("status", "PENDING");
      txApp.save(contact);
    });
  } catch (_) {
    return utils.error(e, 409, "已存在联系人或待处理请求。");
  }
  return e.json(200, utils.serializeContact(e.app, contact, e.auth.id));
});

routerAdd("GET", "/api/eat/contacts", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_contact_utils.js");
  const records = e.app.findRecordsByFilter(
    "contacts", "requesterId = {:userId} || addresseeId = {:userId}", "-created", 0, 0, { userId: e.auth.id },
  );
  return e.json(200, { items: records.map((record) => utils.serializeContact(e.app, record, e.auth.id)).filter(Boolean) });
});

routerAdd("POST", "/api/eat/contacts/requests/{contactId}/accept", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_contact_utils.js");
  let contact;
  try {
    e.app.runInTransaction((txApp) => {
      contact = txApp.findRecordById("contacts", e.request.pathValue("contactId"));
      if (contact.getString("addresseeId") !== e.auth.id || contact.getString("status") !== "PENDING") {
        throw new Error("contact request unavailable");
      }
      contact.set("status", "ACCEPTED");
      txApp.save(contact);
    });
  } catch (_) {
    return utils.error(e, 404, "联系人请求不存在或已处理。");
  }
  return e.json(200, utils.serializeContact(e.app, contact, e.auth.id));
});

routerAdd("POST", "/api/eat/contacts/requests/{contactId}/reject", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_contact_utils.js");
  try {
    e.app.runInTransaction((txApp) => {
      const contact = txApp.findRecordById("contacts", e.request.pathValue("contactId"));
      const participant = contact.getString("requesterId") === e.auth.id || contact.getString("addresseeId") === e.auth.id;
      if (!participant || contact.getString("status") !== "PENDING") throw new Error("contact request unavailable");
      txApp.delete(contact);
    });
  } catch (_) {
    return utils.error(e, 404, "联系人请求不存在或已处理。");
  }
  return e.json(200, { deleted: true });
});
