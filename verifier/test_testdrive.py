"""Behaviour verifier V01-V08 for the 4S test-drive benchmark.

Run against a running gateway (default http://localhost:18080):
    GATEWAY_URL=http://localhost:18080 python3 -m unittest verifier.test_testdrive -v
Standard library only. Assertions are on HTTP behaviour, never source text.
Negative samples: V03 overlap, V04 timezone overlap, V05 unknown enum,
V07 missing/invalid/mismatched token, V08 invalid return reading.
"""

import json
import os
import unittest
import urllib.error
import urllib.request

BASE = os.environ.get("GATEWAY_URL", "http://localhost:18080")
DESKTOP = {"Authorization": "Bearer desktop-token", "X-Client-Type": "DESKTOP"}
MOBILE = {"Authorization": "Bearer mobile-token", "X-Client-Type": "MOBILE"}


def call(method, path, headers=None, body=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    for k, v in (headers or {}).items():
        req.add_header(k, v)
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            return resp.status, json.loads(resp.read() or b"null")
    except urllib.error.HTTPError as e:
        raw = e.read()
        try:
            return e.code, json.loads(raw or b"null")
        except json.JSONDecodeError:
            return e.code, raw.decode("utf-8", "replace")


def book(vehicle, start, end, client="DESKTOP", headers=None, key=None, customer="Alice"):
    h = dict(headers or (DESKTOP if client.upper() == "DESKTOP" else MOBILE))
    if key:
        h["Idempotency-Key"] = key
    return call("POST", "/api/appointments", h, {
        "vehicleId": vehicle, "customerName": customer, "clientType": client,
        "start": start, "end": end})


class TestDriveVerifier(unittest.TestCase):
    def test_v01_desktop_booking_via_gateway(self):
        status, body = book(1, "2026-02-01T10:00:00+08:00", "2026-02-01T11:00:00+08:00")
        self.assertEqual(status, 201, body)
        self.assertEqual(body["status"], "CONFIRMED")
        self.assertEqual(body["vehicleId"], 1)

    def test_v02_mobile_booking_via_gateway(self):
        status, body = book(2, "2026-02-01T10:00:00+08:00", "2026-02-01T11:00:00+08:00",
                            client="MOBILE")
        self.assertEqual(status, 201, body)
        self.assertEqual(body["clientType"], "MOBILE")

    def test_v03_overlap_window_rejected(self):
        status, body = book(1, "2026-02-01T10:30:00+08:00", "2026-02-01T11:30:00+08:00")
        self.assertEqual(status, 409, body)
        self.assertEqual(body["code"], "TIME_CONFLICT")
        status, body = book(1, "2026-02-01T11:00:00+08:00", "2026-02-01T12:00:00+08:00")
        self.assertEqual(status, 201, body)
        self.assertEqual(body["status"], "CONFIRMED")
        status, body = book(1, "2026-02-01T13:00:00+08:00", "2026-02-01T13:00:00+08:00")
        self.assertEqual(status, 422, body)
        self.assertEqual(body["code"], "INVALID_WINDOW")
        status, body = book(1, "2026-02-01T14:00:00+08:00", "2026-02-01T13:00:00+08:00")
        self.assertEqual(status, 422, body)
        self.assertEqual(body["code"], "INVALID_WINDOW")

    def test_v04_timezone_overlap_rejected(self):
        status, body = book(1, "2026-02-02T10:00:00+08:00", "2026-02-02T11:00:00+08:00")
        self.assertEqual(status, 201, body)
        self.assertTrue(body["start"].endswith("Z"), body)
        # 03:30+01:00 == 02:30Z, inside 10:00-11:00+08:00 == 02:00-03:00Z
        status, body = book(1, "2026-02-02T03:30:00+01:00", "2026-02-02T04:30:00+01:00")
        self.assertEqual(status, 409, body)
        self.assertEqual(body["code"], "TIME_CONFLICT")

    def test_v05_client_type_enum_normalized_and_validated(self):
        status, body = book(2, "2026-02-03T10:00:00+08:00", "2026-02-03T11:00:00+08:00",
                            client="mobile")
        self.assertEqual(status, 201, body)
        self.assertEqual(body["clientType"], "MOBILE")
        status, body = book(2, "2026-02-04T10:00:00+08:00", "2026-02-04T11:00:00+08:00",
                            client="TABLET", headers=MOBILE)
        self.assertEqual(status, 422, body)
        self.assertEqual(body["code"], "INVALID_CLIENT_TYPE")

    def test_v06_offline_retry_idempotent(self):
        args = (2, "2026-02-05T10:00:00+08:00", "2026-02-05T11:00:00+08:00")
        status1, first = book(*args, client="MOBILE", key="offline-retry-1")
        status2, second = book(*args, client="MOBILE", key="offline-retry-1")
        self.assertEqual(status1, 201, first)
        self.assertEqual(status2, 200, second)
        self.assertEqual(first["id"], second["id"])
        status, rows = call("GET", "/api/appointments?vehicleId=2", MOBILE)
        self.assertEqual(status, 200)
        same = [r for r in rows if r["id"] == first["id"]]
        self.assertEqual(len(same), 1)

    def test_v07_gateway_token_required(self):
        status, body = call("GET", "/api/vehicles")
        self.assertEqual(status, 401, body)
        status, body = call("GET", "/api/vehicles",
                            {"Authorization": "Bearer wrong", "X-Client-Type": "DESKTOP"})
        self.assertEqual(status, 401, body)
        status, body = call("GET", "/api/vehicles",
                            {"Authorization": "Bearer mobile-token",
                             "X-Client-Type": "DESKTOP"})
        self.assertEqual(status, 401, body)
        status, body = call("GET", "/api/vehicles", {"Authorization": DESKTOP["Authorization"]})
        self.assertEqual(status, 401, body)
        self.assertEqual(body["code"], "UNAUTHORIZED")
        status, body = call("GET", "/api/vehicles", {"Authorization": MOBILE["Authorization"]})
        self.assertEqual(status, 401, body)
        self.assertEqual(body["code"], "UNAUTHORIZED")
        status, body = call("GET", "/api/vehicles", DESKTOP)
        self.assertEqual(status, 200, body)

    def test_v08_handover_mileage_fuel_readback_and_rollback(self):
        status, appt = book(1, "2026-02-10T10:00:00+08:00", "2026-02-10T11:00:00+08:00")
        self.assertEqual(status, 201, appt)
        status, body = call("POST", "/api/handovers/checkout", DESKTOP, {
            "appointmentId": appt["id"], "vehicleId": 1, "mileage": 12000, "fuel": 80.0})
        self.assertEqual(status, 201, body)
        # Negative sample: mileage goes backwards -> 422, vehicle unchanged.
        status, body = call("POST", "/api/handovers/return", DESKTOP, {
            "appointmentId": appt["id"], "mileage": 11900, "fuel": 70.0})
        self.assertEqual(status, 422, body)
        self.assertEqual(body["code"], "INVALID_READING")
        status, vehicle = call("GET", "/api/vehicles/1", DESKTOP)
        self.assertEqual(status, 200)
        self.assertEqual(vehicle["mileage"], 12000)
        self.assertEqual(vehicle["status"], "IN_USE")
        # Negative sample: fuel above 100 -> 422, vehicle unchanged.
        status, body = call("POST", "/api/handovers/return", DESKTOP, {
            "appointmentId": appt["id"], "mileage": 12000, "fuel": 101})
        self.assertEqual(status, 422, body)
        self.assertEqual(body["code"], "INVALID_READING")
        status, vehicle = call("GET", "/api/vehicles/1", DESKTOP)
        self.assertEqual(status, 200)
        self.assertEqual(vehicle["mileage"], 12000)
        self.assertEqual(vehicle["fuel"], 80.0)
        self.assertEqual(vehicle["status"], "IN_USE")
        # Valid return: readback reflects new mileage/fuel.
        status, body = call("POST", "/api/handovers/return", DESKTOP, {
            "appointmentId": appt["id"], "mileage": 12085, "fuel": 62.0})
        self.assertEqual(status, 200, body)
        self.assertEqual(body["drivenKm"], 85)
        self.assertEqual(body["vehicle"]["mileage"], 12085)
        self.assertEqual(body["vehicle"]["fuel"], 62.0)
        status, vehicle = call("GET", "/api/vehicles/1", DESKTOP)
        self.assertEqual(vehicle["mileage"], 12085)
        self.assertEqual(vehicle["fuel"], 62.0)
        self.assertEqual(vehicle["status"], "AVAILABLE")


if __name__ == "__main__":
    unittest.main()
