# Рендер макетів CR-001 у PNG 1179×2556 (393×852 dp, масштаб 3).
# Запуск із цієї теки: python3 shot.py  (потрібен пакет playwright і Chromium)
import pathlib
from playwright.sync_api import sync_playwright

here = pathlib.Path(__file__).resolve().parent
with sync_playwright() as p:
    browser = p.chromium.launch()
    page = browser.new_page(viewport={"width": 1800, "height": 1000}, device_scale_factor=3)
    page.goto((here / "mockups.html").as_uri())
    page.wait_for_timeout(500)
    for screen_id in ["today", "plants", "lia", "chat"]:
        page.locator("#" + screen_id).screenshot(path=str(here / f"out_{screen_id}.png"))
    browser.close()
