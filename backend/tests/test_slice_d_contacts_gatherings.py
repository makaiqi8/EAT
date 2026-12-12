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
            "phone": phone, "password": self.password, "passwordConfirm": self.password,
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



if __name__ == "__main__":
    unittest.main(verbosity=2)
