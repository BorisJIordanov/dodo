"""Invented cars for one parking.

Builds the parking through dodo's own API, then drives cars in and out of it, the way the cameras
at a real gate would. GET /state on port 8000 tells the overview page what is going on.

Everything that matters is in dodo's database. If this program dies and starts again, it finds the
parking already built and the cars still inside, and carries on.
"""

import heapq
import json
import math
import os
import pathlib
import random
import signal
import sys
import threading
import time
import urllib.error
import urllib.request
from collections import deque
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PLATE_LETTERS = "ABEKMHOPCTYX"
REGIONS = ["CB", "CB", "CB", "CA", "CA", "CO", "PB", "B", "A", "E", "PK", "BT", "TX", "OB", "EB", "CT"]
# A copy that has not answered for this long is not shown as working any more.
COPY_SEEN_SECONDS = 6


class Unavailable(Exception):
    """dodo did not answer, or answered that it is broken. Worth trying again."""


class Refused(Exception):
    """dodo understood and said no."""

    def __init__(self, status, detail):
        super().__init__(f"{status} {detail}")
        self.status = status


class Dodo:
    """dodo's REST API. Every call is a new connection, so the cluster can give each to another copy."""

    def __init__(self, address, email, password):
        self.address = address
        self.credentials = {"email": email, "password": password}
        self.token = None
        self.copies = {}
        self.lock = threading.Lock()

    def get(self, path):
        return self.call("GET", path)

    def post(self, path, body):
        return self.call("POST", path, body)

    def put(self, path, body):
        return self.call("PUT", path, body)

    def call(self, method, path, body=None):
        if self.token is None:
            self.sign_in()
        try:
            return self.send(method, path, body)
        except Refused as refused:
            if refused.status != 401:
                raise
            self.sign_in()
            return self.send(method, path, body)

    def sign_in(self):
        self.token = None
        self.token = self.send("POST", "/auth/login", self.credentials)["token"]

    def send(self, method, path, body=None):
        request = urllib.request.Request(self.address + "/api" + path, method=method)
        if body is not None:
            request.data = json.dumps(body).encode()
            request.add_header("Content-Type", "application/json")
        if self.token:
            request.add_header("Authorization", "Bearer " + self.token)
        try:
            with urllib.request.urlopen(request, timeout=5) as response:
                self.remember_copy(response.headers)
                content = response.read()
                return json.loads(content) if content else None
        except urllib.error.HTTPError as error:
            with error:
                self.remember_copy(error.headers)
                if error.code >= 500:
                    raise Unavailable(f"{method} {path}: {error.code}") from error
                raise Refused(error.code, error.read().decode(errors="replace")) from error
        except (OSError, ValueError) as error:
            raise Unavailable(f"{method} {path}: {error}") from error

    def remember_copy(self, headers):
        copy = headers.get("X-Dodo-Instance")
        if copy:
            with self.lock:
                self.copies[copy] = time.monotonic()

    def working_copies(self):
        limit = time.monotonic() - COPY_SEEN_SECONDS
        with self.lock:
            return sorted(copy for copy, seen in self.copies.items() if seen > limit)


def build(dodo, plan):
    """Creates whatever is still missing from the parking and returns its id.

    In the plan's map every letter is the next spot of the zone that begins with it, and > is the entrance.
    """
    lot = next((lot for lot in dodo.get("/lots") if lot["name"] == plan["name"]), None)
    if lot is None:
        lot = dodo.post("/lots", {"name": plan["name"], "address": plan["address"], "timeZone": "Europe/Sofia"})
    lot_id = lot["id"]
    dodo.put(f"/lots/{lot_id}/location", plan["location"])

    zones = {zone["name"]: zone for zone in dodo.get(f"/lots/{lot_id}")["zones"]}
    places = []
    for name, spot_type in plan["zones"].items():
        zone = zones.get(name) or dodo.post(f"/lots/{lot_id}/zones", {"name": name})
        spots = {spot["code"]: spot for spot in zone["spots"]}
        for number, (row, column) in enumerate(cells(plan["map"], name[0]), start=1):
            code = f"{number:02}"
            spot = spots.get(code) or dodo.post(f"/zones/{zone['id']}/spots", {"code": code, "type": spot_type})
            places.append({"id": spot["id"], "row": row, "column": column})
    row, column = cells(plan["map"], ">")[0]
    dodo.put(f"/lots/{lot_id}/map", {"entrance": {"row": row, "column": column}, "spots": places})

    try:
        dodo.get(f"/lots/{lot_id}/tariff")
    except Refused as refused:
        if refused.status != 404:
            raise
        dodo.post(f"/lots/{lot_id}/tariff", plan["tariff"])
    return lot_id


def cells(drawing, symbol):
    return [(row, column) for row, line in enumerate(drawing) for column, char in enumerate(line) if char == symbol]


class Simulation:

    def __init__(self, dodo, plan):
        self.dodo = dodo
        self.plan = plan
        self.traffic = plan["traffic"]
        self.lot_id = None
        self.departures = []  # a heap of (moment, plate)
        self.events = deque(maxlen=30)
        self.counts = {"in": 0, "out": 0, "turnedAway": 0, "takings": 0.0}
        self.map = None
        self.answering = False
        self.lock = threading.Lock()

    def tell(self, kind, **facts):
        moment = datetime.now(timezone.utc).isoformat(timespec="seconds")
        with self.lock:
            self.events.appendleft({"time": moment, "kind": kind, **facts})

    def watch(self):
        """Looks at the parking all the time, also while the cars wait for it to come back."""
        while True:
            try:
                if self.lot_id:
                    self.map = self.dodo.get(f"/lots/{self.lot_id}/map")
                    self.notice(True)
            except (Unavailable, Refused):
                self.notice(False)
            time.sleep(0.5)

    def notice(self, answering):
        if answering != self.answering:
            self.answering = answering
            self.tell("BACK" if answering else "DOWN")

    def run(self):
        self.lot_id = until_it_works(lambda: build(self.dodo, self.plan))
        inside = until_it_works(lambda: self.dodo.get(f"/lots/{self.lot_id}/sessions"))
        for session in inside:
            self.plan_departure(session["plate"], random.uniform(0, self.traffic["stay"][1]))
        print(f"{self.plan['name']} is open, {len(inside)} cars inside", flush=True)

        # A new parking starts half full, so there is something to see at once.
        spots = sum(line.count(zone[0]) for line in self.plan["map"] for zone in self.plan["zones"])
        for _ in range(spots // 2 - len(inside)):
            self.arrive(already_waited=random.random())
        next_arrival = time.monotonic()
        while True:
            now = time.monotonic()
            if now >= next_arrival:
                self.arrive()
                next_arrival = time.monotonic() + self.gap()
            elif self.departures and now >= self.departures[0][0]:
                self.leave(heapq.heappop(self.departures)[1])
            else:
                time.sleep(0.1)

    def gap(self):
        """Seconds until the next car. In waves, the quiet half has far fewer cars than the busy one."""
        mean = self.traffic["secondsBetweenCars"]
        wave = self.traffic.get("waveSeconds")
        if wave:
            mean /= 1.05 + math.sin(2 * math.pi * time.time() / wave)
        return min(random.expovariate(1 / mean), 20)

    def plan_departure(self, plate, seconds):
        heapq.heappush(self.departures, (time.monotonic() + seconds, plate))

    def arrive(self, already_waited=0.0):
        plate = f"{random.choice(REGIONS)}{random.randint(0, 9999):04}" + "".join(random.choices(PLATE_LETTERS, k=2))
        spot_type = "EV" if random.random() < self.traffic["electric"] else "STANDARD"
        try:
            session = until_it_works(lambda: self.enter(plate, spot_type))
        except Refused as refused:
            if refused.status != 409:
                raise
            self.counts["turnedAway"] += 1
            self.tell("FULL", plate=plate, type=spot_type)
            return
        self.counts["in"] += 1
        self.tell("IN", plate=plate, spot=session["spot"], zone=session["zone"])
        self.plan_departure(plate, random.uniform(*self.traffic["stay"]) * (1 - already_waited))

    def enter(self, plate, spot_type):
        try:
            return self.dodo.post(f"/lots/{self.lot_id}/entries", {"plate": plate, "spotType": spot_type})
        except Refused as refused:
            # dodo may have let the car in and died before it could say so.
            inside = [visit for visit in self.dodo.get(f"/sessions?plate={plate}") if visit["exitTime"] is None]
            if refused.status == 409 and inside:
                return inside[0]
            raise

    def leave(self, plate):
        try:
            result = until_it_works(
                lambda: self.dodo.post(f"/lots/{self.lot_id}/exits", {"plate": plate}))["result"]
            visit = until_it_works(lambda: self.dodo.get(f"/sessions?plate={plate}"))[0]
        except Refused as refused:
            print(f"{plate} could not leave: {refused}", flush=True)
            return
        # An exit that was asked twice says OPERATOR_NEEDED, although the car has paid and left.
        if result != "LEFT" and visit["exitTime"] is None:
            print(f"{plate} could not leave: {result}", flush=True)
            return
        amount = float(visit["amount"] or 0)
        self.counts["out"] += 1
        self.counts["takings"] += amount
        self.tell("OUT", plate=plate, spot=visit["spot"], zone=visit["zone"], amount=amount)

    def state(self):
        with self.lock:
            events = list(self.events)
        return {
            "name": self.plan["name"],
            "about": self.traffic["about"],
            "tariff": self.plan["tariff"],
            "answering": self.answering,
            "copies": self.dodo.working_copies(),
            "map": self.map,
            "counts": self.counts,
            "events": events,
        }


def until_it_works(action):
    """Drivers wait at the gate while dodo is away."""
    while True:
        try:
            return action()
        except Unavailable as problem:
            print(f"Waiting for dodo: {problem}", flush=True)
            time.sleep(1)


def serve(simulation):
    class Handler(BaseHTTPRequestHandler):

        def do_GET(self):
            if self.path != "/state":
                self.send_error(404)
                return
            body = json.dumps(simulation.state(), ensure_ascii=False).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(body)

        def log_message(self, *_):
            pass

    ThreadingHTTPServer(("", 8000), Handler).serve_forever()


def main():
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(0))
    here = pathlib.Path(__file__).parent
    plan = json.loads((here / "parkings" / f"{os.environ['PARKING']}.json").read_text(encoding="utf-8"))
    password = pathlib.Path("/run/secrets/ADMIN_PASSWORD").read_text().strip()
    simulation = Simulation(Dodo(os.environ["DODO_URL"], os.environ["ADMIN_EMAIL"], password), plan)
    threading.Thread(target=serve, args=(simulation,), daemon=True).start()
    threading.Thread(target=simulation.watch, daemon=True).start()
    simulation.run()


if __name__ == "__main__":
    main()
