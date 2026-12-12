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


if __name__ == "__main__":
    unittest.main(verbosity=2)
