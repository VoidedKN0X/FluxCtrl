#!/usr/bin/env python3
"""A stand-in for a Fluxer server with made-up data, for testing FluxCtrl without an account (development tool).

  python3 -I tools/fluxmock.py <port>

Serves on 127.0.0.1:<port> (the Android emulator reaches it as http://10.0.2.2:<port>): instance discovery, sign-in
with a real ALTCHA proof of work (PBKDF2-SHA256), the Gateway (Hello, Ready, heartbeat acks, Lazy Request, voice
joins answered with a Voice Server Update), messages, reactions, typing, pins, threads, search, the inbox and
friends. Sent messages, reactions and typing come back as Gateway events. Sign in as `tester` / `test-password`.
  curl 'http://127.0.0.1:<port>/mock/say?channel=ID&user=ID&text=hi'      someone writes
  curl 'http://127.0.0.1:<port>/mock/typing?channel=ID&user=ID'           someone types
  curl 'http://127.0.0.1:<port>/mock/ring?channel=ID&user=ID'             someone calls you
  curl 'http://127.0.0.1:<port>/mock/push?channel=ID&text=hi[&type=call_ring]'  an encrypted push for the
      registered UnifiedPush device (base64; hand it to a debug build with --es push_b64)
Set LIVEKIT_URL (for example ws://10.0.2.2:7880) to hand out a local LiveKit dev server in voice grants, with
LIVEKIT_KEY/LIVEKIT_SECRET for its tokens (the dev server's defaults are devkey/secret). Only synthetic data; binds to
127.0.0.1 only. A port of FluxCtrl for Linux's tools/fluxmock.py, without its recording."""
import base64, hashlib, hmac, json, os, sys, threading, time, urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 18480
HOST_FOR_CLIENT = os.environ.get("MOCK_HOST", "10.0.2.2")
BASE = f"http://{HOST_FOR_CLIENT}:{PORT}"
LIVEKIT_URL = os.environ.get("LIVEKIT_URL", "")
LK_KEY, LK_SECRET = os.environ.get("LIVEKIT_KEY", "devkey"), os.environ.get("LIVEKIT_SECRET", "secret")
EPOCH = 1420070400000
SECRET = os.urandom(16)
LOCK = threading.Lock()
CLIENTS = []
SEQ = [0]
_n = [0]

def snowflake():
    with LOCK:
        _n[0] += 1
        return str(((int(time.time() * 1000) - EPOCH) << 22) | (_n[0] & 0x3FFFFF))

def old_id(days_ago, k=0):
    return str(((int(time.time() * 1000) - EPOCH - days_ago * 86400000) << 22) | k)

def now_iso():
    return time.strftime("%Y-%m-%dT%H:%M:%S.000Z", time.gmtime())

def u(uid, name, display=None):
    return {"id": uid, "username": name, "discriminator": "0000", "global_name": display, "avatar": None, "flags": 0, "bot": False}

ME = dict(u("1001", "tester", "Test Person"), email="tester@example.invalid", verified=True)
ALEX, SAM, KIM, LOU = u("1002", "alex", "Alex"), u("1003", "sam", "Sam"), u("1004", "kim", "Kim"), u("1005", "lou", "Lou")
PEOPLE = {x["id"]: x for x in (ME, ALEX, SAM, KIM, LOU)}
G = "2001"
CH = {"cat": "2101", "general": "2102", "random": "2103", "voice": "2104", "news": "2105", "forum": "2106", "link": "2107", "rules": "2108"}
DM_ALEX, DM_SAM, GROUP, NOTES = "3001", "3002", "3003", "3004"
THREAD = "2201"

MESSAGES = {}  # channel -> list, oldest first

def msg(cid, author, content, mid=None, **kw):
    m = {"id": mid or snowflake(), "channel_id": cid, "author": author, "type": 0, "flags": 0, "content": content, "timestamp": now_iso(),
         "edited_timestamp": None, "pinned": False, "mention_everyone": False, "mentions": [], "mention_roles": [], "embeds": [],
         "attachments": [], "stickers": [], "reactions": []}
    if cid in CH.values() or cid == THREAD:
        m["guild_id"] = G
    m.update(kw)
    for tok in content.split("<@")[1:]:
        uid = tok.split(">")[0].lstrip("!")
        if uid in PEOPLE:
            m["mentions"].append(PEOPLE[uid])
    MESSAGES.setdefault(cid, []).append(m)
    return m

# The made-up history.
for i, (who, text) in enumerate([(ALEX, "Welcome to the **test community**! Read the rules in <#2108>."), (SAM, "Hi all :wave: has anyone tried the new build?"),
                                 (KIM, "Yes, works fine here. `fluxctrl --version` says 0.1.0"), (ALEX, "> quoted text\nand a reply below it"),
                                 (SAM, "||spoiler|| and a link: https://example.org"), (ALEX, "<@1001> can you check the notifications?")]):
    msg(CH["general"], who, text, mid=old_id(2, 10 + i))
MESSAGES[CH["general"]][1]["reactions"] = [{"emoji": {"id": None, "name": "👋"}, "count": 2, "me": False}]
MESSAGES[CH["general"]][3]["pinned"] = True
msg(CH["random"], KIM, "Random thoughts go here.", mid=old_id(3, 1))
msg(CH["news"], ALEX, "# Release notes\n- faster\n- smaller", mid=old_id(4, 1))
msg(CH["rules"], ALEX, "1. Be kind\n2. No spam", mid=old_id(5, 1))
msg(DM_ALEX, ALEX, "Hey, are you there?", mid=old_id(1, 1))
msg(DM_ALEX, ME, "Yes! Testing FluxCtrl.", mid=old_id(1, 2))
msg(DM_ALEX, ALEX, "Great, call me when you can.", mid=old_id(0, 3))
msg(DM_SAM, SAM, "See you tomorrow", mid=old_id(6, 1))
msg(GROUP, KIM, "Group plans for the weekend?", mid=old_id(1, 5))
msg(THREAD, SAM, "Thread about the build", mid=old_id(2, 50))
SAVED = []

def last(cid):
    l = MESSAGES.get(cid)
    return l[-1]["id"] if l else None

def channel(cid, kind, name=None, parent=None, pos=0, **kw):
    c = {"id": cid, "type": kind, "guild_id": G, "name": name, "parent_id": parent, "position": pos, "permission_overwrites": [], "nsfw": False,
         "rate_limit_per_user": 0, "last_message_id": last(cid), "topic": None}
    c.update(kw)
    return c

def guild():
    return {"id": G, "properties": {"id": G, "name": "Test community", "icon": None, "owner_id": ALEX["id"], "description": "Made-up data for testing FluxCtrl",
            "default_message_notifications": 0, "features": []},
            "roles": [{"id": G, "name": "@everyone", "color": 0, "position": 0, "hoist": False, "permissions": str((1 << 10) | (1 << 11) | (1 << 6) | (1 << 15) | (1 << 16) | (1 << 14) | (1 << 20) | (1 << 21) | (1 << 35) | (1 << 38)), "mentionable": False},
                      {"id": "2301", "name": "mods", "color": 0x4ADE80, "position": 2, "hoist": True, "permissions": str(1 << 13), "mentionable": True}],
            "channels": [channel(CH["cat"], 4, "Text", pos=0), channel(CH["general"], 0, "general", CH["cat"], 0, topic="Talk about **anything**"),
                         channel(CH["random"], 0, "random", CH["cat"], 1), channel(CH["news"], 5, "news", CH["cat"], 2), channel(CH["rules"], 0, "rules", None, 0),
                         channel(CH["forum"], 15, "ideas", CH["cat"], 3), channel(CH["link"], 998, "website", CH["cat"], 4, url="https://example.org"),
                         channel(CH["voice"], 2, "Lounge", CH["cat"], 5)],
            "threads": [channel(THREAD, 11, "build talk", CH["general"], 0, thread_metadata={"archived": False, "locked": False}, member_count=2, message_count=1)],
            "emojis": [{"id": "2401", "name": "blob", "animated": False}], "stickers": [],
            "members": [{"user": ME, "roles": [], "nick": None, "joined_at": "2026-01-01T00:00:00.000Z"},
                        {"user": ALEX, "roles": ["2301"], "nick": "Alex (mod)", "joined_at": "2025-06-01T00:00:00.000Z"}],
            "member_count": 4, "online_count": 2, "voice_states": [], "joined_at": "2026-01-01T00:00:00.000Z"}

def private_channels():
    return [{"id": DM_ALEX, "type": 1, "recipients": [ALEX], "last_message_id": last(DM_ALEX)},
            {"id": DM_SAM, "type": 1, "recipients": [SAM], "last_message_id": last(DM_SAM)},
            {"id": GROUP, "type": 3, "name": None, "owner_id": KIM["id"], "recipients": [KIM, SAM], "last_message_id": last(GROUP)},
            {"id": NOTES, "type": 999, "recipients": [], "last_message_id": None}]

SETTINGS = {"status": "online", "custom_status": None, "guild_folders": [{"id": None, "guild_ids": [G]}]}
GUILD_SETTINGS = {None: {"guild_id": None, "message_notifications": 0, "muted": False, "mute_config": None, "suppress_everyone": False, "suppress_roles": False, "mobile_push": True, "channel_overrides": {}, "version": 1},
                  G: {"guild_id": G, "message_notifications": 0, "muted": False, "mute_config": None, "suppress_everyone": False, "suppress_roles": False, "mobile_push": True, "channel_overrides": {}, "version": 1}}
RELATIONSHIPS = {ALEX["id"]: 1, SAM["id"]: 1, KIM["id"]: 3, LOU["id"]: 4}

def ready(session):
    return {"v": 1, "user": ME, "session_id": session, "guilds": [guild()], "private_channels": private_channels(),
            "users": [ALEX, SAM, KIM, LOU],
            "read_states": [{"id": CH["general"], "last_message_id": MESSAGES[CH["general"]][2]["id"], "mention_count": 1},
                            {"id": DM_SAM, "last_message_id": last(DM_SAM), "mention_count": 0},
                            {"id": DM_ALEX, "last_message_id": MESSAGES[DM_ALEX][1]["id"], "mention_count": 1}],
            "user_guild_settings": list(GUILD_SETTINGS.values()), "user_settings": SETTINGS,
            "relationships": [{"id": k, "type": v, "user": PEOPLE[k]} for k, v in RELATIONSHIPS.items()],
            "presences": [{"user": {"id": ALEX["id"]}, "status": "online", "custom_status": {"text": "Testing things", "emoji_name": "🧪"}},
                          {"user": {"id": SAM["id"]}, "status": "idle"}],
            "notes": {ALEX["id"]: "Made-up test friend"}, "pinned_dms": [], "sessions": [{"session_id": session, "status": SETTINGS["status"]}]}

# ---------------------------------------------------------------- ALTCHA (as Fluxer's default, a smaller cost for speed)
def challenge():
    nonce, salt = os.urandom(16), os.urandom(16)
    counter = 100 + int.from_bytes(os.urandom(2), "big") % 300
    key = hashlib.pbkdf2_hmac("sha256", nonce + counter.to_bytes(4, "big"), salt, 2000, 32)
    params = {"algorithm": "PBKDF2/SHA-256", "nonce": nonce.hex(), "salt": salt.hex(), "cost": 2000, "keyLength": 32, "keyPrefix": key[:16].hex(), "expiresAt": int(time.time()) + 600}
    sig = hmac.new(SECRET, json.dumps(params, sort_keys=True).encode(), "sha256").hexdigest()
    return {"parameters": params, "signature": sig}

def check(token):
    try:
        v = json.loads(base64.b64decode(token))
        p = v["challenge"]["parameters"]
        if hmac.new(SECRET, json.dumps(p, sort_keys=True).encode(), "sha256").hexdigest() != v["challenge"]["signature"]: return False
        key = hashlib.pbkdf2_hmac("sha256", bytes.fromhex(p["nonce"]) + int(v["solution"]["counter"]).to_bytes(4, "big"), bytes.fromhex(p["salt"]), p["cost"], p["keyLength"])
        return key.hex() == v["solution"]["derivedKey"] and key.hex().startswith(p["keyPrefix"])
    except Exception:
        return False

TOKEN = "flx_mock.token-for-tests-only"
DEVICES = []  # push registrations (mobile-devices bodies)

def webpush_encrypt(dev, payload):
    """RFC 8291 aes128gcm, as Fluxer encrypts a push for a registered device (needs python3-cryptography)."""
    from cryptography.hazmat.primitives.asymmetric import ec
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
    from cryptography.hazmat.primitives import serialization
    def b64d(x): return base64.urlsafe_b64decode(x + "=" * (-len(x) % 4))
    ua_pub = b64d(dev["encryption_key"]); auth = b64d(dev["auth_secret"])
    peer = ec.EllipticCurvePublicKey.from_encoded_point(ec.SECP256R1(), ua_pub)
    eph = ec.generate_private_key(ec.SECP256R1())
    as_pub = eph.public_key().public_bytes(serialization.Encoding.X962, serialization.PublicFormat.UncompressedPoint)
    shared = eph.exchange(ec.ECDH(), peer)
    def hk(salt, ikm, info, n):
        prk = hmac.new(salt, ikm, "sha256").digest()
        return hmac.new(prk, info + b"\x01", "sha256").digest()[:n]
    ikm = hk(auth, shared, b"WebPush: info\x00" + ua_pub + as_pub, 32)
    salt = os.urandom(16)
    cek = hk(salt, ikm, b"Content-Encoding: aes128gcm\x00", 16)
    nonce = hk(salt, ikm, b"Content-Encoding: nonce\x00", 12)
    ct = AESGCM(cek).encrypt(nonce, payload + b"\x02", None)
    return salt + (4096).to_bytes(4, "big") + bytes([65]) + as_pub + ct

# ---------------------------------------------------------------- LiveKit token (HS256 JWT), for a local dev server
def lk_token(room, identity, name):
    def b64(b): return base64.urlsafe_b64encode(b).rstrip(b"=").decode()
    head = b64(json.dumps({"alg": "HS256", "typ": "JWT"}).encode())
    now = int(time.time())
    body = b64(json.dumps({"iss": LK_KEY, "sub": identity, "name": name, "nbf": now - 10, "exp": now + 3600,
                           "video": {"room": room, "roomJoin": True, "canPublish": True, "canSubscribe": True}}).encode())
    sig = b64(hmac.new(LK_SECRET.encode(), f"{head}.{body}".encode(), "sha256").digest())
    return f"{head}.{body}.{sig}"

# A second call participant for testing calls on the PC (headless Chromium with fake media opens it); it reports
# what it receives to /mock/report, which goes to the mock's output.
PEER_PAGE = """<!DOCTYPE html><html><head><meta charset="utf-8"><script src="/mock/livekit.js"></script></head><body><script>
const LK = window.LivekitClient;
const rep = (o) => fetch('/mock/report', {method: 'POST', body: JSON.stringify(o)});
(async () => {
  const q = new URLSearchParams(location.search);
  const t = await (await fetch('/mock/peer-token?room=' + (q.get('room') || 'dm-3001'))).json();
  const room = new LK.Room();
  room.on(LK.RoomEvent.ParticipantConnected, (p) => rep({ev: 'joined', who: p.identity}))
    .on(LK.RoomEvent.ParticipantDisconnected, (p) => rep({ev: 'left', who: p.identity}))
    .on(LK.RoomEvent.TrackSubscribed, (tr, pub, p) => { rep({ev: 'subscribed', kind: tr.kind, from: p.identity}); if (tr.kind === 'audio') document.body.appendChild(tr.attach()); })
    .on(LK.RoomEvent.TrackUnsubscribed, (tr, pub, p) => rep({ev: 'unsubscribed', kind: tr.kind, from: p.identity}))
    .on(LK.RoomEvent.TrackMuted, (pub, p) => rep({ev: 'muted', kind: pub.kind, from: p.identity}))
    .on(LK.RoomEvent.TrackUnmuted, (pub, p) => rep({ev: 'unmuted', kind: pub.kind, from: p.identity}));
  try {
    await room.connect(t.url, t.token);
    await room.localParticipant.enableCameraAndMicrophone();
    rep({ev: 'peer-ready', room: room.name});
  } catch (e) { rep({ev: 'peer-error', msg: String(e && e.message || e)}); }
  setInterval(() => {
    for (const p of room.remoteParticipants.values())
      rep({ev: 'state', who: p.identity, level: p.audioLevel, tracks: [...p.trackPublications.values()].map((x) => x.kind + ':' + (x.isMuted ? 'muted' : 'on') + ':' + (x.isSubscribed ? 'sub' : '-'))});
  }, 3000);
})();
</script></body></html>"""

# ---------------------------------------------------------------- WebSocket
class Ws:
    def __init__(self, conn):
        self.c = conn; self.lock = threading.Lock(); self.buf = b""
    def need(self, n):
        while len(self.buf) < n:
            d = self.c.recv(65536)
            if not d: raise EOFError
            self.buf += d
        out, self.buf = self.buf[:n], self.buf[n:]; return out
    def recv(self):
        while True:
            h = self.need(2); op = h[0] & 0x0f; ln = h[1] & 0x7f; masked = h[1] & 0x80
            if ln == 126: ln = int.from_bytes(self.need(2), "big")
            elif ln == 127: ln = int.from_bytes(self.need(8), "big")
            mask = self.need(4) if masked else b"\0\0\0\0"
            data = bytes(b ^ mask[i % 4] for i, b in enumerate(self.need(ln)))
            if op == 8: raise EOFError
            if op == 9:
                self.raw(0x8A, data); continue
            if op in (1, 2): return data.decode()
    def raw(self, first, p):
        n = len(p)
        hdr = bytes([first]) + (bytes([n]) if n < 126 else bytes([126]) + n.to_bytes(2, "big") if n < 65536 else bytes([127]) + n.to_bytes(8, "big"))
        with self.lock: self.c.sendall(hdr + p)
    def send(self, text):
        self.raw(0x81, text.encode())

def dispatch(t, d, only=None):
    with LOCK:
        SEQ[0] += 1
        m = json.dumps({"op": 0, "t": t, "s": SEQ[0], "d": d})
        for c in list(only and [only] or CLIENTS):
            try: c.send(m)
            except Exception:
                if c in CLIENTS: CLIENTS.remove(c)

def gateway(conn):
    ws = Ws(conn)
    ws.send(json.dumps({"op": 10, "d": {"heartbeat_interval": 41250}}))
    try:
        while True:
            v = json.loads(ws.recv())
            op, d = v.get("op"), v.get("d") or {}
            if op == 1:
                ws.send(json.dumps({"op": 11}))
            elif op == 2:
                if d.get("token") != TOKEN:
                    ws.raw(0x88, (4004).to_bytes(2, "big") + b"Authentication failed"); return
                with LOCK: CLIENTS.append(ws)
                dispatch("READY", ready("s" + os.urandom(4).hex()), only=ws)
            elif op == 6:
                with LOCK: CLIENTS.append(ws)
                dispatch("RESUMED", {}, only=ws)
            elif op == 3:
                SETTINGS["status"] = d.get("status", "online")
                dispatch("SESSIONS_REPLACE", [{"session_id": "all", "status": SETTINGS["status"]}])
            elif op == 14:
                for gid, sub in (d.get("subscriptions") or {}).items():
                    for cid, ranges in (sub.get("member_list_channels") or {}).items():
                        items = [{"group": {"id": "2301", "count": 1}}, {"member": {"user": ALEX, "roles": ["2301"], "nick": "Alex (mod)", "presence": {"status": "online"}}},
                                 {"group": {"id": "online", "count": 1}}, {"member": {"user": ME, "roles": [], "presence": {"status": SETTINGS["status"]}}},
                                 {"group": {"id": "offline", "count": 2}}, {"member": {"user": SAM, "roles": [], "presence": {"status": "offline"}}}, {"member": {"user": KIM, "roles": []}}]
                        dispatch("GUILD_MEMBER_LIST_UPDATE", {"guild_id": gid, "id": "everyone", "member_count": 4, "online_count": 2,
                                 "groups": [{"id": "2301", "count": 1}, {"id": "online", "count": 1}, {"id": "offline", "count": 2}],
                                 "ops": [{"op": "SYNC", "range": [0, 99], "items": items}]}, only=ws)
            elif op == 8:
                ids = d.get("user_ids") or []
                dispatch("GUILD_MEMBERS_CHUNK", {"guild_id": d.get("guild_id"), "members": [{"user": PEOPLE[i], "roles": []} for i in ids if i in PEOPLE], "not_found": [i for i in ids if i not in PEOPLE], "nonce": d.get("nonce")}, only=ws)
            elif op == 4:
                cid, gid = d.get("channel_id"), d.get("guild_id")
                conn_id = d.get("connection_id") or ("conn" + os.urandom(3).hex())
                vs = {"guild_id": gid, "channel_id": cid, "user_id": ME["id"], "connection_id": conn_id, "session_id": "x", "self_mute": d.get("self_mute", False), "self_deaf": False, "self_video": d.get("self_video", False), "mute": False, "deaf": False}
                dispatch("VOICE_STATE_UPDATE", vs)
                if cid and not d.get("connection_id"):
                    room = f"{gid or 'dm'}-{cid}"
                    endpoint = LIVEKIT_URL or "wss://livekit.invalid"
                    tok = lk_token(room, f"user_{ME['id']}_{conn_id}", ME["global_name"]) if LIVEKIT_URL else "not-a-real-token"
                    dispatch("VOICE_SERVER_UPDATE", {"guild_id": gid, "channel_id": cid, "connection_id": conn_id, "endpoint": endpoint, "token": tok}, only=ws)
                    if gid is None:
                        dispatch("CALL_CREATE", {"channel_id": cid, "message_id": snowflake(), "ringing": [], "voice_states": [vs]})
    except Exception:
        pass
    with LOCK:
        if ws in CLIENTS: CLIENTS.remove(ws)

# ---------------------------------------------------------------- HTTP
def well_known():
    return {"api_code_version": 1, "endpoints": {"api": BASE + "/api", "api_public": BASE + "/api", "gateway": BASE.replace("http://", "ws://") + "/gateway",
            "media": BASE + "/media", "invite": BASE + "/invite", "webapp": BASE},
            "captcha": {"provider": "altcha"}, "features": {"account_identity": "username", "voice_enabled": True},
            "registration": {"mode": "open"}, "sso": {"enabled": False}, "app_public": {"branding": {"product_name": "Fluxer (mock)"}},
            "limits": {"rules": [{"id": "default", "overrides": {"max_message_length": 2000}}]}}

PNG = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==")

class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def reply(self, status, body=b"", ctype="application/json"):
        if isinstance(body, (dict, list)): body = json.dumps(body).encode()
        self.send_response(status)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        if self.command != "HEAD": self.wfile.write(body)
    def body(self):
        n = int(self.headers.get("Content-Length") or 0)
        return self.rfile.read(n) if n else b""
    def authed(self):
        return self.headers.get("Authorization") == TOKEN
    def handle_any(self):
        if self.headers.get("Upgrade", "").lower() == "websocket":
            key = self.headers["Sec-WebSocket-Key"]
            acc = base64.b64encode(hashlib.sha1((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").encode()).digest()).decode()
            self.wfile.write(f"HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: {acc}\r\n\r\n".encode())
            self.wfile.flush()
            gateway(self.connection)
            self.close_connection = True
            return
        url = urllib.parse.urlparse(self.path); q = dict(urllib.parse.parse_qsl(url.query))
        raw = self.body()
        m, p = self.command, url.path
        if p == "/.well-known/fluxer": return self.reply(200, well_known())
        if p.startswith("/media/"): return self.reply(200, PNG, "image/png")
        if p == "/mock/peer.html":
            return self.reply(200, PEER_PAGE.encode(), "text/html")
        if p == "/mock/livekit.js":
            js_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "call", "livekit-client.umd.js")
            return self.reply(200, open(js_path, "rb").read(), "text/javascript")
        if p == "/mock/peer-token":
            who = PEOPLE.get(q.get("user", ALEX["id"]), ALEX)
            return self.reply(200, {"url": os.environ.get("PEER_LIVEKIT_URL", LIVEKIT_URL), "token": lk_token(q.get("room", "dm-" + DM_ALEX), f"user_{who['id']}_peer", who["global_name"])})
        if p == "/mock/report":
            print("peer:", raw.decode(errors="replace"), flush=True)
            return self.reply(204)
        if p.startswith("/mock/"):
            cid, uid = q.get("channel", DM_ALEX), q.get("user", ALEX["id"])
            if p == "/mock/say":
                mm = msg(cid, PEOPLE.get(uid, ALEX), q.get("text", "Hello"))
                dispatch("MESSAGE_CREATE", dict(mm, channel_type=0))
            elif p == "/mock/typing":
                dispatch("TYPING_START", {"channel_id": cid, "user_id": uid, "timestamp": int(time.time()), "guild_id": G if cid in CH.values() else None})
            elif p == "/mock/ring":
                dispatch("CALL_CREATE", {"channel_id": cid, "message_id": snowflake(), "region": None, "ringing": [ME["id"]], "voice_states": [{"user_id": uid, "channel_id": cid, "connection_id": "c1", "guild_id": None, "self_mute": False, "self_deaf": False, "self_video": False, "mute": False, "deaf": False}]})
            elif p == "/mock/push":
                if not DEVICES: return self.reply(404, {"error": "no push device registered"})
                kind = q.get("type", "message")
                payload = {"type": kind, "title": q.get("title", "Sam"), "body": q.get("text", "Pushed hello"), "data": {"channel_id": cid, "type": kind, "caller_name": PEOPLE.get(uid, ALEX)["global_name"]}}
                return self.reply(200, {"b64": base64.b64encode(webpush_encrypt(DEVICES[-1], json.dumps(payload).encode())).decode(), "endpoint": DEVICES[-1]["token"]})
            elif p == "/mock/hangup":
                dispatch("CALL_DELETE", {"channel_id": cid})
            return self.reply(200, {"ok": True})
        if not p.startswith("/api/v1/"): return self.reply(404, {"code": "NOT_FOUND", "message": "Not found."})
        p = p[len("/api/v1"):]
        parts = p.strip("/").split("/")
        def js():
            try: return json.loads(raw or b"{}")
            except Exception: return {}
        if m == "POST" and p == "/auth/login":
            tok = self.headers.get("X-Captcha-Token")
            if not tok or not check(tok):
                return self.reply(400, {"code": "CAPTCHA_REQUIRED" if not tok else "INVALID_CAPTCHA", "message": "Captcha required", "captcha_provider": "altcha", "altcha_challenge": challenge()})
            b = js()
            if b.get("login") != "tester" or b.get("password") != "test-password":
                return self.reply(400, {"code": "INVALID_FORM_BODY", "message": "Input validation failed", "errors": [{"path": "login", "code": "INVALID_LOGIN_OR_PASSWORD", "message": "Invalid login or password."}]})
            return self.reply(200, {"token": TOKEN, "user_id": ME["id"]})
        if not self.authed(): return self.reply(401, {"code": "UNAUTHORIZED", "message": "Unauthorized"})
        if m == "POST" and p == "/auth/logout": return self.reply(204)
        if m == "POST" and p == "/users/@me/mobile-devices":
            b = js()
            if b.get("platform") != "android_unified_push" or not b.get("encryption_key"): return self.reply(400, {"code": "INVALID_FORM_BODY", "message": "bad device"})
            DEVICES.append(b); print("push device registered:", b.get("token"), flush=True); return self.reply(200, {"device_id": "0" * 32})
        if m == "POST" and p == "/users/@me/mobile-devices/unregister":
            DEVICES[:] = [d for d in DEVICES if d.get("token") != js().get("token")]; print("push device unregistered", flush=True); return self.reply(204)
        if parts[0] == "channels" and len(parts) >= 2:
            cid = parts[1]
            if len(parts) == 3 and parts[2] == "messages":
                if m == "GET":
                    l = MESSAGES.get(cid, [])
                    if "before" in q: l = [x for x in l if int(x["id"]) < int(q["before"])]
                    if "after" in q: l = [x for x in l if int(x["id"]) > int(q["after"])]
                    return self.reply(200, list(reversed(l[-int(q.get("limit", 50)):])))
                ctype = self.headers.get("Content-Type", "")
                atts = []
                if ctype.startswith("multipart/"):
                    part = raw.split(b'name="payload_json"', 1)[1].split(b"\r\n\r\n", 1)[1].split(b"\r\n--", 1)[0]
                    b = json.loads(part)
                    for a in b.get("attachments", []):
                        atts.append({"id": snowflake(), "filename": a.get("filename", "file"), "content_type": "image/png" if a.get("filename", "").endswith(".png") else "application/octet-stream", "size": 68, "url": BASE + "/media/attachments/x.png", "proxy_url": BASE + "/media/attachments/x.png", "width": 1, "height": 1, "flags": 0})
                else:
                    b = js()
                ref = (b.get("message_reference") or {}).get("message_id")
                mm = msg(cid, ME, b.get("content") or "", nonce=b.get("nonce"), attachments=atts, type=19 if ref else 0, message_reference={"channel_id": cid, "message_id": ref} if ref else None)
                dispatch("MESSAGE_CREATE", dict(mm, channel_type=0))
                return self.reply(200, mm)
            if len(parts) == 4 and parts[2] == "messages" and parts[3] == "pins":
                return self.reply(200, {"items": [{"message": x, "pinned_at": now_iso()} for x in MESSAGES.get(cid, []) if x.get("pinned")], "has_more": False})
            if len(parts) == 4 and parts[2] == "messages":
                mid = parts[3]
                for x in MESSAGES.get(cid, []):
                    if x["id"] == mid:
                        if m == "PATCH":
                            x["content"] = js().get("content", x["content"]); x["edited_timestamp"] = now_iso()
                            dispatch("MESSAGE_UPDATE", x); return self.reply(200, x)
                        if m == "DELETE":
                            MESSAGES[cid].remove(x); dispatch("MESSAGE_DELETE", {"id": mid, "channel_id": cid, "guild_id": x.get("guild_id")}); return self.reply(204)
                return self.reply(404, {"code": "UNKNOWN_MESSAGE", "message": "Unknown message"})
            if "reactions" in parts and parts[-1] == "@me":
                mid, emoji = parts[3], urllib.parse.unquote(parts[5])
                e = {"id": emoji.split(":")[1], "name": emoji.split(":")[0]} if ":" in emoji else {"id": None, "name": emoji}
                dispatch("MESSAGE_REACTION_ADD" if m == "PUT" else "MESSAGE_REACTION_REMOVE", {"user_id": ME["id"], "channel_id": cid, "message_id": mid, "emoji": e, "guild_id": G if cid in CH.values() else None})
                return self.reply(204)
            if len(parts) == 3 and parts[2] == "typing": return self.reply(204)
            if len(parts) == 4 and parts[2] == "pins":
                for x in MESSAGES.get(cid, []):
                    if x["id"] == parts[3]: x["pinned"] = m == "PUT"; dispatch("MESSAGE_UPDATE", x)
                dispatch("CHANNEL_PINS_UPDATE", {"channel_id": cid, "last_pin_timestamp": now_iso()})
                return self.reply(204)
            if parts[2:3] == ["threads"] and len(parts) == 4 and parts[3].startswith("search"):
                th = [channel(THREAD, 11, "build talk", CH["general"], 0, thread_metadata={"archived": False}, member_count=2, message_count=1)] if q.get("archived") != "true" and cid == CH["general"] else []
                return self.reply(200, {"threads": th, "first_messages": [MESSAGES[THREAD][0]] if th else [], "has_more": False, "total_results": len(th)})
            if parts[2:3] == ["call"]: return self.reply(204)
            if parts[2:3] == ["invites"]: return self.reply(200, {"code": "testcode"})
            if len(parts) == 2 and m == "GET":
                for c in guild()["channels"] + guild()["threads"] + private_channels():
                    if c["id"] == cid: return self.reply(200, c)
                return self.reply(404, {"code": "UNKNOWN_CHANNEL", "message": "Unknown channel"})
            return self.reply(204)
        if p == "/read-states/ack" or p == "/read-states/ack-bulk":
            for r in js().get("read_states", []):
                dispatch("MESSAGE_ACK", {"channel_id": r["channel_id"], "message_id": r["message_id"], "mention_count": 0, "manual": r.get("manual", False)})
            return self.reply(204)
        if p == "/users/@me/mentions": return self.reply(200, [x for l in MESSAGES.values() for x in l if any(u_["id"] == ME["id"] for u_ in x["mentions"])][::-1])
        if p == "/users/@me/saved-messages":
            if m == "POST":
                b = js(); SAVED.extend(x for x in MESSAGES.get(b.get("channel_id"), []) if x["id"] == b.get("message_id")); return self.reply(204)
            return self.reply(200, [{"message": x} for x in SAVED[::-1]])
        if p == "/users/@me/preload-messages":
            return self.reply(200, {c: MESSAGES[c][-1] for c in js().get("channels", []) if MESSAGES.get(c)})
        if p == "/search/messages":
            b = js(); t = (b.get("content") or "").lower()
            hits = [x for l in MESSAGES.values() for x in l if t and t in x["content"].lower()]
            return self.reply(200, {"total": len(hits), "messages": hits[:25]})
        if p == "/users/@me/settings":
            SETTINGS.update(js()); dispatch("USER_SETTINGS_UPDATE", js()); return self.reply(200, SETTINGS)
        if parts[:2] == ["users", "@me"] and len(parts) == 4 and parts[2] == "guilds" and parts[3] == "settings" or (len(parts) == 5 and parts[:3] == ["users", "@me", "guilds"] and parts[4] == "settings"):
            gid = None if parts[3] == "@me" else parts[3]
            s = GUILD_SETTINGS.setdefault(gid, {"guild_id": gid, "channel_overrides": {}, "version": 0})
            s.update(js()); s["version"] = s.get("version", 0) + 1
            dispatch("USER_GUILD_SETTINGS_UPDATE", s); return self.reply(200, s)
        if parts[:3] == ["users", "@me", "relationships"]:
            if len(parts) == 4:
                uid = parts[3]
                if m == "DELETE": RELATIONSHIPS.pop(uid, None); dispatch("RELATIONSHIP_REMOVE", {"id": uid})
                else:
                    t = (js() or {}).get("type") or 1; RELATIONSHIPS[uid] = t; dispatch("RELATIONSHIP_ADD", {"id": uid, "type": t, "user": PEOPLE.get(uid)})
                return self.reply(204)
            name = js().get("username")
            for x in PEOPLE.values():
                if x["username"] == name: RELATIONSHIPS[x["id"]] = 4; dispatch("RELATIONSHIP_ADD", {"id": x["id"], "type": 4, "user": x}); return self.reply(204)
            return self.reply(404, {"code": "UNKNOWN_USER", "message": "Unknown user"})
        if parts[:3] == ["users", "@me", "channels"]:
            if len(parts) == 5 and parts[4] == "pin":
                dispatch("USER_PINNED_DMS_UPDATE", {"pinned_dms": [parts[3]] if m == "PUT" else []}); return self.reply(204)
            b = js(); rid = b.get("recipient_id")
            if rid == ALEX["id"]: return self.reply(200, private_channels()[0])
            c = {"id": snowflake(), "type": 1 if rid else 3, "recipients": [PEOPLE[x] for x in ([rid] if rid else b.get("recipients", [])) if x in PEOPLE], "last_message_id": None}
            dispatch("CHANNEL_CREATE", c); return self.reply(200, c)
        if parts[:3] == ["users", "@me", "notes"]: dispatch("USER_NOTE_UPDATE", {"id": parts[3], "note": js().get("note", "")}); return self.reply(204)
        if len(parts) == 3 and parts[0] == "users" and parts[2].startswith("profile"):
            x = PEOPLE.get(parts[1], ALEX)
            return self.reply(200, {"user": x, "user_profile": {"bio": "A **made-up** person for testing.", "pronouns": "they/them"}, "mutual_guilds": [{"id": G}], "mutual_friends": [SAM]})
        if p == "/users/@me": return self.reply(200, ME)
        if parts[0] == "invites":
            if m == "GET": return self.reply(200, {"code": parts[1], "guild": {"id": G, "name": "Test community"}, "member_count": 4})
            return self.reply(200, {"guild": {"id": G}})
        if m == "GET": return self.reply(404, {"code": "NOT_FOUND", "message": "Not found."})
        return self.reply(204)
    do_GET = do_POST = do_PUT = do_PATCH = do_DELETE = do_HEAD = handle_any

if __name__ == "__main__":
    print(f"fluxmock on 127.0.0.1:{PORT} (clients: {BASE}); sign in as tester / test-password", flush=True)
    ThreadingHTTPServer(("127.0.0.1", PORT), H).serve_forever()
