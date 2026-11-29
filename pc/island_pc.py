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
import ctypes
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
            return bool(mic().GetMute())
        if name == "mute":
            return bool(master().GetMute())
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
        mic().SetMute(1 if on else 0, None)
    elif name == "mute":
        master().SetMute(1 if on else 0, None)
    elif name == "dark":
        dark_set(on)
    elif name == "awake":
        AWAKE["on"] = on
    return on


def states():
    out = {}
    for n in ("mic", "mute", "dark", "awake"):
        v = toggle_get(n)
        if v is not None:
            out[n] = v
    return out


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
    comtypes.CoInitialize()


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
            content = msg.get("content")
            blocks = [{"type": "text", "text": content}] if isinstance(content, str) else (content or [])
            for b in blocks:
                if not isinstance(b, dict):
                    continue
                if b.get("type") == "text" and b.get("text", "").strip():
                    items.append({"role": role, "kind": "text", "text": b["text"].strip()[:900]})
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


def shell_icon_png(parsing_name: str, size: int = 96):
    """PNG of the icon Windows itself shows for an exe, a shortcut, a folder or a Start-menu app (shell:AppsFolder\\…)."""
    if parsing_name in _icon_cache:
        return _icon_cache[parsing_name]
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
    _icon_cache[parsing_name] = png
    return png


def button_icon(b: dict):
    """Real icon for a deck key: its app, or the installed app whose name matches the key / the link's scheme."""
    act = b.get("action") or {}
    t, target = act.get("type", ""), act.get("target", "")
    cands = []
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
    for c in cands:
        png = shell_icon_png(c)
        if png:
            return png
    return None


# ------------------------------------------------------------------ Claude Code sessions

PROJECTS = os.path.join(os.path.expanduser("~"), ".claude", "projects")


def _first_prompt(path):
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
                if e.get("type") == "user":
                    c = (e.get("message") or {}).get("content")
                    t = c if isinstance(c, str) else next((b.get("text", "") for b in (c or []) if isinstance(b, dict) and b.get("type") == "text"), "")
                    t = t.strip()
                    if t and not t.startswith("<"):
                        return t[:90], os.path.basename(e.get("cwd", ""))
    except Exception:
        pass
    return "", ""


_sess_cache = {}


def claude_sessions():
    files = glob.glob(os.path.join(PROJECTS, "*", "*.jsonl"))
    files.sort(key=os.path.getmtime, reverse=True)
    out = []
    for f in files[:20]:
        st = os.stat(f)
        if f not in _sess_cache:
            _sess_cache[f] = _first_prompt(f)
        title, proj = _sess_cache[f]
        out.append({"id": os.path.relpath(f, PROJECTS).replace("\\", "/"), "title": title or "Session",
                    "project": proj or os.path.basename(os.path.dirname(f)), "mtime": int(st.st_mtime),
                    "active": time.time() - st.st_mtime < 60})
    return out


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
        subprocess.Popen(["cmd", "/c", bat], creationflags=0x08000000 | 0x00000008, close_fds=True)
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
                                 "update": UPDATE["state"], "states": states()})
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
            elif path == "/audio":
                m = master()
                self._send(200, {"master": round(m.GetMasterVolumeLevelScalar() * 100), "muted": bool(m.GetMute()),
                                 "apps": audio_apps()})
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
                run_action(fresh()["buttons"][int(b["id"])]["action"])
            elif self.path == "/run":
                run_action(b.get("action") or {})
            elif self.path == "/toggle":
                self._send(200, {"on": toggle_set(b.get("name", ""), b.get("on"))}); return
            elif self.path == "/buttons":
                c = load_conf()
                c["buttons"] = [{"label": str(x.get("label", ""))[:40], "color": str(x.get("color", "#333333")),
                                 "icon": str(x.get("icon", ""))[:40], "action": x.get("action") or {}} for x in b.get("buttons", [])]
                with open(CONF, "w", encoding="utf-8") as f:
                    json.dump(c, f, ensure_ascii=False, indent=2)
                fresh()
            elif self.path == "/update":
                threading.Thread(target=check_update, daemon=True).start()
            elif self.path == "/volume":
                if b.get("app") == "master":
                    m = master()
                    if "volume" in b:
                        m.SetMasterVolumeLevelScalar(max(0.0, min(1.0, b["volume"] / 100)), None)
                    if "muted" in b:
                        m.SetMute(1 if b["muted"] else 0, None)
                else:
                    set_app_volume(b["app"], b.get("volume"), b.get("muted"))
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

    btn("Modifier les boutons", lambda: os.startfile(CONF))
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
            pystray.MenuItem("Modifier les boutons", lambda: os.startfile(CONF)),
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
    try:
        server = Server(("0.0.0.0", PORT), H)
    except OSError:
        # already running: just bring nothing up twice
        if FROZEN:
            ctypes.windll.user32.MessageBoxW(0, "Island PC tourne déjà (icône près de l'horloge).", "Island PC", 0x40)
        return
    log(f"start v{VERSION}")
    threading.Thread(target=serve, args=(server,), daemon=True).start()
    threading.Thread(target=discovery_forever, daemon=True).start()
    threading.Thread(target=update_loop, daemon=True).start()
    threading.Thread(target=_awake_loop, daemon=True).start()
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
