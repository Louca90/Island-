"""
Island PC — the computer side of Island Music's "PC" screen (Windows).

  • Stream-Deck-style buttons: open apps, links, key shortcuts, lock, sleep… (edit island_pc.json)
  • Volume of each app on its own (Spotify, Discord, games…)
  • The Claude Code session running on this PC, live

Normal use: IslandPC.exe (GitHub release "pc-…"): an icon near the clock, starts with Windows,
the phone finds it by itself on the Wi-Fi and only asks for the code.
From source:  py -m pip install pycaw comtypes psutil pystray pillow  then  py island_pc.py
Windows asks once whether it may use the network: allow "Private networks".
"""
import sys
sys.coinit_flags = 0  # COM in multithreaded mode (set before comtypes is imported): objects may be freed from any thread
import ctypes
import faulthandler
import glob
import json
import os
import secrets
import socket
import subprocess
import sys
import threading
import time
import traceback
import urllib.parse
import urllib.request
import webbrowser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

VERSION = "dev"  # replaced by the build with the release number
DOWNLOAD = "https://github.com/Louca90/Island-/releases/download/pc-latest/"
PORT = 8765
DISCOVERY = 8766
FROZEN = getattr(sys, "frozen", False)
HERE = os.path.join(os.environ.get("APPDATA", os.path.expanduser("~")), "IslandPC") if FROZEN \
    else os.path.dirname(os.path.abspath(__file__))
os.makedirs(HERE, exist_ok=True)
CONF = os.path.join(HERE, "island_pc.json")
LOG = os.path.join(HERE, "log.txt")


def log(msg: str):
    """Small log next to the config (errors, updates) — kept under ~300 KB."""
    try:
        if os.path.exists(LOG) and os.path.getsize(LOG) > 300_000:
            os.replace(LOG, LOG + ".old")
        with open(LOG, "a", encoding="utf-8") as f:
            f.write(time.strftime("%Y-%m-%d %H:%M:%S ") + msg.rstrip() + "\n")
    except Exception:
        pass


LAST_SEEN = {"t": 0.0, "ip": ""}

DEFAULT_BUTTONS = [
    {"label": "Spotify", "color": "#1ED760", "action": {"type": "launch", "target": "spotify:"}},
    {"label": "Discord", "color": "#5865F2", "action": {"type": "launch", "target": "discord:"}},
    {"label": "Navigateur", "color": "#4285F4", "action": {"type": "url", "target": "https://www.google.com"}},
    {"label": "VS Code", "color": "#2F80ED", "action": {"type": "command", "target": "code"}},
    {"label": "Explorateur", "color": "#F2C94C", "action": {"type": "command", "target": "explorer"}},
    {"label": "Capture", "color": "#BB6BD9", "action": {"type": "keys", "target": "win+shift+s"}},
    {"label": "Bureau", "color": "#6FCF97", "action": {"type": "keys", "target": "win+d"}},
    {"label": "Micro", "color": "#FF453A", "icon": "mi:mic", "action": {"type": "toggle", "target": "mic"}},
    {"label": "Enregistrer", "color": "#FF2D55", "icon": "mi:record", "action": {"type": "keys", "target": "win+alt+r"}},
    {"label": "Couper le son", "color": "#EB5757", "icon": "mi:volume_off", "action": {"type": "toggle", "target": "mute"}},
    {"label": "Verrouiller", "color": "#828282", "action": {"type": "lock"}},
    {"label": "Veille", "color": "#2D2D2D", "action": {"type": "sleep"}},
]


def load_conf():
    if os.path.exists(CONF):
        with open(CONF, encoding="utf-8") as f:
            c = json.load(f)
    else:
        c = {}
    changed = False
    if "code" not in c:
        c["code"] = f"{secrets.randbelow(1_000_000):06d}"; changed = True
    if "buttons" not in c:
        c["buttons"] = DEFAULT_BUTTONS; changed = True
    if changed:
        with open(CONF, "w", encoding="utf-8") as f:
            json.dump(c, f, ensure_ascii=False, indent=2)
    return c


CONFIG = load_conf()
_conf_mtime = os.path.getmtime(CONF)


def fresh():
    """Edits to island_pc.json apply right away, no restart."""
    global CONFIG, _conf_mtime
    try:
        m = os.path.getmtime(CONF)
        if m != _conf_mtime:
            CONFIG = load_conf(); _conf_mtime = m
    except Exception:
        pass
    return CONFIG

# ------------------------------------------------------------------ actions

VK = {
    "win": 0x5B, "ctrl": 0x11, "shift": 0x10, "alt": 0x12, "tab": 0x09, "enter": 0x0D, "esc": 0x1B, "space": 0x20,
    "left": 0x25, "up": 0x26, "right": 0x27, "down": 0x28, "delete": 0x2E, "printscreen": 0x2C,
    "playpause": 0xB3, "next": 0xB0, "prev": 0xB1, "volup": 0xAF, "voldown": 0xAE, "mute": 0xAD,
    **{f"f{i}": 0x6F + i for i in range(1, 13)},
}


def press(combo: str):
    """'win+shift+s', 'ctrl+alt+t', 'playpause'… pressed in order, released in reverse."""
    keys = []
    for k in combo.lower().split("+"):
        k = k.strip()
        keys.append(VK[k] if k in VK else ord(k.upper()[0]))
    for k in keys:
        ctypes.windll.user32.keybd_event(k, 0, 0, 0)
    for k in reversed(keys):
        ctypes.windll.user32.keybd_event(k, 0, 2, 0)


def type_text(text: str):
    """Types any text (accents, emoji…) like a keyboard would."""
    class KI(ctypes.Structure):
        _fields_ = [("wVk", ctypes.c_ushort), ("wScan", ctypes.c_ushort), ("dwFlags", ctypes.c_ulong),
                    ("time", ctypes.c_ulong), ("dwExtraInfo", ctypes.c_size_t)]

    class INPUT(ctypes.Structure):
        _fields_ = [("type", ctypes.c_ulong), ("ki", KI), ("pad", ctypes.c_ubyte * 8)]

    data = text.replace("\r\n", "\n").encode("utf-16-le")
    for i in range(0, len(data), 2):
        code = int.from_bytes(data[i:i + 2], "little")
        if code == 10:  # new line = Enter
            press("enter"); continue
        for flags in (4, 4 | 2):  # KEYEVENTF_UNICODE, then key up
            inp = INPUT(type=1, ki=KI(0, code, flags, 0, 0))
            ctypes.windll.user32.SendInput(1, ctypes.byref(inp), ctypes.sizeof(INPUT))


# ------------------------------------------------------------------ toggles (with a state the phone can show)

AWAKE = {"on": False}


def _awake_loop():
    while True:
        k = ctypes.windll.kernel32
        k.SetThreadExecutionState(0x80000003 if AWAKE["on"] else 0x80000000)  # CONTINUOUS | SYSTEM | DISPLAY
        time.sleep(20)


def endpoint(dev):
    from ctypes import POINTER, cast
    from comtypes import CLSCTX_ALL
    from pycaw.pycaw import IAudioEndpointVolume
    ep = getattr(dev, "EndpointVolume", None)
    if ep is None:
        ep = cast(dev.Activate(IAudioEndpointVolume._iid_, CLSCTX_ALL, None), POINTER(IAudioEndpointVolume))
    return ep


def mic():
    _com()
    from pycaw.pycaw import AudioUtilities
    return endpoint(AudioUtilities.GetMicrophone())


PERSONALIZE = r"Software\Microsoft\Windows\CurrentVersion\Themes\Personalize"


def dark_get():
    import winreg
    try:
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, PERSONALIZE) as k:
            return winreg.QueryValueEx(k, "AppsUseLightTheme")[0] == 0
    except OSError:
        return False


def dark_set(on: bool):
    import winreg
    with winreg.OpenKey(winreg.HKEY_CURRENT_USER, PERSONALIZE, 0, winreg.KEY_SET_VALUE) as k:
        for n in ("AppsUseLightTheme", "SystemUsesLightTheme"):
            winreg.SetValueEx(k, n, 0, winreg.REG_DWORD, 0 if on else 1)
    res = ctypes.c_size_t()
    ctypes.windll.user32.SendMessageTimeoutW(0xFFFF, 0x1A, 0, "ImmersiveColorSet", 2, 300, ctypes.byref(res))


def toggle_get(name: str):
    try:
        if name == "mic":
            return AUDIO.call("get", name="mic")
        if name == "mute":
            return AUDIO.call("get", name="mute")
        if name == "dark":
            return dark_get()
        if name == "awake":
            return AWAKE["on"]
    except Exception as e:
        log(f"toggle_get {name}: {e}")
    return None


def toggle_set(name: str, on=None):
    cur = toggle_get(name)
    on = (not cur) if on is None else bool(on)
    if name == "mic":
        AUDIO.call("set", name="mic", on=on)
    elif name == "mute":
        AUDIO.call("set", name="mute", on=on)
    elif name == "dark":
        dark_set(on)
    elif name == "awake":
        AWAKE["on"] = on
    return on


def states():
    out = {}
    try:  # which app keys are open right now
        bs = fresh()["buttons"]
        out["apps"] = {str(i): app_running(b) for i, b in enumerate(bs) if is_app_key(b)}
    except Exception as e:
        log(f"apps state: {e}")
    try:
        out.update(AUDIO.call("states"))
    except Exception:
        pass
    for n in ("dark", "awake"):
        v = toggle_get(n)
        if v is not None:
            out[n] = v
    return out


# ------------------------------------------------------------------ app keys are toggles: open ⇄ close

_lnk_cache = {}


def lnk_target(path: str) -> str:
    if path not in _lnk_cache:
        try:
            r = subprocess.run(["powershell", "-NoProfile", "-Command",
                                f"(New-Object -ComObject WScript.Shell).CreateShortcut('{path}').TargetPath"],
                               capture_output=True, timeout=10, creationflags=0x08000000)
            _lnk_cache[path] = r.stdout.decode("utf-8", "replace").strip()
        except Exception:
            _lnk_cache[path] = ""
    return _lnk_cache[path]


def app_processes(b: dict):
    """Exe names that mean "this key's app is open" (lower-case)."""
    act = b.get("action") or {}
    target = (act.get("target") or "").strip()
    tl = target.lower()
    out = []
    if act.get("process"):
        out += [x.strip() for x in str(act["process"]).split(",") if x.strip()]
    if tl.endswith(".exe"):
        out.append(os.path.basename(target))
    elif tl.endswith(".lnk"):
        t = lnk_target(target)
        if t.lower().endswith(".exe"):
            out.append(os.path.basename(t))
    elif tl.startswith("shell:appsfolder\\"):
        aid = target[len("shell:AppsFolder\\"):]
        if ".exe" in aid.lower():
            out.append(os.path.basename(aid.replace("/", "\\")))
        elif "!" in aid:
            out.append(aid.split("!")[-1] + ".exe")
    elif target.endswith(":") and "\\" not in target:
        out.append(target[:-1] + ".exe")
    lab = (b.get("label") or "").replace(" ", "")
    if lab:
        out.append(lab + ".exe")
    seen = []
    for x in out:
        x = x.lower()
        if x not in seen:
            seen.append(x)
    return seen


_procs = {"t": 0.0, "names": set()}


def running_names():
    if time.time() - _procs["t"] > 1.0:
        import psutil
        names = set()
        for p in psutil.process_iter(["name"]):
            n = p.info.get("name")
            if n:
                names.add(n.lower())
        _procs["names"] = names; _procs["t"] = time.time()
    return _procs["names"]


def is_app_key(b: dict):
    a = b.get("action") or {}
    t, target = a.get("type"), a.get("target") or ""
    return t in ("app", "launch") and a.get("toggle", True) is not False and "://" not in target


def app_running(b: dict):
    names = running_names()
    return any(n in names for n in app_processes(b))


def close_app(b: dict):
    names = [n for n in app_processes(b) if n in running_names()]
    for n in names:  # politely first (lets the app save), then for real
        subprocess.run(f'taskkill /IM "{n}" /T', shell=True, capture_output=True, creationflags=0x08000000)
    time.sleep(2.5)
    _procs["t"] = 0
    for n in names:
        if n in running_names():
            subprocess.run(f'taskkill /IM "{n}" /T /F', shell=True, capture_output=True, creationflags=0x08000000)
    _procs["t"] = 0


def press_button(b: dict):
    """A deck key: app keys open the app, or close it when it's already open."""
    if is_app_key(b) and app_running(b):
        threading.Thread(target=close_app, args=(b,), daemon=True).start()
        return
    run_action(b.get("action") or {})
    _procs["t"] = 0


def run_action(a: dict):
    t, target = a.get("type"), a.get("target", "")
    if t in ("launch", "app"):
        os.startfile(target)
    elif t == "url":
        webbrowser.open(target)
    elif t == "command":
        subprocess.Popen(target, shell=True)
    elif t == "keys":
        press(target)
    elif t == "lock":
        ctypes.windll.user32.LockWorkStation()
    elif t == "sleep":
        subprocess.Popen("rundll32.exe powrprof.dll,SetSuspendState 0,1,0", shell=True)
    elif t == "mute":
        press("mute")
    elif t == "media":
        press(target or "playpause")
    elif t == "text":
        type_text(target)
    elif t == "screenshot":
        press("win+shift+s")
    elif t == "toggle":
        toggle_set(target)
    elif t == "folder":
        os.startfile(os.path.expandvars(os.path.expanduser(target or "~")))
    elif t == "close":  # close an app by its exe name
        subprocess.Popen(f'taskkill /IM "{target}" /F', shell=True, creationflags=0x08000000)
    elif t == "power":
        cmd = {"shutdown": "shutdown /s /t 5", "restart": "shutdown /r /t 5", "logoff": "shutdown /l",
               "hibernate": "shutdown /h"}.get(target)
        if not cmd:
            raise ValueError(f"power : {target}")
        subprocess.Popen(cmd, shell=True, creationflags=0x08000000)
    else:
        raise ValueError(f"action inconnue : {t}")


# ------------------------------------------------------------------ per-app volume (pycaw)

def _com():
    import comtypes
    try:
        comtypes.CoInitializeEx(0)  # COINIT_MULTITHREADED
    except OSError:
        pass  # already initialised in this thread


# All sound work (pycaw / COM) runs in a small helper process (IslandPC.exe --audio), restarted if it dies.
# pycaw/comtypes objects can crash a long-running process when they're freed; this way only the helper can.
import queue as _queue


class _AudioHelper:
    def __init__(self):
        self.p = None
        self.lines = None
        self.lock = threading.Lock()

    def _start(self):
        cmd = [sys.executable] + ([] if FROZEN else [os.path.abspath(__file__)]) + ["--audio"]
        env = {k: v for k, v in os.environ.items() if not k.upper().startswith(("_PYI", "_MEI"))}
        env["PYINSTALLER_RESET_ENVIRONMENT"] = "1"
        self.p = subprocess.Popen(cmd, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
                                  creationflags=0x08000000, env=env)
        q = _queue.Queue()
        self.lines = q
        out = self.p.stdout

        def pump():
            for line in out:
                q.put(line)
            q.put(None)
        threading.Thread(target=pump, daemon=True).start()

    def call(self, op, timeout=10, **kw):
        with self.lock:
            last = None
            for _ in range(2):
                try:
                    if self.p is None or self.p.poll() is not None:
                        self._start()
                    self.p.stdin.write((json.dumps({"op": op, **kw}) + "\n").encode("utf-8"))
                    self.p.stdin.flush()
                    line = self.lines.get(timeout=timeout)
                    if line is None:
                        raise IOError("le module audio s'est arrêté")
                    r = json.loads(line)
                    if "error" in r:
                        raise RuntimeError(r["error"])
                    return r.get("v")
                except RuntimeError:
                    raise
                except Exception as e:
                    last = e
                    try:
                        self.p.kill()
                    except Exception:
                        pass
                    self.p = None
            log(f"audio helper: {last}")
            raise RuntimeError(f"audio indisponible ({last})")


AUDIO = _AudioHelper()


def audio_child():
    """IslandPC.exe --audio: answers sound requests, one JSON line in, one out."""
    _com()
    src = sys.stdin.buffer if sys.stdin else os.fdopen(0, "rb")
    dst = sys.stdout.buffer if sys.stdout else os.fdopen(1, "wb")
    for raw in src:
        try:
            q = json.loads(raw)
            op = q.get("op")
            if op == "snapshot":
                v = _audio_snapshot()
            elif op == "master":
                v = _master_set(q.get("volume"), q.get("muted"))
            elif op == "app":
                v = set_app_volume(q["app"], q.get("volume"), q.get("muted"))
            elif op == "get":
                v = bool((mic() if q["name"] == "mic" else master()).GetMute())
            elif op == "set":
                (mic() if q["name"] == "mic" else master()).SetMute(1 if q["on"] else 0, None); v = True
            elif op == "states":
                v = {"mic": bool(mic().GetMute()), "mute": bool(master().GetMute())}
            else:
                raise ValueError(op)
            out = {"v": v}
        except Exception as e:
            out = {"error": str(e)}
        dst.write((json.dumps(out) + "\n").encode("utf-8"))
        dst.flush()


def _audio_snapshot():
    m = master()
    out = {"master": round(m.GetMasterVolumeLevelScalar() * 100), "muted": bool(m.GetMute()), "apps": audio_apps()}
    m = None
    return out


def _master_set(volume=None, muted=None):
    m = master()
    if volume is not None:
        m.SetMasterVolumeLevelScalar(max(0.0, min(1.0, volume / 100)), None)
    if muted is not None:
        m.SetMute(1 if muted else 0, None)


def audio_apps():
    _com()
    from pycaw.pycaw import AudioUtilities
    apps = {}
    for s in AudioUtilities.GetAllSessions():
        if not s.Process:
            continue
        name = s.Process.name()
        v = s.SimpleAudioVolume
        key = name.lower()
        if key in apps:
            continue
        apps[key] = {"id": key, "name": pretty(name), "volume": round(v.GetMasterVolume() * 100), "muted": bool(v.GetMute())}
    return sorted(apps.values(), key=lambda a: a["name"].lower())


def set_app_volume(app_id: str, volume=None, muted=None):
    _com()
    from pycaw.pycaw import AudioUtilities
    for s in AudioUtilities.GetAllSessions():
        if s.Process and s.Process.name().lower() == app_id:
            if volume is not None:
                s.SimpleAudioVolume.SetMasterVolume(max(0.0, min(1.0, volume / 100)), None)
            if muted is not None:
                s.SimpleAudioVolume.SetMute(1 if muted else 0, None)


def master():
    _com()
    from pycaw.pycaw import AudioUtilities
    dev = AudioUtilities.GetSpeakers()
    ep = getattr(dev, "EndpointVolume", None)
    if ep is None:  # older pycaw
        from ctypes import POINTER, cast
        from comtypes import CLSCTX_ALL
        from pycaw.pycaw import IAudioEndpointVolume
        ep = cast(dev.Activate(IAudioEndpointVolume._iid_, CLSCTX_ALL, None), POINTER(IAudioEndpointVolume))
    return ep


def pretty(exe: str):
    n = exe.rsplit(".", 1)[0]
    known = {"spotify": "Spotify", "discord": "Discord", "chrome": "Chrome", "msedge": "Edge", "firefox": "Firefox",
             "steam": "Steam", "steamwebhelper": "Steam", "vlc": "VLC", "obs64": "OBS", "teams": "Teams"}
    return known.get(n.lower(), n[:1].upper() + n[1:])


# ------------------------------------------------------------------ Claude Code session, live

_feed_cache = {"key": None, "val": None}
_feed_lock = threading.Lock()


def _tail_lines(path, max_bytes=600_000):
    """Only the end of the session file: they grow to tens of MB."""
    size = os.path.getsize(path)
    with open(path, "rb") as fh:
        if size > max_bytes:
            fh.seek(size - max_bytes)
            fh.readline()  # drop the cut line
        return fh.read().decode("utf-8", errors="replace").splitlines()


def claude_feed(session: str = ""):
    """Last messages of a Claude Code session (default: the most recent one). Cached until the file changes."""
    f = session_file(session)
    if not f:
        return {"active": False, "title": "", "items": [], "next": 0}
    st = os.stat(f)
    key = (f, st.st_mtime, st.st_size)
    with _feed_lock:
        if _feed_cache["key"] == key:
            v = dict(_feed_cache["val"]); v["active"] = time.time() - st.st_mtime < 60
            return v
        items, title = [], ""
        for line in _tail_lines(f):
            try:
                e = json.loads(line)
            except Exception:
                continue
            title = os.path.basename(e.get("cwd", "")) or title
            msg = e.get("message") or {}
            role = e.get("type")
            if role not in ("user", "assistant") or e.get("isMeta"):
                continue
            content = msg.get("content")
            blocks = [{"type": "text", "text": content}] if isinstance(content, str) else (content or [])
            for b in blocks:
                if not isinstance(b, dict):
                    continue
                if b.get("type") == "text" and b.get("text", "").strip():
                    t = b["text"].strip()
                    if role == "user" and (t.startswith("<") or t.startswith("Caveat:")):
                        continue  # system notes injected into the conversation, not something you wrote
                    items.append({"role": role, "kind": "text", "text": t[:4000]})
                elif b.get("type") == "tool_use":
                    inp = b.get("input") or {}
                    detail = inp.get("command") or inp.get("file_path") or inp.get("pattern") or inp.get("description") or ""
                    items.append({"role": "assistant", "kind": "tool", "text": f"{b.get('name')} {detail}"[:300]})
        val = {"active": time.time() - st.st_mtime < 60, "title": title, "items": items[-60:], "next": 0}
        _feed_cache["key"], _feed_cache["val"] = key, val
        return val


# ------------------------------------------------------------------ installed apps (for the phone's picker)

_apps_cache = {"t": 0.0, "v": []}


def start_apps():
    if time.time() - _apps_cache["t"] < 300 and _apps_cache["v"]:
        return _apps_cache["v"]
    out = {}
    try:  # everything in the Start menu, Store apps included
        r = subprocess.run(["powershell", "-NoProfile", "-Command",
                            "[Console]::OutputEncoding=[Text.Encoding]::UTF8; Get-StartApps | ConvertTo-Json -Compress"],
                           capture_output=True, timeout=20, creationflags=0x08000000)
        for a in json.loads(r.stdout.decode("utf-8", "replace") or "[]"):
            n, aid = a.get("Name", ""), a.get("AppID", "")
            if n and aid and not any(w in n.lower() for w in ("uninstall", "désinstall", "readme", "documentation")):
                out.setdefault(n.lower(), {"name": n, "target": "shell:AppsFolder\\" + aid})
    except Exception as e:
        log(f"Get-StartApps: {e}")
    if not out:
        for d in (os.path.join(os.environ.get("ProgramData", ""), r"Microsoft\Windows\Start Menu\Programs"),
                  os.path.join(os.environ.get("APPDATA", ""), r"Microsoft\Windows\Start Menu\Programs")):
            for root, _, files in os.walk(d):
                for f in files:
                    if f.lower().endswith((".lnk", ".url")):
                        n = f.rsplit(".", 1)[0]
                        out.setdefault(n.lower(), {"name": n, "target": os.path.join(root, f)})
    _apps_cache["v"] = sorted(out.values(), key=lambda a: a["name"].lower()); _apps_cache["t"] = time.time()
    return _apps_cache["v"]


# ------------------------------------------------------------------ real icons (whatever Windows shows for the app)

_icon_cache = {}


ICON_DIR = os.path.join(HERE, "icons")
_icon_lock = threading.Lock()


def shell_icon_png(parsing_name: str, size: int = 96):
    """PNG of the icon Windows shows for an exe, a shortcut, a folder or a Start-menu app.
    Extracted in a separate little process, one at a time, and kept on disk: the Windows calls involved
    can crash a process, and then only that helper dies — never Island PC."""
    if parsing_name in _icon_cache:
        return _icon_cache[parsing_name]
    import hashlib
    os.makedirs(ICON_DIR, exist_ok=True)
    key = hashlib.sha1(parsing_name.lower().encode("utf-8")).hexdigest()[:20]
    out, miss = os.path.join(ICON_DIR, key + ".png"), os.path.join(ICON_DIR, key + ".none")
    with _icon_lock:
        if parsing_name in _icon_cache:
            return _icon_cache[parsing_name]
        if not os.path.exists(out) and not (os.path.exists(miss) and time.time() - os.path.getmtime(miss) < 86400):
            cmd = [sys.executable] + ([] if FROZEN else [os.path.abspath(__file__)]) + ["--icon", parsing_name, out, str(size)]
            env = {k: v for k, v in os.environ.items() if not k.upper().startswith(("_PYI", "_MEI"))}
            env["PYINSTALLER_RESET_ENVIRONMENT"] = "1"
            try:
                subprocess.run(cmd, timeout=25, env=env, creationflags=0x08000000, capture_output=True)
            except Exception as e:
                log(f"icon helper {parsing_name}: {e}")
            if not os.path.exists(out):
                open(miss, "w").close()
        png = open(out, "rb").read() if os.path.exists(out) else None
        _icon_cache[parsing_name] = png
        return png


def extract_icon(parsing_name: str, out_path: str, size: int = 96):
    """Runs in the helper process (IslandPC.exe --icon …): the risky Windows calls, then exits."""
    png = None
    try:
        _com()
        import io
        import ctypes.wintypes as wt
        from comtypes import COMMETHOD, GUID, HRESULT, IUnknown
        from PIL import Image

        class SIZE(ctypes.Structure):
            _fields_ = [("cx", ctypes.c_long), ("cy", ctypes.c_long)]

        class IShellItemImageFactory(IUnknown):
            _iid_ = GUID("{bcc18b79-ba16-442f-80c4-8a59c30c463b}")
            _methods_ = [COMMETHOD([], HRESULT, "GetImage", (["in"], SIZE, "size"), (["in"], ctypes.c_int, "flags"),
                                   (["out"], ctypes.POINTER(wt.HBITMAP), "phbm"))]

        shell32, gdi32, user32 = ctypes.windll.shell32, ctypes.windll.gdi32, ctypes.windll.user32
        shell32.SHCreateItemFromParsingName.argtypes = [wt.LPCWSTR, ctypes.c_void_p, ctypes.POINTER(GUID), ctypes.POINTER(ctypes.POINTER(IShellItemImageFactory))]
        shell32.SHCreateItemFromParsingName.restype = ctypes.c_long
        fac = ctypes.POINTER(IShellItemImageFactory)()
        hr = shell32.SHCreateItemFromParsingName(parsing_name, None, ctypes.byref(IShellItemImageFactory._iid_), ctypes.byref(fac))
        if hr != 0 or not fac:
            raise OSError(f"hr {hr & 0xFFFFFFFF:08x}")
        hbm = fac.GetImage(SIZE(size, size), 0x1 | 0x4)  # BIGGERSIZEOK | ICONONLY

        class BITMAP(ctypes.Structure):
            _fields_ = [("bmType", ctypes.c_long), ("bmWidth", ctypes.c_long), ("bmHeight", ctypes.c_long),
                        ("bmWidthBytes", ctypes.c_long), ("bmPlanes", ctypes.c_ushort), ("bmBitsPixel", ctypes.c_ushort),
                        ("bmBits", ctypes.c_void_p)]

        class BIH(ctypes.Structure):
            _fields_ = [("biSize", ctypes.c_uint32), ("biWidth", ctypes.c_long), ("biHeight", ctypes.c_long),
                        ("biPlanes", ctypes.c_ushort), ("biBitCount", ctypes.c_ushort), ("biCompression", ctypes.c_uint32),
                        ("biSizeImage", ctypes.c_uint32), ("biXPelsPerMeter", ctypes.c_long), ("biYPelsPerMeter", ctypes.c_long),
                        ("biClrUsed", ctypes.c_uint32), ("biClrImportant", ctypes.c_uint32)]

        gdi32.GetObjectW.argtypes = [wt.HANDLE, ctypes.c_int, ctypes.c_void_p]
        gdi32.GetDIBits.argtypes = [wt.HDC, wt.HBITMAP, ctypes.c_uint, ctypes.c_uint, ctypes.c_void_p, ctypes.c_void_p, ctypes.c_uint]
        gdi32.DeleteObject.argtypes = [wt.HANDLE]
        user32.GetDC.restype = wt.HDC
        user32.ReleaseDC.argtypes = [wt.HWND, wt.HDC]
        bm = BITMAP()
        gdi32.GetObjectW(hbm, ctypes.sizeof(bm), ctypes.byref(bm))
        w, h = bm.bmWidth, abs(bm.bmHeight)
        bih = BIH(ctypes.sizeof(BIH), w, -h, 1, 32, 0, 0, 0, 0, 0, 0)
        buf = ctypes.create_string_buffer(w * h * 4)
        hdc = user32.GetDC(None)
        gdi32.GetDIBits(hdc, hbm, 0, h, buf, ctypes.byref(bih), 0)
        user32.ReleaseDC(None, hdc)
        gdi32.DeleteObject(hbm)
        im = Image.frombuffer("RGBA", (w, h), buf.raw, "raw", "BGRA", 0, 1)
        if im.getextrema()[3][1] == 0:  # no alpha at all: old-style icon, make it opaque
            im.putalpha(255)
        out = io.BytesIO()
        im.save(out, "PNG")
        png = out.getvalue()
    except Exception as e:
        log(f"icon {parsing_name}: {e}")
    if png:
        tmp = out_path + ".tmp"
        with open(tmp, "wb") as f:
            f.write(png)
        os.replace(tmp, out_path)


def default_browser_exe():
    """The exe of the default web browser (Brave, Chrome, Edge…)."""
    import winreg
    try:
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER,
                            r"Software\Microsoft\Windows\Shell\Associations\UrlAssociations\https\UserChoice") as k:
            progid = winreg.QueryValueEx(k, "ProgId")[0]
        with winreg.OpenKey(winreg.HKEY_CLASSES_ROOT, progid + r"\shell\open\command") as k:
            cmd = winreg.QueryValueEx(k, "")[0]
        return cmd.split('"')[1] if cmd.startswith('"') else cmd.split(" ")[0]
    except OSError:
        return ""


def button_icon(b: dict):
    """Real icon for a deck key: its app, the installed app whose name matches the key / the link's scheme,
    or the web browser for web links."""
    act = b.get("action") or {}
    t, target = act.get("type", ""), act.get("target", "")
    cands = []
    if t in ("url", "launch", "app") and target.lower().startswith(("http://", "https://")):
        ex = default_browser_exe()
        if ex:
            cands.append(ex)
    if t in ("app", "launch") and target.lower().endswith(".lnk"):
        tg = lnk_target(target)
        if tg:
            cands.append(tg)
    if t in ("app", "launch", "folder") and target and not target.endswith(":") and "://" not in target:
        cands.append(os.path.expandvars(os.path.expanduser(target)))
    if t in ("app", "launch", "command", "close") or (t == "url" and target.endswith(":")):
        names = [b.get("label", "").lower()]
        if target.endswith(":"):
            names.append(target[:-1].lower())
        if t in ("command", "close") and target:
            names.append(os.path.basename(target).split(" ")[0].lower().removesuffix(".exe"))
        for a in start_apps():
            n = a["name"].lower()
            if any(x and (n == x or n.startswith(x + " ") or n.split(" ")[0] == x) for x in names):
                cands.append(a["target"])
    if t in ("command", "app", "launch") and target and not cands:
        # a command like "code" or "discord": find the program it runs (code.cmd → Code.exe next to it)
        import shutil
        first = target.strip().strip('"').split(" ")[0]
        found = shutil.which(first)
        if found:
            if found.lower().endswith(".exe"):
                cands.append(found)
            else:
                for d in (os.path.dirname(found), os.path.dirname(os.path.dirname(found))):
                    exes = [f for f in glob.glob(os.path.join(d, "*.exe")) if "unins" not in f.lower()]
                    pick = [f for f in exes if os.path.basename(f).lower().startswith(first.lower())] or exes[:1]
                    if pick:
                        cands.append(pick[0]); break
    for c in cands:
        png = shell_icon_png(c)
        if png:
            return png
    return None


# ------------------------------------------------------------------ Claude Code sessions

PROJECTS = os.path.join(os.path.expanduser("~"), ".claude", "projects")


def _first_prompt(path):
    """(title, project name, working folder) of a session."""
    title, cwd = "", ""
    try:
        with open(path, encoding="utf-8", errors="replace") as fh:
            for _ in range(400):
                line = fh.readline()
                if not line:
                    break
                try:
                    e = json.loads(line)
                except Exception:
                    continue
                cwd = cwd or e.get("cwd", "")
                if e.get("type") == "user" and not title:
                    c = (e.get("message") or {}).get("content")
                    t = c if isinstance(c, str) else next((b.get("text", "") for b in (c or []) if isinstance(b, dict) and b.get("type") == "text"), "")
                    t = t.strip()
                    if t and not t.startswith("<"):
                        title = t[:90]
                if title and cwd:
                    break
    except Exception:
        pass
    return title, os.path.basename(cwd.rstrip("\\/")), cwd


def _last_reply(path):
    """Beginning of Claude's last answer, for the list."""
    try:
        for line in reversed(_tail_lines(path, 120_000)):
            try:
                e = json.loads(line)
            except Exception:
                continue
            if e.get("type") == "assistant":
                c = (e.get("message") or {}).get("content") or []
                for b in c if isinstance(c, list) else [{"type": "text", "text": c}]:
                    if isinstance(b, dict) and b.get("type") == "text" and b.get("text", "").strip():
                        return " ".join(b["text"].split())[:140]
    except Exception:
        pass
    return ""


_sess_cache = {}


_reply_cache = {}
CHATS_DIR = os.path.join(os.path.expanduser("~"), "IslandChats")   # where the phone's "Discussions" live


def claude_sessions():
    files = glob.glob(os.path.join(PROJECTS, "*", "*.jsonl"))
    files.sort(key=os.path.getmtime, reverse=True)
    out = []
    for f in files[:40]:
        st = os.stat(f)
        if f not in _sess_cache:
            _sess_cache[f] = _first_prompt(f)
        title, proj, cwd = _sess_cache[f]
        if _reply_cache.get(f, (0, ""))[0] != st.st_mtime:
            _reply_cache[f] = (st.st_mtime, _last_reply(f))
        chat = os.path.normcase(os.path.normpath(cwd or "")) == os.path.normcase(os.path.normpath(CHATS_DIR))
        out.append({"id": os.path.relpath(f, PROJECTS).replace("\\", "/"), "title": title or "Session",
                    "project": "Discussion" if chat else (proj or os.path.basename(os.path.dirname(f))),
                    "mtime": int(st.st_mtime), "active": time.time() - st.st_mtime < 60,
                    "chat": chat, "preview": _reply_cache[f][1]})
    return out


# ------------------------------------------------------------------ talk to Claude from the phone (through Claude Code)

CLAUDE_RUN = {"proc": None, "session": "", "error": "", "new": ""}


def claude_exe():
    import shutil
    for n in ("claude", "claude.exe", "claude.cmd"):
        p = shutil.which(n)
        if p:
            return p
    for p in (os.path.expanduser(r"~\.local\bin\claude.exe"), os.path.join(os.environ.get("APPDATA", ""), "npm", "claude.cmd")):
        if os.path.exists(p):
            return p
    # the one that comes with the Claude desktop app (newest version)
    found = glob.glob(os.path.join(os.environ.get("LOCALAPPDATA", ""), "Claude-Data", "*", "claude-code", "*", "*", "claude.exe"))
    if found:
        return max(found, key=os.path.getmtime)
    return None


def claude_running():
    p = CLAUDE_RUN["proc"]
    return p is not None and p.poll() is None


def claude_send(text: str, session: str = "", mode: str = "chat", project: str = ""):
    """Sends a message: continues a session (claude -p --resume <id>) or starts a new discussion.
    The answer is written by Claude Code into the session file, so the live feed shows it as it comes."""
    if claude_running():
        raise RuntimeError("Claude est déjà en train de répondre")
    exe = claude_exe()
    if not exe:
        raise RuntimeError("Claude Code n'est pas installé sur ce PC")
    args = ["-p", "--output-format", "stream-json", "--verbose",
            "--permission-mode", "acceptEdits" if mode == "code" else "plan"]
    cwd = CHATS_DIR
    if project and not session:  # a new conversation inside a project folder
        pf = project_path(project)
        if not pf:
            raise RuntimeError("projet introuvable")
        cwd = pf
    if session:
        f = session_file(session)
        if not f:
            raise RuntimeError("conversation introuvable")
        args += ["--resume", os.path.basename(f)[:-6]]
        if f not in _sess_cache:
            _sess_cache[f] = _first_prompt(f)
        cwd = _sess_cache[f][2] or CHATS_DIR
    os.makedirs(CHATS_DIR, exist_ok=True)
    if not os.path.isdir(cwd):
        cwd = CHATS_DIR
    cmd = (["cmd", "/c", exe] if exe.lower().endswith((".cmd", ".bat")) else [exe]) + args
    env = {k: v for k, v in os.environ.items() if not k.upper().startswith(("_PYI", "_MEI"))}
    p = subprocess.Popen(cmd, cwd=cwd, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                         creationflags=0x08000000, env=env)
    p.stdin.write(text.encode("utf-8"))
    p.stdin.close()
    CLAUDE_RUN.update(proc=p, session=session, error="", new="")

    def watch():
        err = ""
        for raw in p.stdout:
            try:
                e = json.loads(raw.decode("utf-8", "replace"))
            except Exception:
                continue
            if e.get("type") == "system" and e.get("session_id") and not session:
                sid = e["session_id"]
                hit = glob.glob(os.path.join(PROJECTS, "*", sid + ".jsonl"))
                CLAUDE_RUN["new"] = os.path.relpath(hit[0], PROJECTS).replace("\\", "/") if hit else ""
                if not hit:
                    CLAUDE_RUN["pending"] = sid
            if e.get("type") == "result" and e.get("is_error"):
                err = str(e.get("result") or e.get("subtype") or "erreur")[:300]
        p.wait()
        if not CLAUDE_RUN["new"] and CLAUDE_RUN.get("pending"):
            hit = glob.glob(os.path.join(PROJECTS, "*", CLAUDE_RUN["pending"] + ".jsonl"))
            if hit:
                CLAUDE_RUN["new"] = os.path.relpath(hit[0], PROJECTS).replace("\\", "/")
        if p.returncode and not err:
            err = (p.stderr.read().decode("utf-8", "replace").strip() or f"code {p.returncode}")[:300]
        CLAUDE_RUN["error"] = err
        if err:
            log(f"claude: {err}")
    threading.Thread(target=watch, daemon=True).start()


# ------------------------------------------------------------------ projects (folders in the projects folder)

def projects_root():
    c = fresh()
    r = c.get("projects_dir")
    if r and os.path.isdir(r):
        return r
    for cand in (os.path.join(os.path.expanduser("~"), "Louca"), "C:\\Louca", "D:\\Louca"):
        if os.path.isdir(cand):
            return cand
    return os.path.expanduser("~")   # C:\Users\louca: the projects live right there


# Windows' own folders in the user folder: not projects
NOT_PROJECTS = {"appdata", "contacts", "desktop", "documents", "downloads", "favorites", "links", "music", "pictures",
                "saved games", "searches", "videos", "onedrive", "3d objects", "crossdevice", "islandchats", "ansel",
                "application data", "cookies", "local settings", "my documents", "nethood", "printhood", "recent",
                "sendto", "start menu", "templates", "intelgraphicsprofiles", "microsoft", "iCloudDrive".lower()}


def project_path(name: str):
    root = os.path.realpath(projects_root())
    p = os.path.realpath(os.path.join(root, name))
    return p if p.startswith(root + os.sep) and os.path.isdir(p) else None


def projects():
    root = projects_root()
    out = []
    if os.path.isdir(root):
        for e in os.scandir(root):
            try:
                attrs = getattr(e.stat(follow_symlinks=False), "st_file_attributes", 0)
            except OSError:
                continue
            if attrs & (0x2 | 0x4 | 0x400):  # hidden, system, or a junction (Windows' old "Mes documents" links)
                continue
            if e.is_dir() and not e.name.startswith((".", "_")) and e.name.lower() not in NOT_PROJECTS \
                    and not e.name.lower().startswith("onedrive") and not e.is_symlink():
                out.append({"name": e.name, "mtime": int(e.stat().st_mtime)})
    # most recently used first: a session in the folder counts as use
    used = {}
    for sess in claude_sessions():
        f = session_file(sess["id"])
        if f and f in _sess_cache:
            cwd = os.path.normcase(os.path.normpath(_sess_cache[f][2] or ""))
            used[cwd] = max(used.get(cwd, 0), sess["mtime"])
    for pr in out:
        pr["used"] = used.get(os.path.normcase(os.path.normpath(os.path.join(root, pr["name"]))), 0)
    out.sort(key=lambda x: max(x["used"], x["mtime"]), reverse=True)
    return {"root": root, "projects": out}


def project_create(name: str):
    import re
    name = re.sub(r'[<>:"/\\|?*\x00-\x1f]', "", name).strip().strip(".")
    if not name:
        raise RuntimeError("nom de projet invalide")
    root = projects_root()
    os.makedirs(os.path.join(root, name), exist_ok=True)
    return name


def open_in_vscode(name: str):
    p = project_path(name)
    if not p:
        raise RuntimeError("projet introuvable")
    import shutil
    code = shutil.which("code") or shutil.which("code.cmd")
    if code:
        subprocess.Popen(["cmd", "/c", code, p] if code.lower().endswith(".cmd") else [code, p], creationflags=0x08000000)
    else:
        os.startfile(p)


# ------------------------------------------------------------------ live stats (CPU, GPU, RAM, temperatures)

_lhm = {"t": 0.0, "v": None}


def _lhm_read():
    """Temperatures and GPU load from LibreHardwareMonitor, if it runs with its web server (port 8085)."""
    if time.time() - _lhm["t"] < 2:
        return _lhm["v"]
    _lhm["t"] = time.time()
    try:
        data = json.loads(urllib.request.urlopen("http://127.0.0.1:8085/data.json", timeout=1).read())
    except Exception:
        _lhm["v"] = None
        return None
    found = {}

    def num(v):
        try:
            return float(str(v).split(" ")[0].replace(",", "."))
        except ValueError:
            return None

    def walk(n, path):
        t = n.get("Text", "")
        kids = n.get("Children") or []
        if not kids and n.get("Value") not in (None, ""):
            found.setdefault(" / ".join(path + [t]), num(n.get("Value")))
        for k in kids:
            walk(k, path + [t])
    walk(data, [])
    v = {}
    for k, x in found.items():
        kl = k.lower()
        if x is None:
            continue
        if "temperatures" in kl and ("tctl" in kl or "cpu package" in kl or "core (tctl/tdie)" in kl) and "cpu_temp" not in v:
            v["cpu_temp"] = x
        elif ("radeon" in kl or "geforce" in kl or "gpu" in kl) and "temperatures" in kl and ("gpu core" in kl or kl.endswith("/ gpu")) and "gpu_temp" not in v:
            v["gpu_temp"] = x
        elif ("radeon" in kl or "geforce" in kl or "nvidia" in kl or "amd" in kl) and "load" in kl and kl.endswith("gpu core") and "gpu_load" not in v:
            v["gpu_load"] = x
    _lhm["v"] = v
    return v


_cpu = {"v": 0.0, "started": False}


def _cpu_loop():
    import psutil
    while True:
        _cpu["v"] = psutil.cpu_percent(interval=1.5)


def stats():
    import psutil
    if not _cpu["started"]:
        _cpu["started"] = True
        threading.Thread(target=_cpu_loop, daemon=True).start()
    vm = psutil.virtual_memory()
    out = {"cpu": _cpu["v"], "ram": vm.percent,
           "ram_used": round(vm.used / 2**30, 1), "ram_total": round(vm.total / 2**30, 1)}
    l = _lhm_read()
    if l:
        out.update(l)
    out["sensors"] = l is not None
    return out


def screen_off():
    """Turns the monitor off (no picture at all) — it comes back when the mouse or keyboard is used."""
    ctypes.windll.user32.PostMessageW(0xFFFF, 0x0112, 0xF170, 2)  # WM_SYSCOMMAND, SC_MONITORPOWER, off


# ------------------------------------------------------------------ remote session: screen off + local keyboard/mouse ignored

LOCK = {"on": False, "tid": 0, "since": 0.0}


def _lock_thread():
    import ctypes.wintypes as wt
    user32, kernel32 = ctypes.WinDLL("user32", use_last_error=True), ctypes.WinDLL("kernel32")
    LRESULT = ctypes.c_ssize_t
    HOOKPROC = ctypes.WINFUNCTYPE(LRESULT, ctypes.c_int, wt.WPARAM, wt.LPARAM)

    class KBD(ctypes.Structure):
        _fields_ = [("vkCode", wt.DWORD), ("scanCode", wt.DWORD), ("flags", wt.DWORD), ("time", wt.DWORD), ("extra", ctypes.c_size_t)]

    class MSL(ctypes.Structure):
        _fields_ = [("x", ctypes.c_long), ("y", ctypes.c_long), ("data", wt.DWORD), ("flags", wt.DWORD), ("time", wt.DWORD), ("extra", ctypes.c_size_t)]

    user32.SetWindowsHookExW.argtypes = [ctypes.c_int, HOOKPROC, wt.HINSTANCE, wt.DWORD]
    user32.SetWindowsHookExW.restype = wt.HHOOK
    user32.CallNextHookEx.argtypes = [wt.HHOOK, ctypes.c_int, wt.WPARAM, wt.LPARAM]
    user32.CallNextHookEx.restype = LRESULT
    user32.UnhookWindowsHookEx.argtypes = [wt.HHOOK]
    kernel32.GetModuleHandleW.restype = wt.HMODULE
    held = {"ctrl": False, "alt": False}

    def kb(n, w, l):
        if n == 0:
            k = ctypes.cast(l, ctypes.POINTER(KBD)).contents
            if k.flags & 0x10:  # injected: it's the phone (shortcuts, text) → let it through
                return user32.CallNextHookEx(None, n, w, l)
            down = w in (0x100, 0x104)
            if k.vkCode in (0x11, 0xA2, 0xA3):
                held["ctrl"] = down
            if k.vkCode in (0x12, 0xA4, 0xA5):
                held["alt"] = down
            if down and k.vkCode == 0x55 and held["ctrl"] and held["alt"]:  # Ctrl+Alt+U: give the PC back
                threading.Thread(target=input_lock, args=(False,), daemon=True).start()
            return 1
        return user32.CallNextHookEx(None, n, w, l)

    def ms(n, w, l):
        if n == 0:
            m = ctypes.cast(l, ctypes.POINTER(MSL)).contents
            if m.flags & 0x1:  # injected
                return user32.CallNextHookEx(None, n, w, l)
            return 1
        return user32.CallNextHookEx(None, n, w, l)

    kb_cb, ms_cb = HOOKPROC(kb), HOOKPROC(ms)  # kept alive for as long as the hooks exist
    mod = kernel32.GetModuleHandleW(None)
    h1 = user32.SetWindowsHookExW(13, kb_cb, mod, 0)  # WH_KEYBOARD_LL
    h2 = user32.SetWindowsHookExW(14, ms_cb, mod, 0)  # WH_MOUSE_LL
    LOCK["tid"] = kernel32.GetCurrentThreadId()
    msg = wt.MSG()
    while user32.GetMessageW(ctypes.byref(msg), None, 0, 0) > 0:
        user32.TranslateMessage(ctypes.byref(msg)); user32.DispatchMessageW(ctypes.byref(msg))
    user32.UnhookWindowsHookEx(h1); user32.UnhookWindowsHookEx(h2)
    LOCK["tid"] = 0


def input_lock(on: bool):
    if on and not LOCK["on"]:
        LOCK["on"] = True; LOCK["since"] = time.time()
        threading.Thread(target=_lock_thread, daemon=True, name="lock").start()
        log("input lock on")
    elif not on and LOCK["on"]:
        LOCK["on"] = False
        if LOCK["tid"]:
            ctypes.windll.user32.PostThreadMessageW(LOCK["tid"], 0x0012, 0, 0)  # WM_QUIT
        log("input lock off")


def remote_start(lock: bool):
    """The phone just woke the PC (or asked for it): screen off, and the local keyboard/mouse ignored if wanted."""
    screen_off()
    if lock:
        input_lock(True)


def _lock_watch():
    while True:
        time.sleep(30)
        if LOCK["on"]:
            if time.time() - LAST_SEEN["t"] > 15 * 60:  # the phone is gone: give the PC back by itself
                input_lock(False)
            elif time.time() - LOCK["since"] > 0:
                screen_off()  # keep it dark (a notification may have woken the monitor)


def wake_macs():
    """MAC addresses of the wired network cards (for Wake-on-LAN)."""
    import psutil
    out = []
    for name, addrs in psutil.net_if_addrs().items():
        st = psutil.net_if_stats().get(name)
        if not st or not st.isup or "wi-fi" in name.lower() or "wlan" in name.lower() or "loopback" in name.lower():
            continue
        for a in addrs:
            if a.family == psutil.AF_LINK and a.address and a.address != "00-00-00-00-00-00":
                out.append(a.address.replace("-", ":").upper())
    return out


def claude_status():
    if not CLAUDE_RUN["new"] and CLAUDE_RUN.get("pending"):
        hit = glob.glob(os.path.join(PROJECTS, "*", CLAUDE_RUN["pending"] + ".jsonl"))
        if hit:
            CLAUDE_RUN["new"] = os.path.relpath(hit[0], PROJECTS).replace("\\", "/")
    return {"running": claude_running(), "session": CLAUDE_RUN["session"] or CLAUDE_RUN["new"],
            "error": CLAUDE_RUN["error"], "installed": claude_exe() is not None}


def session_file(sid: str):
    if sid:
        f = os.path.realpath(os.path.join(PROJECTS, sid))
        if f.startswith(os.path.realpath(PROJECTS)) and f.endswith(".jsonl") and os.path.exists(f):
            return f
    files = glob.glob(os.path.join(PROJECTS, "*", "*.jsonl"))
    return max(files, key=os.path.getmtime) if files else None


# ------------------------------------------------------------------ updates (from GitHub release "pc-latest")

UPDATE = {"latest": "", "state": ""}


def check_update(install=True):
    if not FROZEN:
        UPDATE["state"] = "version de développement"; return False
    try:
        latest = urllib.request.urlopen(DOWNLOAD + "version.txt", timeout=15).read().decode().strip()
        UPDATE["latest"] = latest
        if not latest.isdigit() or (VERSION.isdigit() and int(latest) <= int(VERSION)):
            UPDATE["state"] = "à jour"; return False
        if not install:
            UPDATE["state"] = f"version {latest} disponible"; return True
        UPDATE["state"] = f"téléchargement de la version {latest}…"
        log(f"update {VERSION} -> {latest}")
        new = os.path.join(HERE, "IslandPC.new.exe")
        with urllib.request.urlopen(DOWNLOAD + "IslandPC.exe", timeout=120) as r, open(new, "wb") as f:
            while True:
                b = r.read(1 << 16)
                if not b:
                    break
                f.write(b)
        if os.path.getsize(new) < 5_000_000:
            raise IOError("fichier trop petit")
        exe = sys.executable
        bat = os.path.join(HERE, "update.cmd")
        with open(bat, "w", encoding="mbcs", errors="replace") as f:
            f.write(f'''@echo off
set PYINSTALLER_RESET_ENVIRONMENT=1
set _MEIPASS2=
set _PYI_APPLICATION_HOME_DIR=
set _PYI_ARCHIVE_FILE=
set _PYI_PARENT_PROCESS_LEVEL=
set n=0
:retry
timeout /t 1 /nobreak >nul
move /y "{new}" "{exe}" >nul 2>&1 && goto ok
set /a n+=1
if %n% lss 40 goto retry
:ok
start "" "{exe}" --tray --updated
del "%~f0"
''')
        UPDATE["state"] = "redémarrage…"
        # The new exe must unpack itself fresh: without this, PyInstaller makes it reuse this process's
        # temp folder, which disappears when we exit → "Failed to load Python DLL".
        env = {k: v for k, v in os.environ.items() if not k.upper().startswith(("_PYI", "_MEI"))}
        env["PYINSTALLER_RESET_ENVIRONMENT"] = "1"
        subprocess.Popen(["cmd", "/c", bat], creationflags=0x08000000 | 0x00000008, close_fds=True, env=env)
        time.sleep(0.3)
        os._exit(0)
    except Exception as e:
        UPDATE["state"] = f"échec de la mise à jour : {e}"
        log(f"update failed: {e}")
        return False


def update_loop():
    time.sleep(20)
    while True:
        check_update(install=True)
        time.sleep(3 * 3600)


# ------------------------------------------------------------------ HTTP API

class H(BaseHTTPRequestHandler):
    timeout = 20  # a phone that vanishes mid-request must not hold a thread forever

    def _send(self, code, obj):
        b = json.dumps(obj, ensure_ascii=False).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(b)))
        self.end_headers()
        self.wfile.write(b)

    def _auth(self):
        if self.client_address[0] in ("127.0.0.1", "::1"):  # the editor on this PC
            return True
        LAST_SEEN["t"] = time.time(); LAST_SEEN["ip"] = self.client_address[0]
        if self.headers.get("X-Code") != fresh()["code"]:
            self._send(401, {"error": "code"})
            return False
        return True

    def _body(self):
        n = int(self.headers.get("Content-Length") or 0)
        return json.loads(self.rfile.read(n) or b"{}")

    def do_GET(self):
        if not self._auth():
            return
        path, _, q = self.path.partition("?")
        params = dict(p.split("=", 1) for p in q.split("&") if "=" in p)
        try:
            if path == "/hello":
                self._send(200, {"name": socket.gethostname(), "version": VERSION, "latest": UPDATE["latest"],
                                 "update": UPDATE["state"], "states": states(), "claude": claude_running(), "macs": wake_macs(), "locked": LOCK["on"], "ips": local_ips(), "port": PORT, "rev": int(_conf_mtime * 1000) % 2_000_000_000})
            elif path in ("/", "/ui"):
                body = EDITOR_HTML.encode("utf-8")
                self.send_response(200)
                self.send_header("Content-Type", "text/html; charset=utf-8")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)
            elif path in ("/buttonicon", "/appicon"):
                if path == "/buttonicon":
                    bs = fresh()["buttons"]; i = int(params.get("id", "-1"))
                    png = button_icon(bs[i]) if 0 <= i < len(bs) else None
                else:
                    png = shell_icon_png(urllib.parse.unquote(params.get("t", "")))
                if not png:
                    self._send(404, {}); return
                self.send_response(200)
                self.send_header("Content-Type", "image/png")
                self.send_header("Content-Length", str(len(png)))
                self.send_header("Cache-Control", "max-age=86400")
                self.end_headers()
                self.wfile.write(png)
            elif path == "/buttons":
                self._send(200, {"buttons": [{"id": i, "label": b.get("label", ""), "color": b.get("color", "#333333"),
                                              "icon": b.get("icon", ""), "action": b.get("action", {})}
                                             for i, b in enumerate(fresh()["buttons"])]})
            elif path == "/apps":
                self._send(200, {"apps": start_apps()})
            elif path == "/claude/sessions":
                self._send(200, {"sessions": claude_sessions()})
            elif path == "/claude/status":
                self._send(200, claude_status())
            elif path == "/stats":
                self._send(200, stats())
            elif path == "/projects":
                self._send(200, projects())
            elif path == "/audio":
                self._send(200, AUDIO.call("snapshot"))
            elif path == "/claude":
                self._send(200, claude_feed(urllib.parse.unquote(params.get("session", ""))))
            else:
                self._send(404, {})
        except Exception as e:
            log(f"GET {path}: {traceback.format_exc()}")
            self._send(500, {"error": str(e)})

    def do_POST(self):
        if not self._auth():
            return
        try:
            b = self._body()
            if self.path == "/press":
                press_button(fresh()["buttons"][int(b["id"])])
            elif self.path == "/run":
                press_button({"label": b.get("label", ""), "action": b.get("action") or {}})
            elif self.path == "/toggle":
                self._send(200, {"on": toggle_set(b.get("name", ""), b.get("on"))}); return
            elif self.path == "/buttons":
                c = load_conf()
                c["buttons"] = [{"label": str(x.get("label", ""))[:40], "color": str(x.get("color", "#333333")),
                                 "icon": str(x.get("icon", ""))[:40], "action": x.get("action") or {}} for x in b.get("buttons", [])]
                with open(CONF, "w", encoding="utf-8") as f:
                    json.dump(c, f, ensure_ascii=False, indent=2)
                fresh()
            elif self.path == "/claude/send":
                try:
                    claude_send(str(b.get("text", "")).strip(), str(b.get("session", "")), str(b.get("mode", "chat")), str(b.get("project", "")))
                except RuntimeError as e:
                    self._send(200, {"ok": False, "error": str(e)}); return
            elif self.path == "/projects":
                try:
                    self._send(200, {"ok": True, "name": project_create(str(b.get("name", "")))}); return
                except (RuntimeError, OSError) as e:
                    self._send(200, {"ok": False, "error": str(e)}); return
            elif self.path == "/projects/open":
                open_in_vscode(str(b.get("name", "")))
            elif self.path == "/screen/off":
                remote_start(bool(b.get("lock")))
            elif self.path == "/remote/start":
                remote_start(bool(b.get("lock", True)))
            elif self.path == "/remote/stop":
                input_lock(False)
            elif self.path == "/claude/stop":
                if claude_running():
                    CLAUDE_RUN["proc"].kill()
            elif self.path == "/openeditor":  # the phone's "edit on the PC" button
                open_editor()
            elif self.path == "/update":
                threading.Thread(target=check_update, daemon=True).start()
            elif self.path == "/volume":
                if b.get("app") == "master":
                    AUDIO.call("master", volume=b.get("volume"), muted=b.get("muted"))
                else:
                    AUDIO.call("app", app=b["app"], volume=b.get("volume"), muted=b.get("muted"))
            self._send(200, {"ok": True})
        except Exception as e:
            log(f"POST {self.path}: {traceback.format_exc()}")
            self._send(500, {"error": str(e)})

    def log_message(self, *a):
        pass


def local_ips():
    ips = set()
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("8.8.8.8", 80))
        ips.add(s.getsockname()[0])
        s.close()
    except Exception:
        pass
    try:
        for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
            ips.add(info[4][0])
    except Exception:
        pass
    return sorted(i for i in ips if not i.startswith("127."))


# ------------------------------------------------------------------ discovery: the phone shouts, we answer

def discovery():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    s.bind(("0.0.0.0", DISCOVERY))
    while True:
        try:
            data, addr = s.recvfrom(256)
            if data.startswith(b"ISLAND?"):
                s.sendto(json.dumps({"island": 1, "name": socket.gethostname(), "port": PORT}).encode(), addr)
        except Exception:
            time.sleep(1)


# ------------------------------------------------------------------ start with Windows

RUN_KEY = r"Software\Microsoft\Windows\CurrentVersion\Run"


def autostart_get():
    try:
        import winreg
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, RUN_KEY) as k:
            winreg.QueryValueEx(k, "IslandPC")
            return True
    except Exception:
        return False


def autostart_set(on: bool):
    import winreg
    with winreg.OpenKey(winreg.HKEY_CURRENT_USER, RUN_KEY, 0, winreg.KEY_SET_VALUE) as k:
        if on:
            cmd = f'"{sys.executable}"' if FROZEN else f'"{sys.executable.replace("python.exe", "pythonw.exe")}" "{os.path.abspath(__file__)}"'
            winreg.SetValueEx(k, "IslandPC", 0, winreg.REG_SZ, cmd + " --tray")
        else:
            try:
                winreg.DeleteValue(k, "IslandPC")
            except FileNotFoundError:
                pass


# ------------------------------------------------------------------ window + tray icon

def tray_image(size=64):
    from PIL import Image, ImageDraw
    im = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle((2, 2, size - 2, size - 2), radius=size // 4, fill=(18, 18, 22, 255))
    w = size * 0.62; h = size * 0.24
    d.rounded_rectangle(((size - w) / 2, (size - h) / 2, (size + w) / 2, (size + h) / 2), radius=h / 2, fill=(30, 215, 96, 255))
    return im


def open_editor():
    webbrowser.open(f"http://127.0.0.1:{PORT}/ui")


def gui(start_hidden: bool):
    import tkinter as tk
    BG, FG, DIM, GREEN = "#111114", "#FFFFFF", "#8A8A93", "#1ED760"
    root = tk.Tk()
    root.title("Island PC")
    root.configure(bg=BG)
    root.resizable(False, False)
    try:
        from PIL import ImageTk
        root._ic = ImageTk.PhotoImage(tray_image(64))
        root.iconphoto(True, root._ic)
    except Exception:
        pass

    def lbl(t, size=11, color=FG, bold=False, pady=0):
        l = tk.Label(root, text=t, bg=BG, fg=color, font=("Segoe UI", size, "bold" if bold else "normal"), justify="left", anchor="w")
        l.pack(fill="x", padx=28, pady=pady)
        return l

    lbl("Island PC", 20, bold=True, pady=(24, 0))
    lbl("Prêt. Ouvre Island Music › page PC : ton téléphone trouve ce PC tout seul.", 10, DIM, pady=(2, 18))
    lbl("Code à taper sur le téléphone", 10, DIM)
    code = lbl(CONFIG["code"], 34, GREEN, bold=True)
    lbl("Adresse (si le téléphone ne le trouve pas)", 10, DIM, pady=(14, 0))
    addr = lbl("", 13)

    lbl("Téléphone", 10, DIM, pady=(14, 0))
    phone = lbl("", 11)
    ver = lbl("", 9, DIM, pady=(10, 0))

    def refresh():
        code.config(text=fresh()["code"])
        addr.config(text="\n".join(f"{ip}:{PORT}" for ip in local_ips()) or "pas de réseau")
        ago = time.time() - LAST_SEEN["t"]
        phone.config(text="jamais connecté" if not LAST_SEEN["t"] else
                     (f"connecté ({LAST_SEEN['ip']})" if ago < 10 else f"vu il y a {int(ago // 60)} min {int(ago % 60)} s"),
                     fg=GREEN if LAST_SEEN["t"] and ago < 10 else FG)
        ver.config(text=f"Version {VERSION}" + (f" · {UPDATE['state']}" if UPDATE["state"] else ""))
        root.after(2000, refresh)
    refresh()

    auto = tk.BooleanVar(value=autostart_get())
    tk.Checkbutton(root, text="  Lancer au démarrage de Windows", variable=auto, command=lambda: autostart_set(auto.get()),
                   bg=BG, fg=FG, selectcolor=BG, activebackground=BG, activeforeground=FG, font=("Segoe UI", 11),
                   anchor="w").pack(fill="x", padx=24, pady=(18, 4))

    row = tk.Frame(root, bg=BG); row.pack(fill="x", padx=28, pady=(10, 26))

    def btn(t, cmd, bg="#26262C", fg=FG):
        tk.Button(row, text=t, command=cmd, bg=bg, fg=fg, activebackground=bg, activeforeground=fg, relief="flat", bd=0,
                  font=("Segoe UI", 10, "bold"), padx=14, pady=8, cursor="hand2").pack(side="left", padx=(0, 8))

    btn("Modifier les boutons", open_editor)
    btn("Nouveau code", lambda: new_code())
    btn("Mise à jour", lambda: threading.Thread(target=check_update, daemon=True).start())
    btn("Journal", lambda: os.startfile(LOG) if os.path.exists(LOG) else None)
    btn("Masquer", lambda: root.withdraw())

    def new_code():
        c = load_conf(); c["code"] = f"{secrets.randbelow(1_000_000):06d}"
        with open(CONF, "w", encoding="utf-8") as f:
            json.dump(c, f, ensure_ascii=False, indent=2)
        code.config(text=fresh()["code"])

    def show():
        root.deiconify(); root.lift(); root.focus_force()

    root.protocol("WM_DELETE_WINDOW", root.withdraw)  # closing keeps it running in the tray

    try:
        import pystray
        menu = pystray.Menu(
            pystray.MenuItem("Ouvrir Island PC", lambda: root.after(0, show), default=True),
            pystray.MenuItem("Modifier les boutons", lambda: open_editor()),
            pystray.MenuItem("Lancer au démarrage", lambda: (autostart_set(not autostart_get()), root.after(0, lambda: auto.set(autostart_get()))),
                             checked=lambda _: autostart_get()),
            pystray.MenuItem("Quitter", lambda: (icon.stop(), root.after(0, root.destroy))),
        )
        icon = pystray.Icon("IslandPC", tray_image(64), "Island PC", menu)
        icon.run_detached()
    except Exception:
        root.protocol("WM_DELETE_WINDOW", root.destroy)  # no tray: closing quits
        start_hidden = False
    if start_hidden:
        root.withdraw()
    root.mainloop()
    os._exit(0)


# ------------------------------------------------------------------ the buttons editor (opened on the PC)

EDITOR_HTML = r'''<!DOCTYPE html>
<html lang="fr"><head><meta charset="utf-8"><title>Island PC · Boutons</title>
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
:root{--bg:#0d0d10;--card:#17171c;--line:#26262d;--fg:#f4f4f6;--dim:#8b8b95;--green:#1ed760}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--fg);font:15px/1.4 "Segoe UI",system-ui,sans-serif}
header{display:flex;align-items:center;gap:14px;padding:22px 28px 8px}h1{font-size:26px;margin:0;flex:1}
.sub{color:var(--dim);padding:0 28px 14px}
main{display:grid;grid-template-columns:1fr 380px;gap:22px;padding:0 28px 28px}
.grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(118px,1fr));gap:12px;align-content:start}
.key{aspect-ratio:1;border-radius:22px;padding:12px;display:flex;flex-direction:column;justify-content:space-between;cursor:pointer;position:relative;border:2px solid transparent;user-select:none}
.key.sel{border-color:#fff}.key.drag{opacity:.35}.key .lbl{font-weight:600;font-size:13px;overflow:hidden;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical}
.badge{width:38px;height:38px;border-radius:11px;display:grid;place-items:center;font-weight:800;font-size:18px;overflow:hidden}
.badge img{width:38px;height:38px;object-fit:contain}
.add{border:2px dashed #3a3a44;background:none;color:var(--dim);font-size:13px;font-weight:600;display:grid;place-items:center;text-align:center}
.add b{font-size:30px;font-weight:300;display:block;color:#ccc}
aside{background:var(--card);border-radius:24px;padding:20px;position:sticky;top:16px;align-self:start;max-height:calc(100vh - 32px);overflow:auto}
label{display:block;color:var(--dim);font-size:12px;font-weight:700;margin:14px 0 6px;text-transform:uppercase;letter-spacing:.04em}
input,select{width:100%;background:#0f0f13;border:1px solid var(--line);color:var(--fg);border-radius:12px;padding:10px 12px;font:inherit}
.row{display:flex;gap:8px;align-items:center}.sw{width:30px;height:30px;border-radius:50%;cursor:pointer;border:3px solid transparent}.sw.on{border-color:#fff}
button{background:#26262d;color:var(--fg);border:0;border-radius:14px;padding:10px 16px;font:600 14px "Segoe UI",sans-serif;cursor:pointer}
button.pri{background:var(--green);color:#000}button.del{background:#3a1d1f;color:#ff6b6b}
.chk{display:flex;gap:10px;align-items:center;margin-top:14px}.chk input{width:auto}
.modal{position:fixed;inset:0;background:#000a;display:none;align-items:center;justify-content:center;z-index:5}.modal.on{display:flex}
.box{background:var(--card);border-radius:24px;width:min(820px,94vw);max-height:86vh;display:flex;flex-direction:column;padding:20px;gap:12px}
.apps{overflow:auto;display:grid;grid-template-columns:repeat(auto-fill,minmax(110px,1fr));gap:10px}
.app{background:#0f0f13;border-radius:16px;padding:12px 8px;text-align:center;cursor:pointer;font-size:12.5px}
.app:hover{background:#22222a}.app img{width:40px;height:40px;object-fit:contain;display:block;margin:0 auto 8px}
.presets{display:flex;flex-wrap:wrap;gap:8px;overflow:auto}.presets h3{width:100%;margin:10px 0 0;font-size:13px;color:var(--dim)}
.pr{background:#0f0f13;border-radius:12px;padding:8px 12px;cursor:pointer}.pr:hover{background:#22222a}
.hint{color:var(--dim);font-size:12.5px;margin-top:6px}.saved{color:var(--green);font-size:13px;min-width:90px;text-align:right}
</style></head><body>
<header><h1>Boutons du téléphone</h1><span class="saved" id="saved"></span></header>
<div class="sub">Clique un bouton pour le modifier, glisse-les pour les ranger. Tout s'enregistre tout seul et arrive sur le téléphone en quelques secondes.</div>
<main><div class="grid" id="grid"></div><aside id="side"><div class="hint">Choisis un bouton à gauche, ou ajoute-en un.</div></aside></main>
<div class="modal" id="m"><div class="box"><div class="row"><input id="q" placeholder="Rechercher une app…"><button onclick="closeM()">Fermer</button></div><div id="mbody" class="apps"></div></div></div>
<script>
const COLORS=["#1ED760","#34C759","#30B0C7","#0A84FF","#5865F2","#BF5AF2","#FF2D55","#FF453A","#FF9F0A","#FFD60A","#8E8E93","#2C2C2E"];
const TYPES={app:"Ouvrir une app",url:"Ouvrir un lien",folder:"Ouvrir un dossier",keys:"Raccourci clavier",toggle:"Interrupteur",media:"Musique",text:"Écrire un texte",command:"Commande",close:"Fermer une app",screenshot:"Capture",lock:"Verrouiller",sleep:"Veille",power:"Éteindre / redémarrer",launch:"Ouvrir (ancien)"};
const TARGETS={toggle:[["mic","Micro"],["mute","Son du PC"],["dark","Mode sombre"],["awake","Rester éveillé"]],media:[["playpause","Lecture / pause"],["next","Suivant"],["prev","Précédent"],["volup","Volume +"],["voldown","Volume −"]],power:[["shutdown","Éteindre"],["restart","Redémarrer"],["hibernate","Hiberner"],["logoff","Déconnecter"]]};
const PRESETS={"Micro & son":[["Micro","#FF453A","toggle","mic"],["Son du PC","#FF9F0A","toggle","mute"],["Lecture / pause","#1ED760","media","playpause"],["Suivant","#1ED760","media","next"],["Volume +","#0A84FF","media","volup"],["Volume −","#0A84FF","media","voldown"]],
"Enregistrement":[["Enregistrer l'écran","#FF2D55","keys","win+alt+r"],["Clip 30 s","#FF2D55","keys","win+alt+g"],["Capture","#BF5AF2","screenshot",""],["Game Bar","#34C759","keys","win+g"]],
"Fenêtres":[["Bureau","#30B0C7","keys","win+d"],["Vue des tâches","#30B0C7","keys","win+tab"],["Bureau suivant","#30B0C7","keys","ctrl+win+right"],["Fermer la fenêtre","#FF453A","keys","alt+f4"]],
"Système":[["Mode sombre","#5865F2","toggle","dark"],["Rester éveillé","#FF9F0A","toggle","awake"],["Verrouiller","#8E8E93","lock",""],["Veille","#2C2C2E","sleep",""],["Gestionnaire des tâches","#34C759","keys","ctrl+shift+esc"],["Paramètres","#8E8E93","url","ms-settings:"],["Téléchargements","#FFD60A","folder","~\\Downloads"],["Éteindre","#FF453A","power","shutdown"],["Redémarrer","#FF9F0A","power","restart"]]};
let B=[],sel=-1,apps=null,dragI=-1,timer=0;
const $=id=>document.getElementById(id);
const esc=s=>String(s??"").replace(/[&<>"]/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;"}[c]));
const lum=h=>{const n=parseInt(h.slice(1),16);return(.299*(n>>16&255)+.587*(n>>8&255)+.114*(n&255))/255};
const ver=b=>encodeURIComponent((b.label||"")+"|"+JSON.stringify(b.action||{}));
async function load(){B=(await (await fetch("/buttons")).json()).buttons.map(({label,color,icon,action})=>({label,color,icon,action}));draw()}
function save(){$("saved").textContent="…";clearTimeout(timer);timer=setTimeout(async()=>{await fetch("/buttons",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({buttons:B})});$("saved").textContent="Enregistré ✓";draw(false)},450)}
function badge(b,i){const c=b.color||"#333",fg=lum(c)>.6?"#000":"#fff";
 const letter=b.icon&&!b.icon.startsWith("mi:")?esc(b.icon):esc((b.label||"?")[0].toUpperCase());
 const img=i>=0?`<img src="/buttonicon?id=${i}&v=${ver(b)}" onerror="this.remove()" style="position:absolute">`:"";
 return `<div class="badge" style="background:${c};color:${fg};position:relative">${letter}${img}</div>`}
function draw(side=true){const g=$("grid");g.innerHTML="";
 B.forEach((b,i)=>{const d=document.createElement("div");d.className="key"+(i==sel?" sel":"");d.draggable=true;
  d.style.background=(b.color||"#333")+"38";d.innerHTML=badge(b,i)+`<div class="lbl">${esc(b.label)}</div>`;
  d.onclick=()=>{sel=i;draw()};d.ondragstart=()=>{dragI=i;d.classList.add("drag")};d.ondragend=()=>d.classList.remove("drag");
  d.ondragover=e=>e.preventDefault();d.ondrop=e=>{e.preventDefault();if(dragI<0||dragI==i)return;const[x]=B.splice(dragI,1);B.splice(i,0,x);sel=i;dragI=-1;save();draw()};
  g.appendChild(d)});
 [["＋","Une app","openApps()"],["＋","Un lien","addLink()"],["＋","Une action","openPresets()"]].forEach(([p,t,f])=>{const d=document.createElement("div");d.className="key add";d.innerHTML=`<div><b>${p}</b>${t}</div>`;d.setAttribute("onclick",f);g.appendChild(d)});
 if(side)drawSide()}
function drawSide(){const s=$("side");if(sel<0||!B[sel]){s.innerHTML='<div class="hint">Choisis un bouton à gauche, ou ajoute-en un.</div>';return}
 const b=B[sel],a=b.action||(b.action={type:"app",target:""}),t=a.type;
 let tgt="";
 if(TARGETS[t])tgt=`<select onchange="B[sel].action.target=this.value;save()">${TARGETS[t].map(([k,l])=>`<option value="${k}" ${k==a.target?"selected":""}>${l}</option>`).join("")}</select>`;
 else if(!["screenshot","lock","sleep"].includes(t))tgt=`<input value="${esc(a.target)}" oninput="B[sel].action.target=this.value;save()" placeholder="${{app:"choisis avec le bouton ci-dessous",url:"https://…",folder:"C:\\\\…",keys:"ctrl+shift+s",text:"texte à écrire",command:"commande",close:"Discord.exe"}[t]||""}">`;
 s.innerHTML=`<div class="row">${badge(b,sel)}<b style="font-size:18px;flex:1">${esc(b.label)||"Sans nom"}</b></div>
 <label>Nom</label><input value="${esc(b.label)}" oninput="B[sel].label=this.value;save();document.querySelectorAll('.key')[sel].querySelector('.lbl').textContent=this.value">
 <label>Couleur</label><div class="row" style="flex-wrap:wrap">${COLORS.map(c=>`<div class="sw ${c==b.color?"on":""}" style="background:${c}" onclick="B[sel].color='${c}';save();draw()"></div>`).join("")}<input type="color" value="${b.color||"#333333"}" style="width:44px;padding:2px;height:34px" onchange="B[sel].color=this.value.toUpperCase();save();draw()"></div>
 <label>Icône</label><input value="${b.icon&&!b.icon.startsWith("mi:")?esc(b.icon):""}" placeholder="vide = l'icône de l'app (automatique), ou un emoji" oninput="B[sel].icon=this.value;save()">
 <label>Action</label><select onchange="B[sel].action={type:this.value,target:(TARGETS[this.value]||[[""]])[0][0]};save();drawSide()">${Object.entries(TYPES).map(([k,l])=>`<option value="${k}" ${k==t?"selected":""}>${l}</option>`).join("")}</select>
 ${tgt?`<label>Cible</label>${tgt}`:""}
 ${t=="app"||t=="launch"?`<div style="margin-top:10px"><button onclick="openApps(true)">Choisir une app du PC</button></div>
   <div class="chk"><input type="checkbox" id="tg" ${a.toggle===false?"":"checked"} onchange="B[sel].action.toggle=this.checked;save()"><label for="tg" style="margin:0;text-transform:none;font-size:14px;color:var(--fg)">Rappuyer ferme l'app si elle est ouverte</label></div>
   <label>Processus (avancé)</label><input value="${esc(a.process||"")}" placeholder="auto, ex. Discord.exe" oninput="B[sel].action.process=this.value;save()"><div class="hint">Le nom du programme à surveiller, si l'app n'est pas reconnue toute seule.</div>`:""}
 <div class="row" style="margin-top:20px"><button class="pri" onclick="test()">Tester</button><button class="del" onclick="del()">Supprimer</button></div>`}
async function test(){await fetch("/run",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({label:B[sel].label,action:B[sel].action})})}
function del(){B.splice(sel,1);sel=-1;save();draw()}
function addLink(){const u=prompt("Le lien (https://…)");if(!u)return;let n="";try{n=new URL(u).hostname.replace(/^www\./,"").split(".")[0]}catch(e){}
 n=prompt("Le nom du bouton",n?n[0].toUpperCase()+n.slice(1):"Lien");B.push({label:n||"Lien",color:"#0A84FF",icon:"",action:{type:"url",target:u}});sel=B.length-1;save();draw()}
let replace=false;
async function openApps(rep=false){replace=rep;$("m").classList.add("on");$("q").style.display="";$("q").value="";$("q").focus();$("mbody").className="apps";
 if(!apps){$("mbody").innerHTML='<div class="hint">Chargement des apps…</div>';apps=(await (await fetch("/apps")).json()).apps}listApps()}
function listApps(){const q=$("q").value.toLowerCase();$("mbody").innerHTML=apps.filter(a=>!q||a.name.toLowerCase().includes(q)).slice(0,300).map((a,i)=>
 `<div class="app" onclick='pick(${JSON.stringify(a).replace(/'/g,"&#39;")})'><img loading="lazy" src="/appicon?t=${encodeURIComponent(a.target)}" onerror="this.style.visibility='hidden'">${esc(a.name)}</div>`).join("")}
$("q").oninput=()=>{if($("mbody").className=="apps")listApps()};
function pick(a){const b={label:a.name.slice(0,30),color:"#2C2C2E",icon:"",action:{type:"app",target:a.target,toggle:true}};
 if(replace&&sel>=0){B[sel].action={...B[sel].action,type:"app",target:a.target};if(!B[sel].label)B[sel].label=b.label}else{B.push(b);sel=B.length-1}closeM();save();draw()}
function openPresets(){$("m").classList.add("on");$("q").style.display="none";$("mbody").className="presets";
 $("mbody").innerHTML=Object.entries(PRESETS).map(([g,l])=>`<h3>${g}</h3>`+l.map(p=>`<div class="pr" onclick='addPreset(${JSON.stringify(p).replace(/'/g,"&#39;")})'>${esc(p[0])}</div>`).join("")).join("")}
function addPreset([label,color,type,target]){B.push({label,color,icon:"",action:{type,target}});sel=B.length-1;closeM();save();draw()}
function closeM(){$("m").classList.remove("on")}
document.onkeydown=e=>{if(e.key=="Escape")closeM()};
load();
</script></body></html>
'''


class Server(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = False

    def handle_error(self, request, client_address):
        log(f"handler {client_address}: {traceback.format_exc()}")


def serve(server):
    while True:  # never let the server die silently
        try:
            server.serve_forever()
        except Exception:
            log(f"server: {traceback.format_exc()}")
            time.sleep(1)


def discovery_forever():
    while True:
        try:
            discovery()
        except Exception:
            log(f"discovery: {traceback.format_exc()}")
            time.sleep(3)


def main():
    if "--audio" in sys.argv:  # sound helper process
        try:
            audio_child()
        finally:
            os._exit(0)
    if "--icon" in sys.argv:  # icon helper: extract one icon, write it, quit
        i = sys.argv.index("--icon")
        try:
            extract_icon(sys.argv[i + 1], sys.argv[i + 2], int(sys.argv[i + 3]) if len(sys.argv) > i + 3 else 96)
        finally:
            os._exit(0)
    try:
        server = Server(("0.0.0.0", PORT), H)
    except OSError:
        # already running: just bring nothing up twice
        if FROZEN:
            ctypes.windll.user32.MessageBoxW(0, "Island PC tourne déjà (icône près de l'horloge).", "Island PC", 0x40)
        return
    try:  # if the process ever crashes in native code, write what every thread was doing
        faulthandler.enable(open(os.path.join(HERE, "crash.txt"), "a", encoding="utf-8"), all_threads=True)
    except Exception:
        pass
    log(f"start v{VERSION}")
    threading.Thread(target=serve, args=(server,), daemon=True).start()
    threading.Thread(target=discovery_forever, daemon=True).start()
    threading.Thread(target=update_loop, daemon=True).start()
    threading.Thread(target=_awake_loop, daemon=True).start()
    threading.Thread(target=_lock_watch, daemon=True).start()
    if FROZEN and not os.path.exists(os.path.join(HERE, ".installed")):
        # first launch: start with Windows by default
        try:
            autostart_set(True)
        except Exception:
            pass
        open(os.path.join(HERE, ".installed"), "w").close()
    if "--console" in sys.argv:
        print(f"Island PC prêt — code {CONFIG['code']} — " + ", ".join(f"{ip}:{PORT}" for ip in local_ips()))
        threading.Event().wait()
    gui(start_hidden="--tray" in sys.argv)


if __name__ == "__main__":
    main()
