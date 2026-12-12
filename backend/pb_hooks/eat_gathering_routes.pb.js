/// <reference path="../pb_data/types.d.ts" />

routerAdd("POST", "/api/eat/gatherings", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_gathering_utils.js");
  const contacts = require(__hooks + "/eat_contact_utils.js");
  const body = e.requestInfo().body || {};
  const title = typeof body.title === "string" ? body.title.trim() : "";
  const inviteeIds = Array.isArray(body.inviteeIds) ? [...new Set(body.inviteeIds.filter((id) => typeof id === "string" && id))] : [];
  if (!title || title.length > 80 || !["PRIVATE", "CONTACTS", "PUBLIC"].includes(body.visibility) || inviteeIds.includes(e.auth.id)) {
    return utils.error(e, 400, "聚会标题、公开范围或邀请人无效。");
  }
  let gathering;
  try {
    e.app.runInTransaction((txApp) => {
      const kitchens = txApp.findRecordsByFilter("kitchens", "ownerId = {:hostId}", "created", 1, 0, { hostId: e.auth.id });
      if (!kitchens.length) throw new Error("host kitchen missing");
      for (const userId of inviteeIds) {
        txApp.findRecordById("users", userId);
        if (!contacts.areContacts(txApp, e.auth.id, userId)) throw new Error("not a confirmed contact");
      }
      gathering = new Record(txApp.findCollectionByNameOrId("gatherings"));
      gathering.set("hostId", e.auth.id);
      gathering.set("kitchenId", kitchens[0].id);
      gathering.set("title", title);
      gathering.set("visibility", body.visibility);
      gathering.set("status", "ACTIVE");
      gathering.set("inviteCode", utils.newInviteCode(txApp));
      gathering.set("startsAt", new DateTime().string());
      gathering.set("endsAt", "");
      txApp.save(gathering);
      const memberIds = [e.auth.id, ...inviteeIds];
      for (const userId of memberIds) {
        const member = new Record(txApp.findCollectionByNameOrId("gathering_members"));
        member.set("gatheringId", gathering.id);
        member.set("userId", userId);
        member.set("role", userId === e.auth.id ? "HOST" : "PARTICIPANT");
        member.set("status", "ACTIVE");
        txApp.save(member);
      }
    });
  } catch (_) {
    return utils.error(e, 400, "只能邀请已确认联系人，未创建聚会。");
  }
  return e.json(200, utils.serializeGathering(e.app, gathering, e.auth.id));
});

routerAdd("GET", "/api/eat/gatherings", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_gathering_utils.js");
  const memberships = e.app.findRecordsByFilter("gathering_members", "userId = {:userId} && status = 'ACTIVE'", "-created", 0, 0, { userId: e.auth.id });
  const items = [];
  for (const membership of memberships) {
    const gathering = utils.findGathering(e.app, membership.getString("gatheringId"));
    if (gathering) items.push(utils.serializeGathering(e.app, gathering, e.auth.id));
  }
  return e.json(200, { items });
});

routerAdd("GET", "/api/eat/gatherings/{gatheringId}", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_gathering_utils.js");
  const gathering = utils.findGathering(e.app, e.request.pathValue("gatheringId"));
  if (!gathering || !utils.canView(e.app, gathering, e.auth.id)) return utils.error(e, 404, "聚会不存在或无权查看。");
  return e.json(200, utils.serializeGathering(e.app, gathering, e.auth.id));
});

routerAdd("POST", "/api/eat/gatherings/join", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_gathering_utils.js");
  const contacts = require(__hooks + "/eat_contact_utils.js");
  const code = contacts.normalizeCode((e.requestInfo().body || {}).inviteCode);
  if (!contacts.validCode(code)) return utils.error(e, 400, "聚会邀请码无效。");
  let gathering;
  try {
    gathering = e.app.findFirstRecordByData("gatherings", "inviteCode", code);
  } catch (_) {
    return utils.error(e, 404, "聚会邀请码不存在。");
  }
  try {
    e.app.runInTransaction((txApp) => {
      gathering = txApp.findRecordById("gatherings", gathering.id);
      if (gathering.getString("status") !== "ACTIVE") throw new Error("gathering ended");
      let member = utils.memberRecord(txApp, gathering.id, e.auth.id);
      if (member) {
        if (member.getString("status") !== "ACTIVE") {
          member.set("status", "ACTIVE");
          txApp.save(member);
        }
      } else {
        member = new Record(txApp.findCollectionByNameOrId("gathering_members"));
        member.set("gatheringId", gathering.id);
        member.set("userId", e.auth.id);
        member.set("role", "PARTICIPANT");
        member.set("status", "ACTIVE");
        txApp.save(member);
      }
    });
  } catch (error) {
    const ended = String(error).includes("gathering ended");
    return utils.error(e, ended ? 409 : 400, ended ? "聚会已结束，不能加入。" : "加入聚会失败。");
  }
  return e.json(200, utils.serializeGathering(e.app, gathering, e.auth.id));
});

routerAdd("POST", "/api/eat/gatherings/{gatheringId}/leave", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_gathering_utils.js");
  let gathering = utils.findGathering(e.app, e.request.pathValue("gatheringId"));
  if (!gathering) return utils.error(e, 404, "聚会不存在。");
  if (gathering.getString("status") !== "ACTIVE") return utils.error(e, 409, "聚会已结束，历史记录只读。");
  try {
    e.app.runInTransaction((txApp) => {
      const member = utils.memberRecord(txApp, gathering.id, e.auth.id);
      if (!member || member.getString("status") !== "ACTIVE" || member.getString("role") !== "PARTICIPANT") {
        throw new Error("not a participant");
      }
      member.set("status", "LEFT");
      txApp.save(member);
    });
  } catch (_) {
    return utils.error(e, 404, "不是可退出的聚会参与者。");
  }
  return e.json(200, utils.serializeGathering(e.app, gathering, e.auth.id));
});

routerAdd("POST", "/api/eat/gatherings/{gatheringId}/end", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_gathering_utils.js");
  let gathering = utils.findGathering(e.app, e.request.pathValue("gatheringId"));
  if (!gathering || gathering.getString("hostId") !== e.auth.id) return utils.error(e, 404, "聚会不存在或无权结束。");
  if (gathering.getString("status") !== "ACTIVE") return utils.error(e, 409, "聚会已经结束。");
  e.app.runInTransaction((txApp) => {
    gathering = txApp.findRecordById("gatherings", gathering.id);
    if (gathering.getString("status") !== "ACTIVE") throw new Error("gathering ended");
    gathering.set("status", "ENDED");
    gathering.set("endsAt", new DateTime().string());
    txApp.save(gathering);
  });
  return e.json(200, utils.serializeGathering(e.app, gathering, e.auth.id));
});

routerAdd("PATCH", "/api/eat/gatherings/{gatheringId}", (e) => {
  if (!e.auth) return e.unauthorizedError("需要登录后继续。", {});
  const utils = require(__hooks + "/eat_gathering_utils.js");
  const gathering = utils.findGathering(e.app, e.request.pathValue("gatheringId"));
  if (!gathering || gathering.getString("hostId") !== e.auth.id) return utils.error(e, 404, "聚会不存在或无权修改。");
  if (gathering.getString("status") !== "ACTIVE") return utils.error(e, 409, "聚会已结束，历史记录只读。");
  const body = e.requestInfo().body || {};
  const title = typeof body.title === "string" ? body.title.trim() : "";
  if (!title || title.length > 80 || !["PRIVATE", "CONTACTS", "PUBLIC"].includes(body.visibility)) {
    return utils.error(e, 400, "聚会标题或公开范围无效。");
  }
  gathering.set("title", title);
  gathering.set("visibility", body.visibility);
  e.app.save(gathering);
  return e.json(200, utils.serializeGathering(e.app, gathering, e.auth.id));
});
