import json
import secrets
import unittest

from test_slice_a import PocketBaseServer


class SliceCOrdersIntegrationTest(unittest.TestCase):
    def setUp(self):
        self.server = PocketBaseServer()
        self.password = "C!" + secrets.token_urlsafe(18)
        self.owner = self.register("13800000001")
        self.member = self.register("13800000002")
        self.outsider = self.register("13800000003")
        self.kitchen_id = self.owner["defaultKitchen"]["id"]
        with self.server.db() as db:
            db.execute(
                "INSERT INTO kitchen_members (id, kitchenId, userId, role, created, updated) VALUES (?, ?, ?, ?, ?, ?)",
                ("memberuser00001", self.kitchen_id, self.member["user"]["id"], "MEMBER", "2026-01-01 00:00:00.000Z", "2026-01-01 00:00:00.000Z"),
            )

    def tearDown(self):
        self.server.stop()

    def register(self, phone):
        status, body = self.server.request("POST", "/api/eat/auth/register", {
            "phone": phone, "password": self.password, "passwordConfirm": self.password,
        })
        assert status == 201, body
        return body

    def create_recipe(self, title="番茄炒蛋", status="PUBLISHED", category="热菜", token=None):
        response_status, body = self.server.request(
            "POST", f"/api/eat/kitchens/{self.kitchen_id}/recipes", {
                "title": title,
                "description": "家常菜",
                "status": status,
                "visibility": "PRIVATE",
                "category": category,
            }, token=token or self.owner["token"],
        )
        assert response_status == 200, body
        return body

    def submit(self, token, recipe_id, quantity=1, spec="标准", op="batch-00000001"):
        return self.server.request(
            "POST", f"/api/eat/kitchens/{self.kitchen_id}/order-batches", {
                "clientOpId": op,
                "items": [{"recipeId": recipe_id, "quantity": quantity, "specSnapshot": spec}],
            }, token=token,
        )

    def test_two_batches_idempotency_visibility_and_snapshots(self):
        recipe = self.create_recipe()
        status, first = self.submit(self.member["token"], recipe["id"], 2, "小份")
        self.assertEqual(200, status, first)
        order_id = first["id"]
        self.assertEqual(1000, first["pickupCode"])
        self.assertEqual(1, len(first["batches"]))
        item = first["batches"][0]["items"][0]
        self.assertEqual("番茄炒蛋", item["titleSnapshot"])
        self.assertEqual("小份", item["specSnapshot"])
        self.assertEqual(2, item["quantity"])
        self.assertEqual("ACTIVE", item["status"])
        self.assertNotIn("price", json.dumps(first).lower())
        self.assertNotIn("stock", json.dumps(first).lower())

        status, second = self.submit(self.member["token"], recipe["id"], 1, "大份", "batch-00000002")
        self.assertEqual(200, status, second)
        self.assertEqual(order_id, second["id"])
        self.assertEqual(2, len(second["batches"]))
        self.assertEqual(2, second["batches"][1]["batchNumber"])

        status, replay = self.submit(self.member["token"], recipe["id"], 1, "大份", "batch-00000002")
        self.assertEqual(200, status, replay)
        self.assertEqual(2, len(replay["batches"]))
        self.assertEqual(second["batches"][1]["id"], replay["batches"][1]["id"])

        status, owner_order = self.submit(self.owner["token"], recipe["id"], 1, op="batch-00000003")
        self.assertEqual(200, status, owner_order)
        status, owner_list = self.server.request("GET", f"/api/eat/kitchens/{self.kitchen_id}/orders", token=self.owner["token"])
        self.assertEqual(200, status)
        self.assertEqual(2, len(owner_list["items"]))
        status, member_list = self.server.request("GET", f"/api/eat/kitchens/{self.kitchen_id}/orders", token=self.member["token"])
        self.assertEqual(200, status)
        self.assertEqual([order_id], [order["id"] for order in member_list["items"]])
        status, _ = self.server.request("GET", f"/api/eat/kitchens/{self.kitchen_id}/orders", token=self.outsider["token"])
        self.assertEqual(404, status)

    def test_invalid_batch_rolls_back_and_member_cannot_manage(self):
        hidden = self.create_recipe("隐藏菜", status="HIDDEN")
        status, response = self.submit(self.member["token"], hidden["id"])
        self.assertIn(status, (400, 403, 404), response)
        with self.server.db() as db:
            counts = [db.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0] for table in ("orders", "order_batches", "order_items")]
        self.assertEqual([0, 0, 0], counts)
        status, _ = self.server.request("POST", f"/api/eat/kitchens/{self.kitchen_id}/recipes", {
            "title": "成员越权菜", "status": "PUBLISHED", "visibility": "PRIVATE",
        }, token=self.member["token"])
        self.assertIn(status, (400, 403, 404))

    def test_status_and_item_cancellation_mapping(self):
        first = self.create_recipe("菜一")
        second = self.create_recipe("菜二")
        status, order = self.server.request(
            "POST", f"/api/eat/kitchens/{self.kitchen_id}/order-batches", {
                "clientOpId": "batch-00000004",
                "items": [
                    {"recipeId": first["id"], "quantity": 1, "specSnapshot": "标准"},
                    {"recipeId": second["id"], "quantity": 2, "specSnapshot": "大份"},
                ],
            }, token=self.member["token"],
        )
        self.assertEqual(200, status, order)
        order_id = order["id"]
        status, _ = self.server.request("POST", f"/api/eat/orders/{order_id}/status", {"status": "ACCEPTED"}, token=self.member["token"])
        self.assertIn(status, (400, 403, 404))
        status, accepted = self.server.request("POST", f"/api/eat/orders/{order_id}/status", {"status": "ACCEPTED"}, token=self.owner["token"])
        self.assertEqual(200, status, accepted)
        status, completed = self.server.request("POST", f"/api/eat/orders/{order_id}/status", {"status": "COMPLETED"}, token=self.owner["token"])
        self.assertEqual(200, status, completed)

        items = completed["batches"][0]["items"]
        status, changed = self.server.request("POST", f"/api/eat/order-items/{items[0]['id']}/cancellation", {"cancelled": True}, token=self.owner["token"])
        self.assertEqual(200, status, changed)
        self.assertEqual("COMPLETED", changed["status"])
        status, changed = self.server.request("POST", f"/api/eat/order-items/{items[1]['id']}/cancellation", {"cancelled": True}, token=self.owner["token"])
        self.assertEqual(200, status, changed)
        self.assertEqual("CANCELLED", changed["status"])
        status, restored = self.server.request("POST", f"/api/eat/order-items/{items[0]['id']}/cancellation", {"cancelled": False}, token=self.owner["token"])
        self.assertEqual(200, status, restored)
        self.assertEqual("ACCEPTED", restored["status"])

    def test_categories_reorder_delete_and_admin_permissions(self):
        status, hot = self.server.request("POST", f"/api/eat/kitchens/{self.kitchen_id}/categories", {"name": "热菜"}, token=self.owner["token"])
        self.assertEqual(200, status, hot)
        status, cold = self.server.request("POST", f"/api/eat/kitchens/{self.kitchen_id}/categories", {"name": "凉菜"}, token=self.owner["token"])
        self.assertEqual(200, status, cold)
        status, _ = self.server.request("POST", f"/api/eat/kitchens/{self.kitchen_id}/categories", {"name": "越权类"}, token=self.member["token"])
        self.assertIn(status, (400, 403, 404))
        status, moved = self.server.request("PATCH", f"/api/eat/categories/{hot['id']}", {"direction": "DOWN"}, token=self.owner["token"])
        self.assertEqual(200, status, moved)
        status, categories = self.server.request("GET", f"/api/eat/kitchens/{self.kitchen_id}/categories", token=self.member["token"])
        self.assertEqual(200, status)
        self.assertEqual(["凉菜", "热菜"], [item["name"] for item in categories["items"]])

        self.create_recipe(category="热菜")
        status, _ = self.server.request("DELETE", f"/api/eat/categories/{hot['id']}", token=self.owner["token"])
        self.assertEqual(409, status)
        status, _ = self.server.request("DELETE", f"/api/eat/categories/{cold['id']}", token=self.member["token"])
        self.assertIn(status, (400, 403, 404))
        status, _ = self.server.request("DELETE", f"/api/eat/categories/{cold['id']}", token=self.owner["token"])
        self.assertEqual(200, status)

    def test_business_write_rate_limit_and_independent_login_bucket(self):
        recipe = self.create_recipe()
        statuses = []
        for index in range(31):
            status, _ = self.submit(self.member["token"], recipe["id"], op=f"batch-{index + 1:08d}")
            statuses.append(status)
        # Creating the recipe consumes one request in the same kitchen-write bucket.
        self.assertEqual([200] * 29 + [429, 429], statuses)
        status, _ = self.server.request("POST", "/api/collections/users/auth-with-password", {
            "identity": self.member["user"]["phone"], "identityField": "username", "password": self.password,
        })
        self.assertEqual(200, status)


if __name__ == "__main__":
    unittest.main(verbosity=2)
