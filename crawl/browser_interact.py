import random
import os
import hashlib
import socket
import subprocess
import time
from pathlib import Path

from crawl.config import (
    PROXY_MODE,
    MODE
)

def wait_and_scroll(page, minimum=4, maximum=10):
    try:
        page.wait_for_timeout(
            random.randint(minimum * 1000, maximum * 1000)
        )

        for _ in range(random.randint(2, 4)):
            distance = random.randint(250, 600)

            page.evaluate(
                "(d) => window.scrollBy(0, d)",
                distance
            )

            page.wait_for_timeout(
                random.randint(minimum * 1000, maximum * 1000)
            )

        page.evaluate(
            "(d) => window.scrollBy(0, d)",
            random.randint(250, 600)
        )

        page.wait_for_timeout(
            random.randint(minimum * 1000, maximum * 1000)
        )

    except Exception as e:
        print(f"[WAIT & SCROLL] {e}")

CHROME_PATH = "/usr/bin/google-chrome"
PROFILES_ROOT = Path("./profiles").resolve()
CDP_PORT = 9222
_chrome_procs = []

def _stop_chrome(proc):
    if proc.poll() is None:
        proc.terminate()
        try:
            proc.wait(timeout=5)
        except subprocess.TimeoutExpired:
            proc.kill()
            proc.wait()
    if proc in _chrome_procs:
        _chrome_procs.remove(proc)

def _port_open(port):
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
        s.settimeout(0.5)
        return s.connect_ex(("127.0.0.1", port)) == 0

def _profile_dir(proxy=None):
    key = hashlib.md5((proxy or "direct").encode()).hexdigest()[:8]
    path = PROFILES_ROOT / f"crawler_{key}"
    path.mkdir(parents=True, exist_ok=True)
    return str(path)

def create_browser_context(playwright, proxy=None, *, force_proxy=False):
    if _port_open(CDP_PORT):
        raise RuntimeError(
            f"Cổng {CDP_PORT} đang bị dùng, hãy tắt Chrome cũ: pkill -f remote-debugging-port"
        )
    if not os.environ.get("DISPLAY") and not os.environ.get("WAYLAND_DISPLAY"):
        raise RuntimeError("Không có DISPLAY, hãy chạy qua: xvfb-run -a python main.py")

    args = [
        CHROME_PATH,
        f"--remote-debugging-port={CDP_PORT}",
        f"--user-data-dir={_profile_dir(proxy)}",
        "--lang=vi-VN",
        "--window-size=1366,768",
        "--no-first-run",
        "--no-default-browser-check",
    ]

    if os.geteuid() == 0:
        args.append("--no-sandbox")

    if force_proxy or PROXY_MODE == MODE.PROXY:
        if not proxy:
            raise ValueError("Proxy mode yêu cầu proxy")
        args.append(f"--proxy-server={proxy}")

    proc = subprocess.Popen(
        args,
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL
    )
    _chrome_procs.append(proc)

    for _ in range(30):
        if proc.poll() is not None:
            _stop_chrome(proc)
            raise RuntimeError("Chrome thoát ngay khi khởi động (kiểm tra profile bị khóa/DISPLAY)")
        if _port_open(CDP_PORT):
            break
        time.sleep(0.5)
    else:
        _stop_chrome(proc)
        raise TimeoutError("Chrome không mở được cổng remote debugging")

    try:
        browser = playwright.chromium.connect_over_cdp(f"http://127.0.0.1:{CDP_PORT}")
        if not browser.contexts:
            raise RuntimeError("Chrome CDP đã kết nối nhưng không có browser context mặc định")
        return browser.contexts[0]
    except Exception:
        _stop_chrome(proc)
        raise

def close_browser_context(context):
    if context is None:
        return
    try:
        context.browser.close()
    except Exception:
        pass
    for proc in list(_chrome_procs):
        _stop_chrome(proc)
