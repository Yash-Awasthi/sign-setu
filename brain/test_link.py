"""The iroh link end to end: a real station API behind a real link, called as the phone calls it (IrohBrain.kt).

    python -m unittest test_link      (in brain/, with requirements.txt installed)
"""
import asyncio
import gzip
import json
import socket
import struct
import tempfile
import threading
import time
import unittest
from pathlib import Path
from types import SimpleNamespace

import iroh
import numpy as np
import uvicorn

from brain import link
from brain.app import create
from brain.security import Secrets
from brain.signs import FACE_MESH, Readers, Spec, _providers, raw218, spread_face

MODELS = Path(__file__).resolve().parents[1] / "app/src/main/assets/content/models"


def frame(i: int) -> dict:
    """A body facing the camera with both hands moving, in the phone's shape (StationExport.frameJson)."""
    def points(n: int, x: float, y: float) -> list:
        return [round(v, 4) for k in range(n) for v in (x + 0.01 * (k % 5) + 0.002 * i, y + 0.01 * (k // 5) - 0.003 * i)]
    pose = points(33, 0.4, 0.3)
    pose[22:26] = [0.65, 0.45, 0.35, 0.45]  # the shoulders
    return {"t": i * 33, "left": points(21, 0.6, 0.6), "right": points(21, 0.3, 0.6), "pose": pose}


class Phone:
    """One connection, one stream a request, as the app makes them."""

    def __init__(self, ticket: str, token: str):
        self.token, self.loop = token, asyncio.new_event_loop()
        threading.Thread(target=self.loop.run_forever, daemon=True).start()
        self.ep, self.conn = self._run(self._dial(ticket))

    def _run(self, coro):
        return asyncio.run_coroutine_threadsafe(coro, self.loop).result(30)

    async def _dial(self, ticket: str):
        ep = await iroh.Endpoint.bind(iroh.EndpointOptions(preset=iroh.preset_minimal(), alpns=[link.ALPN], relay_mode=iroh.RelayMode.disabled()))
        return ep, await ep.connect(iroh.EndpointTicket.from_string(ticket).endpoint_addr(), link.ALPN)

    async def _ask(self, method, path, body, packed, token):
        bi = await self.conn.open_bi()
        send, recv = bi.send(), bi.recv()
        head = {"m": method, "p": path, "t": "application/json", "a": f"Bearer {token or self.token}"}
        if packed:
            head["z"] = "gzip"
        await send.write_all(link._frame(json.dumps(head).encode()) + link._frame(body))
        await send.finish()

        async def read():
            (n,) = struct.unpack(">I", await recv.read_exact(4))
            return await recv.read_exact(n) if n else b""

        return json.loads(await read())["s"], json.loads(await read())

    def ask(self, method, path, body=b"", packed=False, token=None):
        return self._run(self._ask(method, path, body, packed, token))


class LinkTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.dir = tempfile.TemporaryDirectory(ignore_cleanup_errors=True)
        state, readers = Path(cls.dir.name) / "state", Path(cls.dir.name) / "isl"
        state.mkdir(), readers.mkdir()
        for name in ("sign_reader.bin", "sign_reader.json"):
            (readers / name).write_bytes((MODELS / name).read_bytes())
        isl = Readers(readers, log=lambda *_: None)
        isl.SETTLE = -1
        isl.scan()
        secrets = Secrets(state)
        off = SimpleNamespace(loaded=False, error=None, model=None, available=lambda: False)
        app = create(secrets, off, off, off, isl=isl)
        with socket.socket() as s:
            s.bind(("127.0.0.1", 0))
            port = s.getsockname()[1]
        cls.server = uvicorn.Server(uvicorn.Config(app, host="127.0.0.1", port=port, ssl_certfile=str(secrets.cert), ssl_keyfile=str(secrets.key), log_level="error"))
        threading.Thread(target=cls.server.run, daemon=True).start()
        while not cls.server.started:
            time.sleep(0.05)
        cls.ticket = link.Link(state, f"https://127.0.0.1:{port}", secrets.cert).start()
        cls.phone = Phone(cls.ticket, secrets.token)
        cls.body = json.dumps({"aspect": 0.75, "frames": [frame(i) for i in range(60)], "top": 5}).encode()

    @classmethod
    def tearDownClass(cls):
        cls.server.should_exit = True

    def test_the_station_says_it_unpacks_and_reads_signs(self):
        status, reply = self.phone.ask("GET", "/v1/status")
        self.assertEqual((status, reply["gzip"], reply["caps"]["isl"]), (200, True, True))

    def test_a_packed_sign_reads_the_same_as_a_plain_one(self):
        packed = gzip.compress(self.body)
        self.assertLess(len(packed) * 3, len(self.body))
        plain = self.phone.ask("POST", "/v1/sign", self.body)
        self.assertEqual(plain[0], 200)
        self.assertEqual(len(plain[1]["guesses"]), 5)
        self.assertEqual(self.phone.ask("POST", "/v1/sign", packed, packed=True), plain)

    def test_a_small_body_that_unpacks_past_the_limit_is_refused(self):
        self.assertEqual(self.phone.ask("POST", "/v1/sign", gzip.compress(b"0" * (link.MAX_BODY + 1)), packed=True)[0], 413)

    def test_a_cut_or_false_gzip_body_is_a_bad_request(self):
        self.assertEqual(self.phone.ask("POST", "/v1/sign", gzip.compress(self.body)[:-20], packed=True)[0], 400)
        self.assertEqual(self.phone.ask("POST", "/v1/sign", self.body, packed=True)[0], 400)

    def test_a_wrong_token_reads_nothing(self):
        self.assertEqual(self.phone.ask("POST", "/v1/sign", self.body, token="x" * 43)[0], 401)

    def test_the_graphics_card_goes_first_and_the_processor_stays(self):
        self.assertEqual(_providers(["CPUExecutionProvider", "CUDAExecutionProvider"]), ["CUDAExecutionProvider", "CPUExecutionProvider"])
        self.assertEqual(_providers(["AzureExecutionProvider", "CPUExecutionProvider"]), ["CPUExecutionProvider"])

    def test_a_reader_without_face_points_asks_for_none(self):
        self.assertEqual(self.phone.ask("GET", "/v1/status")[1]["face"], [])

    def test_face_points_travel_with_their_numbers(self):
        def ask(points, sent):
            frames = [{**frame(i), "face": [0.5, 0.4] * sent} for i in range(20)]
            return self.phone.ask("POST", "/v1/sign", json.dumps({"aspect": 0.75, "frames": frames, "face_points": points}).encode())[0]
        self.assertEqual(ask([33, 263], 2), 200)
        self.assertEqual(ask([33, 263], 3), 422)
        self.assertEqual(ask([33, FACE_MESH], 2), 422)


class FacePointsTest(unittest.TestCase):
    def setUp(self):
        self.spec = Spec(MODELS / "sign_reader_v3.json")
        self.points = sorted(self.spec.raw["face_points"])
        mesh = [round(v, 4) for k in range(FACE_MESH) for v in (0.3 + k / 2000, 0.2 + k / 4000)]
        self.whole = [{**frame(i), "face": mesh} for i in range(40)]
        self.few = [{**f, "face": [v for k in self.points for v in mesh[2 * k : 2 * k + 2]]} for f in self.whole]

    def build(self, frames):
        return raw218({**self.spec.raw, "frames": self.spec.frames}, frames, 0.75)

    def test_the_points_sent_give_the_model_what_the_whole_mesh_would(self):
        built = self.build(spread_face(self.few, self.points))
        np.testing.assert_array_equal(built, self.build(self.whole))
        self.assertTrue((built[:, -1] == 1).all())

    def test_a_reader_missing_a_point_takes_the_face_as_unseen(self):
        short = [{**f, "face": f["face"][2:]} for f in self.few]
        built = self.build(spread_face(short, self.points[1:]))
        self.assertTrue(np.isfinite(built).all())
        self.assertFalse(built[:, 150:-4].any() or built[:, -1].any())

    def test_the_station_asks_for_every_point_its_readers_take(self):
        with tempfile.TemporaryDirectory() as d:
            isl = Readers(Path(d), log=lambda *_: None)
            isl._order = [SimpleNamespace(spec=self.spec)]
            self.assertEqual(isl.face_points, self.points)


if __name__ == "__main__":
    unittest.main()
