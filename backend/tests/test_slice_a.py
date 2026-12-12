import hashlib
import json
import os
import re
import secrets
import shutil
import socket
import sqlite3
import subprocess
import tempfile
import time
import unittest
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
BINARY = ROOT / ".toolchain" / "pocketbase" / "pocketbase"
HOOKS = ROOT / "backend" / "pb_hooks"
MIGRATIONS = ROOT / "backend" / "pb_migrations"
TEST_RUNS = ROOT / "backend" / ".test-runs"


class PocketBaseServer:
    def __init__(self, fail_default_kitchen=False):
        TEST_RUNS.mkdir(parents=True, exist_ok=True)
        self._temp = tempfile.TemporaryDirectory(prefix="slice-a-", dir=TEST_RUNS)
        self.base = Path(self._temp.name)
        self.data_dir = self.base / "pb_data"
        self.hooks_dir = self.base / "hooks"
        self.no_browser_dir = self.base / "no-browser"
        self.no_browser_dir.mkdir()
        for name in ("xdg-open", "sensible-browser", "www-browser", "x-www-browser", "wslview"):
            executable = self.no_browser_dir / name
            executable.write_text("#!/bin/sh" + chr(10) + "exit 0" + chr(10), encoding="utf-8")
            executable.chmod(0o755)
        if HOOKS.exists():
            shutil.copytree(HOOKS, self.hooks_dir)
        else:
            self.hooks_dir.mkdir()
        if fail_default_kitchen:
            (self.hooks_dir / "zz_test_failure.pb.js").write_text(
                '''onRecordCreate((e) => {
  if ($os.getenv("EAT_TEST_FAIL_DEFAULT_KITCHEN") === "1") {
    throw new Error("intentional integration-test rollback");
  }
  e.next();
}, "kitchens");
''', encoding="utf-8")
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", 0))
            self.port = sock.getsockname()[1]
        self.origin = f"http://127.0.0.1:{self.port}"
        self.log_file = (self.base / "server.log").open("wb")
        env = os.environ.copy()
        env.update({"HOME": str(self.base / "home"), "XDG_CACHE_HOME": str(self.base / "cache"),
                    "BROWSER": "/bin/true", "PATH": f"{self.no_browser_dir}:{os.environ.get('PATH', '')}",
                    "EAT_TEST_FAIL_DEFAULT_KITCHEN": "1" if fail_default_kitchen else "0"})
        args = [str(BINARY), "serve", f"--http=127.0.0.1:{self.port}",
                f"--dir={self.data_dir}", f"--hooksDir={self.hooks_dir}", "--hooksWatch=false",
                f"--publicDir={self.base / 'public'}"]
        if MIGRATIONS.exists():
            args.append(f"--migrationsDir={MIGRATIONS}")
        self.process = subprocess.Popen(args, cwd=ROOT, env=env, stdout=self.log_file,
                                        stderr=subprocess.STDOUT)
        self.opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
        self._wait_until_ready()

    def _wait_until_ready(self):
        deadline = time.monotonic() + 20
        while time.monotonic() < deadline:
            if self.process.poll() is not None:
                raise RuntimeError("PocketBase exited before readiness: " + self._safe_log_tail())
            try:
                status, _ = self.request("GET", "/api/health")
                if status == 200:
                    return
            except (OSError, urllib.error.URLError):
                pass
            time.sleep(0.1)
        raise RuntimeError("PocketBase readiness timeout: " + self._safe_log_tail())

    def _safe_log_tail(self):
        self.log_file.flush()
        text = (self.base / "server.log").read_text(encoding="utf-8", errors="replace")[-4000:]
        return re.sub(r"[A-Za-z0-9_=-]{16,}", "<redacted>", text)

    def request(self, method, path, body=None, token=None):
        payload = None if body is None else json.dumps(body).encode("utf-8")
        headers = {"Accept": "application/json"}
        if payload is not None:
            headers["Content-Type"] = "application/json"
        if token:
            headers["Authorization"] = token
        request = urllib.request.Request(self.origin + path, data=payload, headers=headers, method=method)
        try:
            with self.opener.open(request, timeout=10) as response:
                raw = response.read()
                return response.status, json.loads(raw) if raw else None
        except urllib.error.HTTPError as error:
            raw = error.read()
            error.close()
            try:
                parsed = json.loads(raw) if raw else None
            except json.JSONDecodeError:
                parsed = None
            return error.code, parsed

    def db(self):
        return sqlite3.connect(self.data_dir / "data.db", timeout=5)

    def stop(self):
        if self.process.poll() is None:
            self.process.terminate()
            try:
                self.process.wait(timeout=10)
            except subprocess.TimeoutExpired:
                self.process.kill()
                self.process.wait(timeout=5)
        self.log_file.close()
        self._temp.cleanup()


class SliceAIntegrationTest(unittest.TestCase):
    def setUp(self):
        self.server = PocketBaseServer()
        self.password = "A!" + secrets.token_urlsafe(18)

    def tearDown(self):
        self.server.stop()

    def restart_with_default_kitchen_failure(self):
        self.server.stop()
        self.server = PocketBaseServer(fail_default_kitchen=True)

    def register(self, phone="13800000001", password=None):
        password = password or self.password
        status, body = self.server.request("POST", "/api/eat/auth/register", {
            "phone": phone, "password": password, "passwordConfirm": password})
        self.assertEqual(201, status, "controlled registration should succeed")
        self.assertTrue(body.get("token"))
        self.assertTrue(body.get("recoveryCode"))
        self.assertNotIn("password", json.dumps(body))
        return body

    def login(self, phone, password):
        return self.server.request("POST", "/api/collections/users/auth-with-password", {
            "identity": phone, "identityField": "username", "password": password})

    def test_register_login_and_default_kitchen(self):
        registered = self.register()
        user, kitchen = registered["user"], registered["defaultKitchen"]
        self.assertEqual(user["id"], kitchen["ownerId"])
        self.assertEqual("我的厨房", kitchen["name"])
        self.assertRegex(user["publicCode"], r"^[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{12}$")
        status, auth = self.login("13800000001", self.password)
        self.assertEqual(200, status)
        self.assertEqual(user["id"], auth["record"]["id"])
        status, refresh = self.server.request("POST", "/api/collections/users/auth-refresh", token=auth["token"])
        self.assertEqual(200, status)
        self.assertEqual(user["id"], refresh["record"]["id"])
        status, kitchens = self.server.request("GET", "/api/collections/kitchens/records", token=auth["token"])
        self.assertEqual(200, status)
        self.assertEqual(1, kitchens["totalItems"])
        self.assertEqual(kitchen["id"], kitchens["items"][0]["id"])
        status, members = self.server.request("GET", "/api/collections/kitchen_members/records", token=auth["token"])
        self.assertEqual(200, status)
        self.assertEqual(1, members["totalItems"])
        self.assertEqual("OWNER", members["items"][0]["role"])
        self.assertEqual(user["id"], members["items"][0]["userId"])
        with self.server.db() as db:
            row = db.execute("SELECT codeHash, usedAt FROM recovery_codes WHERE userId = ?", (user["id"],)).fetchone()
        self.assertIsNotNone(row)
        self.assertEqual(hashlib.sha256(registered["recoveryCode"].encode()).hexdigest(), row[0])
        self.assertNotIn(registered["recoveryCode"], row)
        self.assertEqual("", row[1])

    def test_duplicate_normalized_phone_and_wrong_password_fail(self):
        self.register()
        status, _ = self.server.request("POST", "/api/eat/auth/register", {
            "phone": "+86 138-0000-0001", "password": self.password, "passwordConfirm": self.password})
        self.assertIn(status, (400, 409))
        status, _ = self.login("13800000001", "wrong-password")
        self.assertEqual(400, status)
        with self.server.db() as db:
            users = db.execute("SELECT COUNT(*) FROM users").fetchone()[0]
            kitchens = db.execute("SELECT COUNT(*) FROM kitchens").fetchone()[0]
            members = db.execute("SELECT COUNT(*) FROM kitchen_members").fetchone()[0]
        self.assertEqual((1, 1, 1), (users, kitchens, members))

    def test_two_accounts_cannot_read_or_write_each_others_kitchen(self):
        account_a = self.register("13800000001")
        account_b = self.register("13800000002")
        self.assertNotEqual(account_a["user"]["publicCode"], account_b["user"]["publicCode"])
        self.assertNotEqual(account_a["defaultKitchen"]["id"], account_b["defaultKitchen"]["id"])
        token_b, kitchen_a = account_b["token"], account_a["defaultKitchen"]["id"]
        status, kitchens_b = self.server.request("GET", "/api/collections/kitchens/records", token=token_b)
        self.assertEqual(200, status)
        self.assertEqual({account_b["defaultKitchen"]["id"]}, {item["id"] for item in kitchens_b["items"]})
        status, _ = self.server.request("GET", f"/api/collections/kitchens/records/{kitchen_a}", token=token_b)
        self.assertIn(status, (403, 404))
        status, _ = self.server.request("PATCH", f"/api/collections/kitchens/records/{kitchen_a}",
                                        {"name": "越权修改"}, token=token_b)
        self.assertIn(status, (403, 404))
        status, _ = self.server.request("POST", "/api/collections/kitchens/records",
                                        {"name": "越权创建", "ownerId": account_b["user"]["id"]}, token=token_b)
        self.assertIn(status, (400, 403, 404))
        status, _ = self.server.request("GET", "/api/collections/kitchens/records")
        self.assertIn(status, (400, 401, 403))

    def test_default_kitchen_failure_rolls_back_user_and_membership(self):
        self.restart_with_default_kitchen_failure()
        status, _ = self.server.request("POST", "/api/eat/auth/register", {
            "phone": "13800000009", "password": self.password, "passwordConfirm": self.password})
        self.assertIn(status, (400, 500))
        with self.server.db() as db:
            users = db.execute("SELECT COUNT(*) FROM users WHERE username = '13800000009'").fetchone()[0]
            kitchens = db.execute("SELECT COUNT(*) FROM kitchens").fetchone()[0]
            members = db.execute("SELECT COUNT(*) FROM kitchen_members").fetchone()[0]
            recovery = db.execute("SELECT COUNT(*) FROM recovery_codes").fetchone()[0]
        self.assertEqual((0, 0, 0, 0), (users, kitchens, members, recovery))

    def test_recovery_code_single_use_rotation_and_old_token_invalidation(self):
        registered = self.register()
        old_auth_status, old_auth = self.login("13800000001", self.password)
        self.assertEqual(200, old_auth_status)
        status, exchanged = self.server.request("POST", "/api/eat/auth/recovery-token", {
            "phone": "13800000001", "recoveryCode": registered["recoveryCode"]})
        self.assertEqual(200, status)
        self.assertTrue(exchanged.get("resetToken"))
        self.assertTrue(exchanged.get("newRecoveryCode"))
        self.assertNotEqual(registered["recoveryCode"], exchanged["newRecoveryCode"])
        status, _ = self.server.request("POST", "/api/eat/auth/recovery-token", {
            "phone": "13800000001", "recoveryCode": registered["recoveryCode"]})
        self.assertEqual(400, status)
        new_password = "B!" + secrets.token_urlsafe(18)
        status, _ = self.server.request("POST", "/api/collections/users/confirm-password-reset", {
            "token": exchanged["resetToken"], "password": new_password, "passwordConfirm": new_password})
        self.assertEqual(204, status)
        status, _ = self.server.request("POST", "/api/collections/users/auth-refresh", token=old_auth["token"])
        self.assertEqual(401, status)
        status, _ = self.login("13800000001", self.password)
        self.assertEqual(400, status)
        status, _ = self.login("13800000001", new_password)
        self.assertEqual(200, status)
        status, second_exchange = self.server.request("POST", "/api/eat/auth/recovery-token", {
            "phone": "13800000001", "recoveryCode": exchanged["newRecoveryCode"]})
        self.assertEqual(200, status)
        self.assertTrue(second_exchange.get("resetToken"))

    def test_phone_only_or_wrong_recovery_code_cannot_reset(self):
        registered = self.register()
        for body in ({"phone": "13800000001"},
                     {"phone": "13800000001", "recoveryCode": "definitely-wrong"},
                     {"phone": "13800000002", "recoveryCode": registered["recoveryCode"]}):
            status, _ = self.server.request("POST", "/api/eat/auth/recovery-token", body)
            self.assertEqual(400, status)
        replacement = "C!" + secrets.token_urlsafe(18)
        status, _ = self.server.request("POST", "/api/collections/users/confirm-password-reset", {
            "token": "not-a-valid-reset-token", "password": replacement, "passwordConfirm": replacement})
        self.assertEqual(400, status)
        status, _ = self.login("13800000001", self.password)
        self.assertEqual(200, status)

    def test_registration_rate_limit(self):
        statuses = []
        for index in range(6):
            phone = f"1380000000{index + 1:02d}"
            status, _ = self.server.request("POST", "/api/eat/auth/register", {
                "phone": phone,
                "password": self.password,
                "passwordConfirm": self.password,
            })
            statuses.append(status)
        self.assertEqual([201, 201, 201, 201, 201, 429], statuses)

    def test_login_rate_limit_and_independent_registration_bucket(self):
        self.register("13800000001")
        for _ in range(10):
            status, _ = self.login("13800000001", "wrong-password")
            self.assertEqual(400, status)
        status, _ = self.login("13800000001", self.password)
        self.assertEqual(429, status)

        status, _ = self.server.request("POST", "/api/eat/auth/register", {
            "phone": "13800000002",
            "password": self.password,
            "passwordConfirm": self.password,
        })
        self.assertEqual(201, status)

    def test_recovery_rate_limit_and_independent_login_bucket(self):
        self.register("13800000001")
        for _ in range(5):
            status, _ = self.server.request("POST", "/api/eat/auth/recovery-token", {
                "phone": "13800000001",
                "recoveryCode": "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
            })
            self.assertEqual(400, status)
        status, _ = self.server.request("POST", "/api/eat/auth/recovery-token", {
            "phone": "13800000001",
            "recoveryCode": "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
        })
        self.assertEqual(429, status)
        status, _ = self.login("13800000001", self.password)
        self.assertEqual(200, status)

    def test_official_confirm_password_reset_rate_limit(self):
        self.register("13800000001")
        replacement = "E!" + secrets.token_urlsafe(18)
        for _ in range(5):
            status, _ = self.server.request("POST", "/api/collections/users/confirm-password-reset", {
                "token": "invalid-reset-token",
                "password": replacement,
                "passwordConfirm": replacement,
            })
            self.assertEqual(400, status)
        status, _ = self.server.request("POST", "/api/collections/users/confirm-password-reset", {
            "token": "invalid-reset-token",
            "password": replacement,
            "passwordConfirm": replacement,
        })
        self.assertEqual(429, status)

    def test_kitchen_member_roles_and_recipe_isolation(self):
        owner = self.register("13800000001")
        admin = self.register("13800000002")
        member = self.register("13800000003")
        outsider = self.register("13800000004")
        kitchen_id = owner["defaultKitchen"]["id"]
        with self.server.db() as db:
            memberships = [
                ("adminmember0001", kitchen_id, admin["user"]["id"], "ADMIN"),
                ("memberuser00001", kitchen_id, member["user"]["id"], "MEMBER"),
            ]
            for record_id, kitchen, user, role in memberships:
                db.execute(
                    "INSERT INTO kitchen_members (id, kitchenId, userId, role, created, updated) VALUES (?, ?, ?, ?, ?, ?)",
                    (record_id, kitchen, user, role, "2026-01-01 00:00:00.000Z", "2026-01-01 00:00:00.000Z"),
                )

        status, admin_kitchens = self.server.request("GET", "/api/eat/kitchens", token=admin["token"])
        self.assertEqual(200, status)
        self.assertEqual(2, admin_kitchens["totalItems"])
        status, member_kitchens = self.server.request("GET", "/api/eat/kitchens", token=member["token"])
        self.assertEqual(200, status)
        self.assertEqual(2, member_kitchens["totalItems"])

        created = {}
        for status, title in (("PUBLISHED", "成员可见菜"), ("HIDDEN", "仅管理可见菜")):
            response_status, body = self.server.request("POST", f"/api/eat/kitchens/{kitchen_id}/recipes", {
                "kitchenId": kitchen_id,
                "createdBy": owner["user"]["id"],
                "title": title,
                "description": "",
                "status": status,
                "visibility": "PRIVATE",
            }, token=owner["token"])
            self.assertEqual(200, response_status)
            created[status] = body["id"]

        status, owner_recipes = self.server.request("GET", f"/api/eat/kitchens/{kitchen_id}/recipes", token=owner["token"])
        self.assertEqual(200, status)
        self.assertEqual(2, owner_recipes["totalItems"])

        status, admin_recipes = self.server.request("GET", f"/api/eat/kitchens/{kitchen_id}/recipes", token=admin["token"])
        self.assertEqual(200, status)
        self.assertEqual(2, admin_recipes["totalItems"])
        status, _ = self.server.request("PATCH", f"/api/eat/recipes/{created['PUBLISHED']}", {
            "title": "管理员已修改",
        }, token=admin["token"])
        self.assertEqual(200, status)

        status, member_recipes = self.server.request("GET", f"/api/eat/kitchens/{kitchen_id}/recipes", token=member["token"])
        self.assertEqual(200, status)
        self.assertEqual(1, member_recipes["totalItems"])
        self.assertEqual(created["PUBLISHED"], member_recipes["items"][0]["id"])
        status, _ = self.server.request("GET", f"/api/eat/recipes/{created['HIDDEN']}", token=member["token"])
        self.assertIn(status, (403, 404))
        status, _ = self.server.request("POST", f"/api/eat/kitchens/{kitchen_id}/recipes", {
            "kitchenId": kitchen_id,
            "createdBy": member["user"]["id"],
            "title": "成员越权菜",
            "status": "PUBLISHED",
            "visibility": "PRIVATE",
        }, token=member["token"])
        self.assertIn(status, (400, 403, 404))
        status, _ = self.server.request("PATCH", f"/api/eat/recipes/{created['PUBLISHED']}", {
            "title": "成员越权修改",
        }, token=member["token"])
        self.assertIn(status, (400, 403, 404))

        status, _ = self.server.request("GET", f"/api/eat/kitchens/{kitchen_id}/recipes", token=outsider["token"])
        self.assertEqual(404, status)
        status, _ = self.server.request("GET", f"/api/eat/recipes/{created['PUBLISHED']}", token=outsider["token"])
        self.assertIn(status, (403, 404))
        status, _ = self.server.request("GET", f"/api/collections/kitchens/records/{kitchen_id}", token=outsider["token"])
        self.assertIn(status, (403, 404))
        status, _ = self.server.request("GET", "/api/collections/recipes/records")
        self.assertIn(status, (400, 401, 403))

        status, owner_members = self.server.request("GET", f"/api/eat/kitchens/{kitchen_id}/members", token=owner["token"])
        self.assertEqual(200, status)
        self.assertEqual(3, owner_members["totalItems"])
        status, admin_members = self.server.request("GET", f"/api/eat/kitchens/{kitchen_id}/members", token=admin["token"])
        self.assertEqual(200, status)
        self.assertEqual(3, admin_members["totalItems"])
        status, member_members = self.server.request("GET", f"/api/eat/kitchens/{kitchen_id}/members", token=member["token"])
        self.assertEqual(200, status)
        self.assertEqual(1, member_members["totalItems"])
        self.assertEqual({member["user"]["id"]}, {item["userId"] for item in member_members["items"]})

    def test_change_password_requires_old_password_and_invalidates_tokens(self):
        registered = self.register()
        user_id = registered["user"]["id"]
        old_token = registered["token"]
        new_password = "D!" + secrets.token_urlsafe(18)
        path = f"/api/collections/users/records/{user_id}"

        status, _ = self.server.request("PATCH", path, {
            "oldPassword": "wrong-old-password",
            "password": new_password,
            "passwordConfirm": new_password,
        }, token=old_token)
        self.assertEqual(400, status)
        status, _ = self.server.request("POST", "/api/collections/users/auth-refresh", token=old_token)
        self.assertEqual(200, status)

        status, _ = self.server.request("PATCH", path, {
            "oldPassword": self.password,
            "password": new_password,
            "passwordConfirm": new_password,
        }, token=old_token)
        self.assertEqual(200, status)
        status, _ = self.server.request("POST", "/api/collections/users/auth-refresh", token=old_token)
        self.assertEqual(401, status)
        status, new_auth = self.login("13800000001", new_password)
        self.assertEqual(200, status)

        status, _ = self.server.request("PATCH", path, {
            "publicCode": "AAAAAAAAAAAA",
        }, token=new_auth["token"])
        self.assertIn(status, (400, 403))
        status, current = self.server.request("GET", path, token=new_auth["token"])
        self.assertEqual(200, status)
        self.assertEqual(registered["user"]["publicCode"], current["publicCode"])

    def test_expired_recovery_code_is_rejected(self):
        registered = self.register()
        code_hash = hashlib.sha256(registered["recoveryCode"].encode()).hexdigest()
        with self.server.db() as db:
            db.execute("UPDATE recovery_codes SET expiresAt = ? WHERE codeHash = ?",
                       ("2000-01-01 00:00:00.000Z", code_hash))
        status, _ = self.server.request("POST", "/api/eat/auth/recovery-token", {
            "phone": "13800000001", "recoveryCode": registered["recoveryCode"]})
        self.assertEqual(400, status)
        status, _ = self.login("13800000001", self.password)
        self.assertEqual(200, status)


if __name__ == "__main__":
    unittest.main(verbosity=2)
