"""Aceptación con Playwright sobre una instalación de prueba con la demo de Lúmina."""
import os
from pathlib import Path
from urllib.parse import parse_qs, urlsplit
from playwright.sync_api import sync_playwright

base = os.getenv("BF_URL", "http://127.0.0.1:8091").rstrip("/")
captures = os.getenv("OPAC_CAPTURE_DIR")
assert os.environ.get("LUMINA_PRUEBAS") == "1", "Usar solamente con una instalación de prueba."

with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=os.getenv("OPAC_BROWSER"), headless=True,
                                 args=["--disable-dev-shm-usage", "--disable-gpu"])
    errors = []
    for who in ("visitante", "rodolfo", "admin"):
        page = browser.new_page(viewport={"width": 1366, "height": 960}, has_touch=True)
        page.set_default_timeout(9500)
        page.on("pageerror", lambda exc: errors.append(str(exc)))
        requests = []
        page.on("request", lambda req: requests.append((urlsplit(req.url).path, "authorization" in req.headers)))
        def go(path):
            r = page.goto(base+path, wait_until="networkidle")
            assert r.status == 200, (path, r.status)
        def button(label):
            return page.get_by_role("button", name=label, exact=True)
        def check(view):
            text = page.locator("body").inner_text()
            for word in ("Análisis", "Administración", "Todos los módulos", "BIBFRAME", "MARC 21", "Instance", "Gestión bibliotecaria"):
                assert word not in text, (view, word)
            for link in page.locator("a[href]").evaluate_all("nodes=>nodes.map(a=>a.pathname)"):
                assert link.startswith("/opac/"), link
            for width in (1366, 768, 390, 320):
                page.set_viewport_size({"width":width,"height":900})
                page.wait_for_timeout(90)
                assert page.evaluate("document.documentElement.scrollWidth") <= width, (view, width)
                if captures and who=="visitante" and width in (1366,390):
                    page.screenshot(path=str(Path(captures)/f"{view}-{width}.png"))
            page.set_viewport_size({"width":390,"height":845})
        go("/")
        assert page.locator('a[href="/analisis/"]').count() == 0
        if who != "visitante":
            button("Iniciar sesión").click()
            page.locator("#usuario").fill(who)
            page.locator("#clave").fill(os.environ["ADMIN_PASSWORD" if who=="admin" else "DEMO_PASSWORD"])
            button("Entrar").click()
            if who == "admin":
                page.locator('a[href="/analisis/"]').wait_for()
            else:
                page.wait_for_url(base+"/consultas/")
                go("/")
                assert page.locator('a[href="/analisis/"]').count() == 0
                go("/analisis/")
                page.wait_for_url(base+"/opac/")
                page.locator(".book").first.wait_for()
        requests.clear()
        go("/opac/")
        page.locator(".book").first.wait_for()
        check("catalogo")
        page.get_by_label("Buscar en el catálogo").fill("Atlas de la noche")
        with page.expect_response(lambda r: parse_qs(urlsplit(r.url).query).get("q")==["Atlas de la noche"]):
            button("Buscar").tap()
        page.locator("section[aria-busy=false]").wait_for()
        link = page.locator(".book a").filter(has_text="Atlas de la noche").first
        link.wait_for()
        link.tap()
        page.locator(".record h1").wait_for()
        page.wait_for_load_state("networkidle")
        assert page.locator(".holding").count() > 0
        assert page.locator(".large-cover img").evaluate("e=>e.naturalWidth>0")
        check("ficha")
        if who == "visitante":
            page.locator(".edition summary").first.tap()
            assert "Español" in page.locator(".edition dl").first.inner_text()
            page.get_by_text("Cómo citar esta obra", exact=True).tap()
            with page.expect_download() as download:
                button("Descargar cita").tap()
            assert "Atlas de la noche" in download.value.path().read_text()
            page.get_by_text("← Volver al catálogo").tap()
            page.locator(".book").first.wait_for()
            assert page.get_by_label("Buscar en el catálogo").input_value()=="Atlas de la noche"
            button("Limpiar").tap()
            page.get_by_text("32 títulos",exact=True).wait_for()
            button("Filtros").tap()
            check("filtros")
            page.get_by_label("Autor",exact=True).fill("Vera Montes")
            with page.expect_response(lambda r: parse_qs(urlsplit(r.url).query).get("author")==["Vera Montes"]) as filtered:
                button("Aplicar filtros").tap()
            expected = [w["authors"] for w in filtered.value.json()["items"]]
            page.locator("section[aria-busy=false]").wait_for()
            assert expected and all("Vera Montes" in s for s in expected), expected
            assert page.locator(".book p").all_inner_texts() == expected
            button("Limpiar").tap()
            page.get_by_text("32 títulos", exact=True).wait_for()
            page.get_by_label("Solo disponibles").tap()
            page.get_by_text("29 títulos", exact=True).wait_for()
            assert not page.locator(".stock.out").count()
            button("Siguiente").tap()
            page.get_by_text("Página 2 de 2", exact=False).wait_for()
            assert "page=1" in page.url
            for view in ("browse", "repository", "library"):
                go("/opac/?vista="+view)
                check(view)
        assert all(path.startswith("/api/public/") and not auth for path,auth in requests
                   if path.startswith("/api/")), requests
        if who == "admin":
            go("/analisis/")
            button("Importar MARC 21").wait_for()
        print("OK ·", who, "· catálogo público independiente y navegación por permisos")
        page.close()
    browser.close()
    assert not errors,errors
