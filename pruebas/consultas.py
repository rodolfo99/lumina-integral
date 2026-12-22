"""Aceptación de la cuenta en Lúmina y del aviso de conexión con la demo."""
import os
from pathlib import Path
from playwright.sync_api import sync_playwright

assert os.environ.get("LUMINA_PRUEBAS") == "1", "Usar solamente en una instalación de pruebas."
base = os.getenv("BF_URL", "http://127.0.0.1:8091").rstrip("/")
captures = os.getenv("LUMINA_CAPTURE_DIR")
with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=os.getenv("OPAC_BROWSER"), headless=True,
                                 args=["--disable-dev-shm-usage", "--disable-gpu"])
    errors = []
    for login, name in ((None, "Visitante"), ("admin", "Administrador"), ("rodolfo", "Rodolfo")):
        page = browser.new_page(viewport={"width": 1366, "height": 910}, has_touch=True)
        page.set_default_timeout(10000)
        page.on("pageerror", lambda exc: errors.append(str(exc)))
        if login:
            page.goto(base + "/?acceso=lector")
            page.locator("#usuario").fill(login)
            page.locator("#clave").fill(os.environ["ADMIN_PASSWORD" if login == "admin" else "DEMO_PASSWORD"])
            page.get_by_role("button", name="Entrar", exact=True).click()
            page.wait_for_url(base + "/consultas/")
        else:
            page.goto(base + "/consultas/")
        account = page.get_by_role("button", name="Cuenta y módulos", exact=True)
        account.wait_for()
        assert account.get_attribute("aria-description") == name
        assert account.locator("b").inner_text() == name
        if login:
            assert "Visitante" not in page.locator("body").inner_text()
        account.click()
        menu = page.locator(".menu")
        menu.wait_for()
        admin = menu.get_by_role("link", name="Administración", exact=True)
        assert admin.count() == int(login == "admin")
        if login:
            assert "@" + login in menu.inner_text()
        for width in (1366, 1024, 880, 768, 390, 320):
            page.set_viewport_size({"width": width, "height": 820})
            page.wait_for_timeout(110)
            assert page.evaluate("document.documentElement.scrollWidth") <= width, (name, width)
            box = menu.bounding_box()
            assert box["x"] >= 0 and box["x"] + box["width"] <= width, (name, width, box)
            if login == "admin":
                assert "Admin" in account.inner_text()
                if captures and width in (1366, 390, 320):
                    page.screenshot(path=str(Path(captures)/f"admin-{width}.png"))
        if login == "admin":
            admin.tap()
            page.get_by_role("button", name="Usuarios y permisos", exact=True).wait_for()
            page.goto(base + "/consultas/")
            account.tap()
            menu.get_by_role("button", name="Cerrar sesión").tap()
            page.wait_for_url(base + "/")
            page.goto(base + "/consultas/")
            account.wait_for()
            assert account.get_attribute("aria-description") == "Visitante"
            account.tap()
            menu.get_by_text("Iniciar sesión").wait_for()
            assert not admin.count()
        elif login:
            account.tap()
            page.get_by_role("button", name="Mis préstamos").tap()
            page.get_by_text("Historial (4)", exact=True).wait_for()
        print("OK · Perfil de", name, "y permisos en Consultas", flush=True)
        page.close()

    page = browser.new_page(viewport={"width": 360, "height": 760})
    page.on("pageerror", lambda exc: errors.append(str(exc)))
    for path in ("/", "/consultas/", "/opac/", "/administracion/"):
        page.goto(base + path, wait_until="networkidle")
        if path == "/consultas/":
            page.locator(".buscar input").fill("Atlas de la noche")
        notice = page.locator("#lumina-conexion")
        page.route("**/actuator/health/readiness", lambda route: route.abort())
        page.evaluate("window.dispatchEvent(new Event('offline'))")
        page.wait_for_timeout(350)
        assert notice.count() == 0
        notice.wait_for(timeout=5000)
        page.keyboard.press("Escape")
        assert notice.is_visible()
        page.unroute("**/actuator/health/readiness")
        notice.get_by_role("button", name="Reintentar ahora").click()
        notice.wait_for(state="detached", timeout=6000)
        if path == "/consultas/":
            assert page.locator(".buscar input").input_value() == "Atlas de la noche"
        print("OK · Interrupción y recuperación en", path, flush=True)
    browser.close()
    assert not errors, errors
