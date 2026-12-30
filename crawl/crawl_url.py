from playwright.sync_api import sync_playwright
import time
import json

from crawl.browser_interact import (
    create_browser_context,
    close_browser_context,
    wait_and_scroll
)
from crawl.proxy_manager import (
    wait_for_working_proxy,
    KiotProxyConfigurationError,
)
from crawl.config import (
    TOPCV_JOB_LIST_URL,
    ITVIEC_JOB_LIST_URL,
    VIETNAMWORKS_URL,
    VIETNAMWORKS_JOB_LIST_URL,
    MAX_PAGE_CRAWL_URL,
    MAX_URL_CRAWL,
    PROXY_MODE,
    MODE
)
from crawl.database import (
    execute_query,
    close_connection
)

from crawl.captcha_check import (
    is_challenge,
    click_checkbox,
    clear_challenge
)


def _handle_challenge_or_wait(page, site_name):
    """Retry a challenge up to three times, then back off for 30 minutes."""
    failed_attempts = 0
    while is_challenge(page):
        if failed_attempts >= 3:
            print(f"[CF] {site_name}: xử lý challenge thất bại 3 lần, chờ 30 phút rồi thử lại trang.")
            time.sleep(1800)
            return False

        failed_attempts += 1
        print(f"[CF] {site_name}: lần xử lý challenge {failed_attempts}/3.")
        try:
            click_checkbox(page)
            if clear_challenge(page, timeout=60):
                print(f"[CF] {site_name}: đã xử lý challenge.")
                return True
        except Exception as error:
            print(f"[CF] {site_name}: lỗi khi xử lý challenge: {error}")

        print(f"[CF] {site_name}: lần {failed_attempts}/3 chưa vượt qua challenge.")

    return True


def VietnamWorks_search_body(page_num):
    return {
        "userId": 0,
        "query": "",
        "filter": [
            {
            "field": "jobFunction",
            "value": "[{\"parentId\":5,\"childrenIds\":[-1]}]"
            }
        ],
        "ranges": [],
        "order": [],
        "hitsPerPage": 50,
        "page": page_num,
        "retrieveFields": [
            "address",
            "benefits",
            "jobTitle",
            "salaryMax",
            "isSalaryVisible",
            "jobLevelVI",
            "isShowLogo",
            "salaryMin",
            "companyLogo",
            "userId",
            "jobLevel",
            "jobLevelId",
            "jobId",
            "jobUrl",
            "companyId",
            "approvedOn",
            "isAnonymous",
            "alias",
            "expiredOn",
            "industries",
            "industriesV3",
            "workingLocations",
            "services",
            "companyName",
            "salary",
            "onlineOn",
            "onlineOnText",
            "simpleServices",
            "visibilityDisplay",
            "isShowLogoInSearch",
            "priorityOrder",
            "skills",
            "profilePublishedSiteMask",
            "jobDescription",
            "jobRequirement",
            "prettySalary",
            "requiredCoverLetter",
            "languageSelectedVI",
            "languageSelected",
            "languageSelectedId",
            "typeWorkingId",
            "createdOn",
            "isAdrLiteJob",
            "applicantSignal",
            "numOfApplications",
            "numberOfRecruits",
            "exposureStatus",
            "exposureStatusV2",
            "jobPriceVnd",
            "isTopPriorityV4",
            "topPriorityType"
        ],
        "summaryVersion": "",
        "variants": "test",
        "variants_v2": "test",
        "variants_v4": "test-2-allocation-v4"
        }

def crawl_topcv_url():
    site = execute_query("SELECT site_id FROM site WHERE site_name = %s", ("TopCV",), fetch="one")
    if not site:
        print("[MAIN] Không tìm thấy site TopCV trong cơ sở dữ liệu.")
        return
    site_id = site["site_id"]
    remain_urls = {
        row["src_url"] for row in execute_query("SELECT src_url FROM source WHERE site_id = %s", (site_id,), fetch=True)
    }
    CAT_FAMILIES = "r257"
    with sync_playwright() as p:
        page_number = 1
        context = None
        refresh_proxy = False
        found_count = 0
        while(page_number <= MAX_PAGE_CRAWL_URL and found_count < MAX_URL_CRAWL):
            try:
                if context is None:
                    proxy = None
                    if PROXY_MODE == MODE.PROXY:
                        proxy = wait_for_working_proxy(TOPCV_JOB_LIST_URL, refresh=refresh_proxy, playwright=p)
                        refresh_proxy = True
                        print(f"[MAIN] Đang sử dụng proxy: {proxy}")
                    context = create_browser_context(p, proxy)
                    page = context.pages[0] if context.pages else context.new_page()
                url = f"{TOPCV_JOB_LIST_URL}?category_family={CAT_FAMILIES}&page={page_number}"
                page.goto(
                    url,
                    wait_until="domcontentloaded",
                    timeout=60000
                )
                wait_and_scroll(page)
                if not _handle_challenge_or_wait(page, "TopCV"):
                    continue
                locator = page.locator('script[type="application/ld+json"]')
                script_content = locator.all_text_contents()
                page_next = page.locator('ul[class="pagination"] a[rel="next"]')
                for script in script_content:
                    try:
                        data = json.loads(script)
                        for entry in data:
                            if not isinstance(entry, dict):
                                continue
                            entry_type = entry.get("@type", [])
                            if "SearchResultsPage" not in entry_type:
                                continue
                            main_entity = entry.get("mainEntity", {})
                            items = main_entity.get("itemListElement", [])
                            if not isinstance(items, list):
                                continue
                            for item in items:
                                if found_count >= MAX_URL_CRAWL:
                                    break
                                if not isinstance(item, dict):
                                    continue
                                job_url = item.get("item", {}).get("url")
                                if not job_url or job_url in remain_urls:
                                    continue
                                remain_urls.add(job_url)
                                execute_query(
                                    "INSERT INTO source (site_id, src_url) VALUES (%s, %s)",
                                    (site_id, job_url)
                                )
                                found_count += 1
                    except json.JSONDecodeError:
                        continue
                print(f"[MAIN] URL công việc đã thu thập từ trang {page_number}: {found_count}")
                if found_count >= MAX_URL_CRAWL:
                    break
                if not page_next.is_visible():
                    print(f"[MAIN] Không còn trang tiếp theo.")
                    break
                page_number += 1
            except KiotProxyConfigurationError:
                raise
            except Exception as e:
                print(f"[MAIN] Lỗi khi thu thập từ trang {page_number}: {e}")
                close_browser_context(context)
                context = None
                continue
        close_browser_context(context)

def crawl_itviec_url():
    site = execute_query("SELECT site_id FROM site WHERE site_name = %s", ("ITviec",), fetch="one")
    if not site:
        print("[MAIN] Không tìm thấy site ITviec trong cơ sở dữ liệu.")
        return
    site_id = site["site_id"]
    remain_urls = {
        row["src_url"] for row in execute_query("SELECT src_url FROM source WHERE site_id = %s", (site_id,), fetch=True)
    }
    with sync_playwright() as p:
        page_number = 1
        context = None
        refresh_proxy = False
        found_count = 0
        while(page_number <= MAX_PAGE_CRAWL_URL and found_count < MAX_URL_CRAWL):
            try:
                if context is None:
                    proxy = None
                    if PROXY_MODE == MODE.PROXY:
                        proxy = wait_for_working_proxy(ITVIEC_JOB_LIST_URL, refresh=refresh_proxy, playwright=p)
                        refresh_proxy = True
                        print(f"[MAIN] Đang sử dụng proxy: {proxy}")

                    context = create_browser_context(p, proxy)
                    page = (
                        context.pages[0]
                        if context.pages
                        else context.new_page()
                    )

                url = f"{ITVIEC_JOB_LIST_URL}?page={page_number}"
                page.goto(
                    url,
                    wait_until="domcontentloaded",
                    timeout=60000
                )
                wait_and_scroll(page)
                if not _handle_challenge_or_wait(page, "ITviec"):
                    continue
                locator = page.locator('script[type="application/ld+json"]')
                script_content = locator.all_text_contents()
                page_next = page.locator('div[class="page next"] a[rel="next"]')
                for script in script_content:
                    try:
                        data = json.loads(script)
                    except json.JSONDecodeError:
                        continue
                    
                    if data.get("@type") != "ItemList":
                        continue
                    items = data.get("itemListElement", [])
                    if not isinstance(items, list):
                        continue
                    for item in items:
                        if found_count >= MAX_URL_CRAWL:
                            break
                        if not isinstance(item, dict):
                            continue
                        job_url = item.get("url")
                        if job_url in remain_urls or not job_url:
                            continue
                        remain_urls.add(item.get("url"))
                        execute_query(
                            "INSERT INTO source (site_id, src_url) VALUES (%s, %s)",
                            (site_id, job_url),
                            fetch=False
                        )
                        found_count += 1
                print(f"[MAIN] Số lượng công việc đã thu thập từ trang {page_number}: {found_count}")
                if found_count >= MAX_URL_CRAWL:
                    break
                if not page_next.is_visible():
                    print(f"[MAIN] Không còn trang tiếp theo.")
                    break
                page_number += 1
            except KiotProxyConfigurationError:
                raise
            except Exception as e:
                print(f"[MAIN] Lỗi khi thu thập từ trang {page_number}: {e}")
                close_browser_context(context)
                context = None
                continue
        close_browser_context(context)

def crawl_vietnamworks_url():
    SITE = execute_query("SELECT site_id FROM site WHERE site_name = %s", ("VietnamWorks",), fetch="one")
    if not SITE:
        print("[MAIN] Không tìm thấy site VietnamWorks trong cơ sở dữ liệu.")
        return
    site_id = SITE["site_id"]

    remain_urls = {
        row["src_url"] for row in execute_query("SELECT src_url FROM source WHERE site_id = %s", (site_id,), fetch=True)
    }
    
    with sync_playwright() as p:
        page_number = 1
        found_count = 0
        proxy = None
        if PROXY_MODE == MODE.PROXY:
            proxy = wait_for_working_proxy(VIETNAMWORKS_URL, playwright=p)
            print(f"[MAIN] Đang sử dụng proxy: {proxy}")
        request_options = {"proxy": {"server": proxy}} if proxy else {}
        request_context = p.request.new_context(**request_options)

        while page_number <= MAX_PAGE_CRAWL_URL and found_count < MAX_URL_CRAWL:
            try:
                body = VietnamWorks_search_body(page_number-1)
                response = request_context.post(
                    VIETNAMWORKS_JOB_LIST_URL,
                    data=body,
                    headers={
                        "Content-Type": "application/json",
                        "Accept": "application/json"
                    },
                    timeout=60000
                )
                if not response.ok:
                    print(f"[MAIN] Lỗi khi gửi yêu cầu POST đến VietnamWorks: {response.status}")
                    if PROXY_MODE == MODE.PROXY:
                        raise RuntimeError(f"VietnamWorks HTTP {response.status}")
                    break

                result = response.json()
                jobs = result.get("data", [])

                if not isinstance(jobs, list):
                    print("[MAIN] Dữ liệu jobs trả về không hợp lệ.")
                    break

                for job in jobs:
                    if found_count >= MAX_URL_CRAWL:
                        break
                    job_url = job.get("jobUrl")

                    if not job_url or job_url in remain_urls:
                        continue

                    remain_urls.add(job_url)
                    execute_query(
                        "INSERT INTO source (site_id, src_url) VALUES (%s, %s)",
                        (site_id, job_url)
                    )
                    found_count += 1
                print(f"[MAIN] URL công việc đã thu thập đến trang {page_number}: {found_count}")
                if found_count >= MAX_URL_CRAWL:
                    break
                if len(jobs) < 50:
                    break
                page_number += 1

            except Exception as e:
                print(f"[MAIN] Lỗi trang {page_number}: {e}")
                if PROXY_MODE == MODE.PROXY:
                    request_context.dispose()
                    proxy = wait_for_working_proxy(VIETNAMWORKS_URL, refresh=True, playwright=p)
                    request_context = p.request.new_context(proxy={"server": proxy})
        request_context.dispose()

def main():
    try:
        print("[MAIN] Bắt đầu thu thập URL từ topcv.")
        crawl_topcv_url()
        time.sleep(30)

        print("[MAIN] Bắt đầu thu thập URL từ itviec.")
        crawl_itviec_url()
        time.sleep(30)

        print("[MAIN] Bắt đầu thu thập URL từ vietnamworks.")
        crawl_vietnamworks_url()

        print("[MAIN] Đã hoàn thành tất cả website.")
    finally:
        close_connection()

if __name__ == "__main__":
    main()
