import math
import time
import urllib.request
from urllib.parse import urlsplit

import requests

from crawl.config import (
    KIOTPROXY_API_KEY,
    PROXY_TIMEOUT,
    MAX_PROXY_ATTEMPTS,
)


class KiotProxyConfigurationError(ValueError):
    pass


class KiotProxyError(RuntimeError):
    def __init__(self, message, retry_after=120):
        super().__init__(message)
        self.retry_after = retry_after


def fetch_kiotproxy_proxies(refresh=False):
    if not KIOTPROXY_API_KEY:
        raise KiotProxyConfigurationError("Cần cấu hình KIOTPROXY_API_KEY trong crawl/.env")

    actions = ("new",) if refresh else ("current", "new")
    for action in actions:
        try:
            response = requests.get(
                f"https://api.kiotproxy.com/api/v1/proxies/{action}",
                params={"key": KIOTPROXY_API_KEY},
                timeout=(3, PROXY_TIMEOUT),
            )
            payload = response.json()
        except (requests.RequestException, ValueError):
            # Request exceptions can contain the complete URL and its API key.
            raise KiotProxyError("Không gọi được API KiotProxy hoặc JSON không hợp lệ") from None

        if not isinstance(payload, dict):
            raise KiotProxyError("KiotProxy trả về dữ liệu không hợp lệ")

        if response.status_code != 200 or payload.get("success") is not True:
            if action == "current" and payload.get("error") == "PROXY_NOT_FOUND_BY_KEY":
                continue

            retry_after = 120
            data = payload.get("data")
            if isinstance(data, dict):
                try:
                    retry_after = max(1, math.ceil(
                        (float(data["nextRequestAt"]) - float(payload["timestamp"])) / 1000
                    ))
                except (KeyError, TypeError, ValueError, OverflowError):
                    pass
            message = str(payload.get("message") or payload.get("error") or "Lỗi API KiotProxy")
            raise KiotProxyError(
                message.replace(KIOTPROXY_API_KEY, "[REDACTED]"),
                retry_after=retry_after,
            )

        data = payload.get("data")
        endpoint = data.get("http") if isinstance(data, dict) else None
        if not isinstance(endpoint, str) or not endpoint.strip():
            raise KiotProxyError("KiotProxy không trả về proxy HTTP")

        endpoint = endpoint.strip()
        if any(char.isspace() or ord(char) < 32 or ord(char) == 127 for char in endpoint):
            raise KiotProxyError("Địa chỉ proxy HTTP từ KiotProxy không hợp lệ")
        proxy = endpoint if "://" in endpoint else f"http://{endpoint}"
        try:
            parsed = urlsplit(proxy)
            valid = (
                parsed.scheme == "http" and parsed.hostname and parsed.port
                and not parsed.username and not parsed.password
                and not parsed.path and not parsed.query and not parsed.fragment
            )
        except ValueError:
            valid = False
        if not valid:
            raise KiotProxyError("Địa chỉ proxy HTTP từ KiotProxy không hợp lệ")
        return [proxy]


def is_proxy_working(proxy, url_test):
    proxy_url = proxy
    try:
        proxy_handler = urllib.request.ProxyHandler({
            "http": proxy_url,
            "https": proxy_url,
        })
        opener = urllib.request.build_opener(proxy_handler)
        request = urllib.request.Request(
            url_test,
            headers={
                "User-Agent": (
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
                    "AppleWebKit/537.36 (KHTML, like Gecko) "
                    "Chrome/131.0.0.0 Safari/537.36"
                )
            }
        )
        with opener.open(
            request,
            timeout=PROXY_TIMEOUT
        ) as response:
            if response.status < 300:
                return True
    except Exception as e:
        print(f"[PROXY] Proxy lỗi: {proxy} | {e}")
        return False
    return False

def find_working_proxy(proxies, url_test):
    if not proxies:
        return None
    attempts = min(
        len(proxies),
        MAX_PROXY_ATTEMPTS
    )
    for index, proxy in enumerate(
        proxies[:attempts],
        start=1
    ):
        print(
            f"[PROXY] Kiểm tra {index}/{attempts}: "
            f"{proxy}"
        )
        if is_proxy_working(proxy, url_test):
            print(
                f"[PROXY] Kết nối kiểm tra thành công: "
                f"{proxy}"
            )
            return proxy
        print("[PROXY] Không kết nối được, thử proxy tiếp theo.")
    return None

def wait_for_working_proxy(url, refresh=False):
    if not KIOTPROXY_API_KEY:
        raise KiotProxyConfigurationError("Cần cấu hình KIOTPROXY_API_KEY trong crawl/.env")

    while True:
        print("[PROXY] Đang yêu cầu proxy mới từ KiotProxy..." if refresh
              else "[PROXY] Đang lấy proxy hiện tại từ KiotProxy...")
        try:
            proxies = fetch_kiotproxy_proxies(refresh=refresh)
        except KiotProxyError as exc:
            print(f"[PROXY] KiotProxy: {exc}. Thử lại sau {exc.retry_after} giây.")
            time.sleep(exc.retry_after)
            continue

        proxy = find_working_proxy(proxies, url)
        if proxy:
            print(f"[PROXY] Đã chọn: {proxy}")
            return proxy

        refresh = True
        print("[PROXY] Proxy không hoạt động. Chờ 2 phút rồi yêu cầu IP mới từ KiotProxy.")
        time.sleep(120)
