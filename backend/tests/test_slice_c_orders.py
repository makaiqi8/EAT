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

    def create_recipe(self, title="番茄炒蛋", status="PUBLISHED", category="热菜", token=None, **fields):
        payload = {
            "title": title,
            "description": "家常菜",
            "status": status,
            "visibility": "PRIVATE",
            "category": category,
        }
        payload.update(fields)
        response_status, body = self.server.request(
            "POST", f"/api/eat/kitchens/{self.kitchen_id}/recipes", payload,
            token=token or self.owner["token"],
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

    def test_full_recipe_fields_edit_sort_bulk_and_permissions(self):
        recipe = self.create_recipe(
            "完整菜谱",
            coverUrl="https://example.com/cover.webp",
            rating=4.5,
            visibility="KITCHEN",
            tags=["家常", "下饭"],
            ingredients=[{"name": "番茄", "amount": "2 个"}, {"name": "鸡蛋", "amount": "3 枚"}],
            steps=["洗菜", "炒熟"],
            specs=[{"name": "大份", "serving": "3 人份", "ingredients": [{"name": "番茄", "amount": "3 个"}]}],
            minutes=18,
            difficulty="简单",
            servings=2,
            nutrition={"calories": 320.5, "protein": 18, "carbs": 12, "fat": 20},
            mustOrder=True,
        )
        self.assertEqual("https://example.com/cover.webp", recipe["coverUrl"])
        self.assertEqual(4.5, recipe["rating"])
        self.assertEqual("KITCHEN", recipe["visibility"])
        self.assertEqual(["家常", "下饭"], recipe["tags"])
        self.assertEqual("2 个", recipe["ingredients"][0]["amount"])
        self.assertEqual("大份", recipe["specs"][0]["name"])
        self.assertEqual(18, recipe["minutes"])
        self.assertEqual(2, recipe["servings"])
        self.assertEqual(320.5, recipe["nutrition"]["calories"])
        self.assertTrue(recipe["mustOrder"])

        status, updated = self.server.request("PATCH", f"/api/eat/recipes/{recipe['id']}", {
            "title": "完整菜谱改", "rating": 5, "status": "HIDDEN", "visibility": "PRIVATE",
            "tags": ["更新"], "ingredients": [{"name": "鸡蛋", "amount": "4 枚"}], "steps": ["炒匀"],
            "specs": [], "nutrition": {"calories": 300, "protein": 19, "carbs": 10, "fat": 18},
            "minutes": 16, "difficulty": "进阶", "servings": 1, "mustOrder": False,
        }, token=self.owner["token"])
        self.assertEqual(200, status, updated)
        self.assertEqual("完整菜谱改", updated["title"])
        self.assertEqual("HIDDEN", updated["status"])
        self.assertEqual("4 枚", updated["ingredients"][0]["amount"])
        self.assertEqual(16, updated["minutes"])
        self.assertFalse(updated["mustOrder"])
        status, _ = self.server.request("PATCH", f"/api/eat/recipes/{recipe['id']}", {"title": "越权"}, token=self.member["token"])
        self.assertIn(status, (400, 403, 404))
        status, member_hidden = self.server.request("GET", f"/api/eat/recipes/{recipe['id']}", token=self.member["token"])
        self.assertEqual(404, status, member_hidden)

        second = self.create_recipe("第二道菜")
        status, moved = self.server.request("POST", f"/api/eat/recipes/{recipe['id']}/sort", {"direction": "DOWN"}, token=self.owner["token"])
        self.assertEqual(200, status, moved)
        status, listed = self.server.request("GET", f"/api/eat/kitchens/{self.kitchen_id}/recipes", token=self.owner["token"])
        self.assertEqual(200, status)
        self.assertEqual([second["id"], recipe["id"]], [item["id"] for item in listed["items"]])

        status, _ = self.server.request("POST", f"/api/eat/kitchens/{self.kitchen_id}/recipes/bulk", {
            "recipeIds": [recipe["id"], second["id"]], "status": "HIDDEN",
        }, token=self.owner["token"])
        self.assertEqual(200, status)
        status, member_list = self.server.request("GET", f"/api/eat/kitchens/{self.kitchen_id}/recipes", token=self.member["token"])
        self.assertEqual(200, status)
        self.assertEqual([], member_list["items"])
        status, _ = self.server.request("POST", f"/api/eat/kitchens/{self.kitchen_id}/recipes/bulk", {
            "recipeIds": [recipe["id"], second["id"]], "status": "DELETE",
        }, token=self.owner["token"])
        self.assertEqual(200, status)
        status, owner_list = self.server.request("GET", f"/api/eat/kitchens/{self.kitchen_id}/recipes", token=self.owner["token"])
        self.assertEqual(200, status)
        self.assertEqual([], owner_list["items"])

    def test_order_item_quantity_delete_bulk_and_completed_sales(self):
        first = self.create_recipe("数量菜")
        second = self.create_recipe("删除菜")
        status, order = self.server.request("POST", f"/api/eat/kitchens/{self.kitchen_id}/order-batches", {
            "clientOpId": "batch-quantity01",
            "items": [{"recipeId": first["id"], "quantity": 2}, {"recipeId": second["id"], "quantity": 1}],
        }, token=self.member["token"])
        self.assertEqual(200, status, order)
        order_id = order["id"]
        items = order["batches"][0]["items"]
        status, _ = self.server.request("PATCH", f"/api/eat/order-items/{items[0]['id']}", {"quantity": 3}, token=self.member["token"])
        self.assertIn(status, (400, 403, 404))
        status, changed = self.server.request("PATCH", f"/api/eat/order-items/{items[0]['id']}", {"quantity": 3}, token=self.owner["token"])
        self.assertEqual(200, status, changed)
        self.assertEqual(3, changed["batches"][0]["items"][0]["quantity"])
        status, completed = self.server.request("POST", f"/api/eat/orders/{order_id}/status", {"status": "COMPLETED"}, token=self.owner["token"])
        self.assertEqual(200, status, completed)
        status, recipes = self.server.request("GET", f"/api/eat/kitchens/{self.kitchen_id}/recipes", token=self.owner["token"])
        self.assertEqual(200, status)
        sales = {item["id"]: item["sales"] for item in recipes["items"]}
        self.assertEqual(3, sales[first["id"]])
        self.assertEqual(1, sales[second["id"]])

        status, changed = self.server.request("DELETE", f"/api/eat/order-items/{items[1]['id']}", token=self.owner["token"])
        self.assertEqual(200, status, changed)
        self.assertEqual(1, len(changed["batches"][0]["items"]))
        status, changed = self.server.request("DELETE", f"/api/eat/order-items/{items[0]['id']}", token=self.owner["token"])
        self.assertEqual(200, status, changed)
        self.assertEqual("CANCELLED", changed["status"])

        status, _ = self.server.request("POST", f"/api/eat/kitchens/{self.kitchen_id}/orders/bulk", {
            "orderIds": [order_id], "status": "COMPLETED",
        }, token=self.member["token"])
        self.assertIn(status, (400, 403, 404))
        status, bulk = self.server.request("POST", f"/api/eat/kitchens/{self.kitchen_id}/orders/bulk", {
            "orderIds": [order_id], "status": "COMPLETED",
        }, token=self.owner["token"])
        self.assertEqual(200, status, bulk)
        self.assertEqual("COMPLETED", bulk["items"][0]["status"])
        status, _ = self.server.request("POST", f"/api/eat/kitchens/{self.kitchen_id}/orders/bulk", {
            "orderIds": [order_id], "status": "DELETE",
        }, token=self.owner["token"])
        self.assertEqual(200, status)
        status, orders = self.server.request("GET", f"/api/eat/kitchens/{self.kitchen_id}/orders", token=self.owner["token"])
        self.assertEqual(200, status)
        self.assertNotIn(order_id, [item["id"] for item in orders["items"]])

    def test_required_recipe_is_enforced_for_members(self):
        required = self.create_recipe("必点菜", mustOrder=True)
        optional = self.create_recipe("普通菜")
        status, response = self.submit(self.member["token"], optional["id"], op="batch-required01")
        self.assertIn(status, (400, 409), response)
        status, response = self.server.request("POST", f"/api/eat/kitchens/{self.kitchen_id}/order-batches", {
            "clientOpId": "batch-required02",
            "items": [{"recipeId": optional["id"], "quantity": 1}, {"recipeId": required["id"], "quantity": 1}],
        }, token=self.member["token"])
        self.assertEqual(200, status, response)
        status, response = self.submit(self.owner["token"], optional["id"], op="batch-required03")
        self.assertEqual(200, status, response)


if __name__ == "__main__":
    unittest.main(verbosity=2)
