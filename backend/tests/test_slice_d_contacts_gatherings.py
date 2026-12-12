import json
import secrets
import unittest

from test_slice_a import PocketBaseServer


class SliceDContactsGatheringsIntegrationTest(unittest.TestCase):
    def setUp(self):
        self.server = PocketBaseServer()
        self.password = "D!" + secrets.token_urlsafe(18)
        self.host = self.register("13900000001")
        self.guest = self.register("13900000002")
        self.outsider = self.register("13900000003")

    def tearDown(self):
        self.server.stop()

    def register(self, phone):
        status, body = self.server.request("POST", "/api/eat/auth/register", {
            "phone": phone, "password": self.password, "passwordConfirm": self.password, "nickname": "用户" + phone[-2:],
        })
        self.assertEqual(201, status, body)
        return body

    def request_contact(self, account, code):
        return self.server.request("POST", "/api/eat/contacts/requests", {
            "publicCode": code,
        }, token=account["token"])

    def make_contacts(self, a, b):
        status, pending = self.request_contact(a, b["user"]["publicCode"])
        self.assertEqual(200, status, pending)
        status, accepted = self.server.request(
            "POST", f"/api/eat/contacts/requests/{pending['id']}/accept", {}, token=b["token"],
        )
        self.assertEqual(200, status, accepted)
        return accepted

    def create_gathering(self, host, invitee_ids, visibility="PRIVATE", title="周末聚餐"):
        return self.server.request("POST", "/api/eat/gatherings", {
            "title": title, "inviteeIds": invitee_ids, "visibility": visibility,
        }, token=host["token"])

    def setup_gathering_orders(self):
        self.member_a = self.guest
        self.member_b = self.outsider
        self.outsider = self.register("13900000004")
        self.make_contacts(self.host, self.member_a)
        self.make_contacts(self.host, self.member_b)
        status, self.gathering = self.create_gathering(self.host, [
            self.member_a["user"]["id"], self.member_b["user"]["id"],
        ])
        self.assertEqual(200, status, self.gathering)
        self.gathering_id = self.gathering["id"]
        self.kitchen_id = self.gathering["kitchenId"]

    def create_recipe(self, title, status="PUBLISHED", visibility="GATHERING", token=None, kitchen_id=None, **fields):
        payload = {"title": title, "description": "家常菜", "status": status, "visibility": visibility}
        payload.update(fields)
        response_status, body = self.server.request(
            "POST", f"/api/eat/kitchens/{kitchen_id or self.kitchen_id}/recipes", payload,
            token=token or self.host["token"],
        )
        self.assertEqual(200, response_status, body)
        return body

    def submit_gathering(self, account, items, operation):
        return self.server.request("POST", f"/api/eat/gatherings/{self.gathering_id}/order-batches", {
            "clientOpId": operation, "items": items,
        }, token=account["token"])

    def test_gathering_recipes_only_expose_host_published_gathering_scope(self):
        self.setup_gathering_orders()
        visible = self.create_recipe("聚会菜")
        self.create_recipe("私藏菜", visibility="PRIVATE")
        self.create_recipe("下架聚会菜", status="HIDDEN")
        status, listed = self.server.request("GET", f"/api/eat/gatherings/{self.gathering_id}/recipes", token=self.member_a["token"])
        self.assertEqual(200, status, listed)
        self.assertEqual([visible["id"]], [item["id"] for item in listed["items"]])
        status, _ = self.server.request("POST", f"/api/eat/kitchens/{self.kitchen_id}/recipes", {
            "title": "越权菜", "status": "PUBLISHED", "visibility": "GATHERING",
        }, token=self.member_a["token"])
        self.assertIn(status, (400, 403, 404))
        status, _ = self.server.request("PATCH", f"/api/eat/recipes/{visible['id']}", {"title": "越权"}, token=self.member_a["token"])
        self.assertIn(status, (400, 403, 404))
        status, _ = self.server.request("GET", f"/api/eat/gatherings/{self.gathering_id}/recipes", token=self.outsider["token"])
        self.assertEqual(404, status)

    def test_each_member_has_independent_order_and_batches(self):
        self.setup_gathering_orders()
        recipe = self.create_recipe("聚会菜")
        item = {"recipeId": recipe["id"], "quantity": 2, "specSnapshot": "小份"}
        status, first = self.submit_gathering(self.member_a, [item], "gathering-a-0001")
        self.assertEqual(200, status, first)
        status, second = self.submit_gathering(self.member_a, [dict(item, quantity=1, specSnapshot="大份")], "gathering-a-0002")
        self.assertEqual(200, status, second)
        self.assertEqual(first["id"], second["id"])
        self.assertEqual([1, 2], [batch["batchNumber"] for batch in second["batches"]])
        status, other = self.submit_gathering(self.member_b, [item], "gathering-b-0001")
        self.assertEqual(200, status, other)
        self.assertNotEqual(first["id"], other["id"])
        status, replay = self.submit_gathering(self.member_a, [dict(item, quantity=9)], "gathering-a-0002")
        self.assertEqual(200, status, replay)
        self.assertEqual(2, len(replay["batches"]))
        self.assertEqual(second["batches"][1]["id"], replay["batches"][1]["id"])
        with self.server.db() as db:
            self.assertEqual(2, db.execute("SELECT COUNT(*) FROM orders").fetchone()[0])
            self.assertEqual(3, db.execute("SELECT COUNT(*) FROM order_batches").fetchone()[0])

    def test_contact_confirmation_and_privacy(self):
        status, found = self.server.request("POST", "/api/eat/contacts/search", {
            "publicCode": self.guest["user"]["publicCode"],
        }, token=self.host["token"])
        self.assertEqual(200, status, found)
        self.assertEqual(self.guest["user"]["id"], found["userId"])
        self.assertEqual(set(found), {"userId", "publicCode", "nickname"})
        status, pending = self.request_contact(self.host, self.guest["user"]["publicCode"])
        self.assertEqual(200, status, pending)
        self.assertEqual(("PENDING", "OUTGOING"), (pending["status"], pending["direction"]))
        status, accepted = self.server.request(
            "POST", f"/api/eat/contacts/requests/{pending['id']}/accept", {}, token=self.guest["token"],
        )
        self.assertEqual(200, status, accepted)
        self.assertEqual("ACCEPTED", accepted["status"])
        status, items = self.server.request("GET", "/api/eat/contacts", token=self.host["token"])
        self.assertEqual(200, status)
        self.assertEqual(["ACCEPTED"], [item["status"] for item in items["items"]])
        self.assertEqual(["CONTACT"], [item["direction"] for item in items["items"]])
        self.assertNotIn("phone", json.dumps(items))

    def test_contact_duplicates_authorization_reject_and_retry(self):
        status, _ = self.server.request("POST", "/api/eat/contacts/search", {
            "publicCode": self.host["user"]["publicCode"],
        }, token=self.host["token"])
        self.assertEqual(400, status)
        status, _ = self.request_contact(self.host, self.host["user"]["publicCode"])
        self.assertEqual(400, status)
        status, pending = self.request_contact(self.host, self.guest["user"]["publicCode"])
        self.assertEqual(200, status, pending)
        status, _ = self.request_contact(self.guest, self.host["user"]["publicCode"])
        self.assertEqual(409, status)
        status, _ = self.server.request(
            "POST", f"/api/eat/contacts/requests/{pending['id']}/accept", {}, token=self.host["token"],
        )
        self.assertEqual(404, status)
        status, _ = self.server.request(
            "POST", f"/api/eat/contacts/requests/{pending['id']}/accept", {}, token=self.outsider["token"],
        )
        self.assertEqual(404, status)
        status, rejected = self.server.request(
            "POST", f"/api/eat/contacts/requests/{pending['id']}/reject", {}, token=self.guest["token"],
        )
        self.assertEqual(200, status, rejected)
        self.assertTrue(rejected["deleted"])
        for account in (self.host, self.guest):
            status, items = self.server.request("GET", "/api/eat/contacts", token=account["token"])
            self.assertEqual(200, status)
            self.assertEqual([], items["items"])
        status, _ = self.request_contact(self.host, self.guest["user"]["publicCode"])
        self.assertEqual(200, status)

    def test_contact_search_rate_limit_and_independent_login_bucket(self):
        statuses = []
        for _ in range(21):
            status, _ = self.server.request("POST", "/api/eat/contacts/search", {
                "publicCode": self.guest["user"]["publicCode"],
            }, token=self.host["token"])
            statuses.append(status)
        self.assertEqual([200] * 20 + [429], statuses)
        status, _ = self.server.request("POST", "/api/collections/users/auth-with-password", {
            "identity": self.host["user"]["phone"], "identityField": "username", "password": self.password,
        })
        self.assertEqual(200, status)


    def test_create_invites_only_confirmed_contacts_and_rolls_back(self):
        self.make_contacts(self.host, self.guest)
        status, gathering = self.create_gathering(self.host, [self.guest["user"]["id"]])
        self.assertEqual(200, status, gathering)
        self.assertEqual(["HOST", "PARTICIPANT"], [member["role"] for member in gathering["members"]])
        with self.server.db() as db:
            count = db.execute("SELECT COUNT(*) FROM kitchen_members WHERE userId = ? AND kitchenId = ?",
                (self.guest["user"]["id"], gathering["kitchenId"])).fetchone()[0]
        self.assertEqual(0, count)
        status, _ = self.create_gathering(self.host, [self.guest["user"]["id"], self.outsider["user"]["id"]])
        self.assertIn(status, (400, 409))
        with self.server.db() as db:
            self.assertEqual(1, db.execute("SELECT COUNT(*) FROM gatherings").fetchone()[0])

    def test_invite_join_is_idempotent_and_leave_can_rejoin(self):
        status, gathering = self.create_gathering(self.host, [])
        self.assertEqual(200, status, gathering)
        path = "/api/eat/gatherings/join"
        status, joined = self.server.request("POST", path, {"inviteCode": gathering["inviteCode"]}, token=self.guest["token"])
        self.assertEqual(200, status, joined)
        self.assertEqual("PARTICIPANT", joined["members"][-1]["role"])
        status, replay = self.server.request("POST", path, {"inviteCode": gathering["inviteCode"]}, token=self.guest["token"])
        self.assertEqual(200, status, replay)
        self.assertEqual(2, len(replay["members"]))
        status, _ = self.server.request("POST", f"/api/eat/gatherings/{gathering['id']}/leave", {}, token=self.guest["token"])
        self.assertEqual(200, status)
        with self.server.db() as db:
            status_value = db.execute("SELECT status FROM gathering_members WHERE gatheringId = ? AND userId = ?",
                (gathering["id"], self.guest["user"]["id"])).fetchone()[0]
            kitchen_count = db.execute("SELECT COUNT(*) FROM kitchen_members WHERE userId = ? AND kitchenId = ?",
                (self.guest["user"]["id"], gathering["kitchenId"])).fetchone()[0]
        self.assertEqual("LEFT", status_value)
        self.assertEqual(0, kitchen_count)
        status, rejoined = self.server.request("POST", path, {"inviteCode": gathering["inviteCode"]}, token=self.guest["token"])
        self.assertEqual(200, status, rejoined)
        self.assertEqual(2, len(rejoined["members"]))
        statuses = [self.server.request("POST", path, {"inviteCode": gathering["inviteCode"]}, token=self.guest["token"])[0] for _ in range(8)]
        self.assertEqual([200] * 7 + [429], statuses)
        status, _ = self.server.request("POST", "/api/collections/users/auth-with-password", {
            "identity": self.guest["user"]["phone"], "identityField": "username", "password": self.password,
        })
        self.assertEqual(200, status)

    def test_host_end_makes_lifecycle_read_only(self):
        status, gathering = self.create_gathering(self.host, [])
        self.assertEqual(200, status, gathering)
        status, ended = self.server.request("POST", f"/api/eat/gatherings/{gathering['id']}/end", {}, token=self.host["token"])
        self.assertEqual(200, status, ended)
        self.assertEqual("ENDED", ended["status"])
        self.assertTrue(ended["endsAt"])
        status, _ = self.server.request("POST", "/api/eat/gatherings/join", {"inviteCode": gathering["inviteCode"]}, token=self.guest["token"])
        self.assertEqual(409, status)
        status, _ = self.server.request("POST", f"/api/eat/gatherings/{gathering['id']}/leave", {}, token=self.guest["token"])
        self.assertEqual(409, status)
        status, _ = self.server.request("PATCH", f"/api/eat/gatherings/{gathering['id']}", {
            "title": "不能修改", "visibility": "PUBLIC",
        }, token=self.host["token"])
        self.assertEqual(409, status)

    def test_gathering_visibility_without_member_or_invite_leak(self):
        status, gathering = self.create_gathering(self.host, [])
        self.assertEqual(200, status, gathering)
        detail = f"/api/eat/gatherings/{gathering['id']}"
        status, _ = self.server.request("GET", detail, token=self.outsider["token"])
        self.assertEqual(404, status)
        self.make_contacts(self.host, self.guest)
        status, _ = self.server.request("PATCH", detail, {"title": gathering["title"], "visibility": "CONTACTS"}, token=self.host["token"])
        self.assertEqual(200, status)
        status, contact_view = self.server.request("GET", detail, token=self.guest["token"])
        self.assertEqual(200, status, contact_view)
        self.assertEqual("", contact_view["inviteCode"])
        self.assertEqual([], contact_view["members"])
        status, _ = self.server.request("PATCH", detail, {"title": gathering["title"], "visibility": "PUBLIC"}, token=self.host["token"])
        self.assertEqual(200, status)
        status, public_view = self.server.request("GET", detail, token=self.outsider["token"])
        self.assertEqual(200, status, public_view)
        self.assertEqual("", public_view["inviteCode"])
        self.assertEqual([], public_view["members"])
        status, listed = self.server.request("GET", "/api/eat/gatherings", token=self.outsider["token"])
        self.assertEqual(200, status)
        self.assertEqual([], listed["items"])



    def test_all_active_members_see_all_orders_but_only_host_manages(self):
        self.setup_gathering_orders()
        recipe = self.create_recipe("聚会菜")
        status, order_a = self.submit_gathering(self.member_a, [{"recipeId": recipe["id"], "quantity": 1}], "visibility-a-001")
        self.assertEqual(200, status, order_a)
        status, order_b = self.submit_gathering(self.member_b, [{"recipeId": recipe["id"], "quantity": 2}], "visibility-b-001")
        self.assertEqual(200, status, order_b)
        for account in (self.host, self.member_a, self.member_b):
            status, listed = self.server.request("GET", f"/api/eat/gatherings/{self.gathering_id}/orders", token=account["token"])
            self.assertEqual(200, status, listed)
            self.assertEqual({order_a["id"], order_b["id"]}, {order["id"] for order in listed["items"]})
            self.assertNotIn("phone", json.dumps(listed))
        item_b = order_b["batches"][0]["items"][0]
        unauthorized = [
            ("POST", f"/api/eat/orders/{order_b['id']}/status", {"status": "ACCEPTED"}),
            ("POST", f"/api/eat/order-items/{item_b['id']}/cancellation", {"cancelled": True}),
            ("PATCH", f"/api/eat/order-items/{item_b['id']}", {"quantity": 3}),
            ("DELETE", f"/api/eat/order-items/{item_b['id']}", None),
            ("POST", f"/api/eat/gatherings/{self.gathering_id}/orders/bulk", {"orderIds": [order_b["id"]], "status": "COMPLETED"}),
        ]
        for method, path, body in unauthorized:
            status, _ = self.server.request(method, path, body, token=self.member_a["token"])
            self.assertIn(status, (400, 403, 404), path)
        status, changed = self.server.request("POST", f"/api/eat/orders/{order_b['id']}/status", {"status": "ACCEPTED"}, token=self.host["token"])
        self.assertEqual(200, status, changed)
        status, changed = self.server.request("PATCH", f"/api/eat/order-items/{item_b['id']}", {"quantity": 3}, token=self.host["token"])
        self.assertEqual(200, status, changed)
        self.assertEqual(3, changed["batches"][0]["items"][0]["quantity"])

        kitchen_admin = self.register("13900000005")
        with self.server.db() as db:
            db.execute("INSERT INTO kitchen_members (id,kitchenId,userId,role,created,updated) VALUES (?,?,?,?,?,?)",
                ("kitchenadmin001", self.kitchen_id, kitchen_admin["user"]["id"], "ADMIN", "2026-01-01 00:00:00.000Z", "2026-01-01 00:00:00.000Z"))
        status, kitchen_orders = self.server.request("GET", f"/api/eat/kitchens/{self.kitchen_id}/orders", token=kitchen_admin["token"])
        self.assertEqual(200, status)
        self.assertFalse({order_a["id"], order_b["id"]} & {order["id"] for order in kitchen_orders["items"]})
        status, _ = self.server.request("POST", f"/api/eat/kitchens/{self.kitchen_id}/orders/bulk", {
            "orderIds": [order_b["id"]], "status": "CANCELLED",
        }, token=kitchen_admin["token"])
        self.assertIn(status, (400, 409))
        status, gathering_order = self.server.request("GET", f"/api/eat/gatherings/{self.gathering_id}/orders", token=self.host["token"])
        self.assertNotEqual("CANCELLED", [o for o in gathering_order["items"] if o["id"] == order_b["id"]][0]["status"])



    def test_invalid_gathering_item_rolls_back_and_required_recipe_is_enforced(self):
        self.setup_gathering_orders()
        visible = self.create_recipe("普通菜")
        private = self.create_recipe("私藏菜", visibility="PRIVATE")
        hidden = self.create_recipe("下架菜", status="HIDDEN")
        own = self.create_recipe("参与者自己的菜", token=self.member_a["token"], kitchen_id=self.member_a["defaultKitchen"]["id"])
        invalid = [
            [private["id"], visible["id"]],
            [hidden["id"], visible["id"]],
            [own["id"], visible["id"]],
        ]
        for index, recipe_ids in enumerate(invalid):
            before = self.table_counts()
            status, _ = self.submit_gathering(self.member_a, [{"recipeId": rid, "quantity": 1} for rid in recipe_ids], f"invalid-source-{index}")
            self.assertIn(status, (400, 404))
            self.assertEqual(before, self.table_counts())
        before = self.table_counts()
        status, _ = self.submit_gathering(self.member_a, [{"recipeId": visible["id"], "quantity": 0}], "invalid-quantity-1")
        self.assertEqual(400, status)
        self.assertEqual(before, self.table_counts())
        required = self.create_recipe("必点菜", mustOrder=True)
        status, _ = self.submit_gathering(self.member_a, [{"recipeId": visible["id"], "quantity": 1}], "required-missing-1")
        self.assertEqual(409, status)
        status, order = self.submit_gathering(self.member_a, [
            {"recipeId": visible["id"], "quantity": 1}, {"recipeId": required["id"], "quantity": 1},
        ], "required-present-1")
        self.assertEqual(200, status, order)
        status, _ = self.submit_gathering(self.host, [{"recipeId": visible["id"], "quantity": 1}], "required-host-0001")
        self.assertEqual(200, status)
        with self.server.db() as db:
            db.execute("INSERT INTO kitchen_members (id,kitchenId,userId,role,created,updated) VALUES (?,?,?,?,?,?)",
                ("kitchenmember01", self.kitchen_id, self.member_a["user"]["id"], "MEMBER", "2026-01-01 00:00:00.000Z", "2026-01-01 00:00:00.000Z"))
        kitchen_recipe = self.create_recipe("厨房独立菜", visibility="KITCHEN")
        status, _ = self.server.request("POST", f"/api/eat/kitchens/{self.kitchen_id}/order-batches", {
            "clientOpId": "kitchen-independent-1", "items": [{"recipeId": kitchen_recipe["id"], "quantity": 1}],
        }, token=self.member_a["token"])
        self.assertEqual(200, status)

    def test_ended_gathering_is_read_only_and_left_member_cannot_read(self):
        self.setup_gathering_orders()
        recipe = self.create_recipe("聚会菜")
        status, order = self.submit_gathering(self.member_a, [{"recipeId": recipe["id"], "quantity": 1}], "readonly-a-0001")
        self.assertEqual(200, status, order)
        item = order["batches"][0]["items"][0]
        status, _ = self.server.request("POST", f"/api/eat/gatherings/{self.gathering_id}/leave", {}, token=self.member_b["token"])
        self.assertEqual(200, status)
        status, _ = self.server.request("POST", f"/api/eat/gatherings/{self.gathering_id}/end", {}, token=self.host["token"])
        self.assertEqual(200, status)
        writes = [
            ("POST", f"/api/eat/gatherings/{self.gathering_id}/order-batches", {"clientOpId": "readonly-a-0002", "items": [{"recipeId": recipe["id"], "quantity": 1}]}),
            ("POST", f"/api/eat/orders/{order['id']}/status", {"status": "ACCEPTED"}),
            ("POST", f"/api/eat/order-items/{item['id']}/cancellation", {"cancelled": True}),
            ("PATCH", f"/api/eat/order-items/{item['id']}", {"quantity": 2}),
            ("DELETE", f"/api/eat/order-items/{item['id']}", None),
            ("POST", f"/api/eat/gatherings/{self.gathering_id}/orders/bulk", {"orderIds": [order["id"]], "status": "COMPLETED"}),
        ]
        for method, path, body in writes:
            status, _ = self.server.request(method, path, body, token=self.host["token"])
            self.assertEqual(409, status, path)
        status, history = self.server.request("GET", f"/api/eat/gatherings/{self.gathering_id}/orders", token=self.member_a["token"])
        self.assertEqual(200, status)
        self.assertEqual([order["id"]], [entry["id"] for entry in history["items"]])
        for account in (self.member_b, self.outsider):
            status, _ = self.server.request("GET", f"/api/eat/gatherings/{self.gathering_id}/orders", token=account["token"])
            self.assertEqual(404, status)

    def table_counts(self):
        with self.server.db() as db:
            return tuple(db.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0]
                for table in ("orders", "order_batches", "order_items"))



if __name__ == "__main__":
    unittest.main(verbosity=2)
