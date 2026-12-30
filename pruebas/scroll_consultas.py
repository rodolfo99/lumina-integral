"""Regresión de scroll en el cliente compilado, con API simulada (sin modificar una BD)."""
import os
from urllib.parse import parse_qs, urlparse
from playwright.sync_api import sync_playwright, expect

URL = os.environ.get("LUMINA_SCROLL_URL", "http://127.0.0.1:4200/consultas/")
BOOKS = [{"id": i, "titulo": f"Libro {i}", "autor": "Autor de prueba", "genero": "Ciencia",
          "disponibles": 1, "anio": 2026, "paginas": 100, "obra": str(i), "temas": "Ciencia",
          "resumen": "Ficha ficticia para verificar el scroll."} for i in range(1, 73)]
STATE = {"modelo": "prueba", "fase": "opcional", "listos": 0, "total": len(BOOKS), "dimensiones": 0}
LOANS = [{"id": i, "libro": i, "inicio": "2026-01-01T00:00:00Z", "devolucion": "2026-01-02T00:00:00Z"}
         for i in range(1, 51)]


def prueba(browser, width, height):
    page = browser.new_page(viewport={"width": width, "height": height})
    page.set_default_timeout(10000)
    errors, offsets, searches, cursors, loans, favorites, personal = [], [], [], [], [], [], []
    failed = False
    page.on("pageerror", lambda error: errors.append(str(error)))

    def respond(route):
        nonlocal failed
        url = urlparse(route.request.url)
        path, q = url.path, parse_qs(url.query)
        offset = int(q.get("desde", [0])[0])
        if path == "/api/public/reloj":
            data = {"zona": "America/Mexico_City"}
        elif path == "/api/auth/me":
            data = {"username": "reader", "displayName": "Lector", "roles": ["LECTOR"]}
        elif path == "/api/lumina/yo/inicio":
            data = {"lectores": [{"id": 1, "nombre": "Lector"}], "libros": BOOKS[:3], "activos": [],
                    "cuenta": {"movimientos": 50, "titulos": 50}, "guardados": list(range(1, 51)), "estado": STATE}
        elif path in ("/api/lumina/yo/reservas", "/api/lumina/yo/historial"):
            data = []
        elif path == "/api/lumina/estado":
            data = STATE
        elif path == "/api/lumina/generos":
            data = ["Ciencia"]
        elif path == "/api/lumina/libros":
            offsets.append(offset)
            # Una página falla una sola vez: el scroll no debe reintentar en bucle.
            if offset == 24 and not failed:
                failed = True
                route.fulfill(status=503, json={"mensaje": "Fallo simulado"})
                return
            data = {"items": BOOKS[offset:offset + 24], "hayMas": offset + 24 < len(BOOKS)}
        elif path in ("/api/lumina/buscar", "/api/lumina/yo/busquedas"):
            body = route.request.post_data_json
            offset = body.get("desde", 0)
            searches.append((body["texto"], offset, body.get("genero")))
            items = BOOKS[offset:offset + 24] if not body.get("genero") else BOOKS[:3]
            data = {"libros": [x["id"] for x in items], "tarjetas": items, "semantica": body.get("semantica", False),
                    "aviso": "", "hayMas": not body.get("genero") and not body.get("semantica") and offset + 24 < len(BOOKS)}
            if path.endswith("/yo/busquedas"):
                data["idBusqueda"] = 12
        elif path == "/api/lumina/yo/prestamos":
            loans.append((q.get("activos", [""])[0], offset))
            items = [] if q.get("activos") == ["true"] else LOANS[offset:offset + 24]
            data = {"items": items, "libros": BOOKS, "hayMas": bool(items) and offset + 24 < len(LOANS)}
        elif path == "/api/lumina/tarjetas":
            ids = [int(i) for i in q.get("ids", [""])[0].split(",") if i]
            favorites.append(ids)
            data = [x for x in BOOKS if x["id"] in ids]
        elif path == "/api/lumina/yo/por-prestamo":
            cursor = int(q.get("cursor", [0])[0])
            cursors.append(cursor)
            rows = [{"prestamo": i, "origen": i, "inicio": "2026-01-01T00:00:00Z",
                     "sugerencias": [{"libro": 10 + j, "puntaje": 0.9} for j in range(8)]}
                    for i in range(cursor + 1, min(cursor + 3, 7))]
            data = {"filas": rows, "libros": BOOKS[:20], "total": 6,
                    "cursor": rows[-1]["prestamo"] if rows else None}
        elif path == "/api/lumina/yo/para-ti/pagina":
            personal.append(offset)
            data = {"items": [{"libro": i, "puntaje": 0.8} for i in range(offset + 1, min(offset + 25, 51))],
                    "libros": BOOKS, "hayMas": offset + 24 < 50, "metodo": "tfidf", "referencias": []}
        elif path in ("/api/lumina/yo/comunidad", "/api/lumina/populares", "/api/lumina/yo/por-busquedas", "/api/lumina/mas-buscados"):
            data = {"items": [], "libros": [], "hayMas": False, "metodo": "tfidf", "referencias": []}
        else:
            errors.append(f"Ruta no simulada: {path}")
            route.fulfill(status=404, json={})
            return
        route.fulfill(json=data)

    def bottom():
        page.evaluate("window.scrollTo(0, document.documentElement.scrollHeight)")

    def count_cards(n):
        expect(page.locator(".grid .tarjeta")).to_have_count(n)

    def nav(name):
        page.get_by_role("navigation", name="Biblioteca").get_by_role("button", name=name, exact=True).click()

    def no_more_button():
        expect(page.get_by_role("button", name="Mostrar más", exact=False)).to_have_count(0)

    page.route("**/api/**", respond)
    page.add_init_script("sessionStorage.setItem('bf-token', 'prueba-scroll')")
    page.goto(URL)
    expect(page.get_by_role("button", name="Explorar", exact=True)).to_be_visible()
    nav("Explorar")
    count_cards(24)
    assert offsets == [0], offsets
    no_more_button()
    bottom()
    retry = page.get_by_role("button", name="Reintentar", exact=True)
    expect(retry).to_be_visible()
    page.wait_for_timeout(250)
    assert offsets == [0, 24], offsets
    count_cards(24)
    retry.click()
    count_cards(48)
    bottom()
    count_cards(72)
    bottom()
    page.wait_for_timeout(250)
    assert offsets == [0, 24, 24, 48], offsets

    # Cambiar de búsqueda y filtro reinicia la paginación, y el modo semántico no la inventa.
    field = page.get_by_role("textbox", name="Buscar título, autor o tema")
    field.fill("consulta de prueba")
    count_cards(24)
    bottom()
    count_cards(48)
    bottom()
    count_cards(72)
    assert [s[1] for s in searches] == [0, 24, 48], searches
    page.get_by_role("button", name="Ciencia", exact=True).click()
    count_cards(3)
    bottom()
    page.wait_for_timeout(250)
    assert searches[-1] == ("consulta de prueba", 0, "Ciencia"), searches
    page.get_by_role("button", name="Por significado", exact=False).click()
    count_cards(24)
    bottom()
    page.wait_for_timeout(250)
    assert len(searches) == 5, searches

    nav("Mis préstamos")
    page.get_by_role("button", name="Historial (50)").click()
    expect(page.locator(".movimiento")).to_have_count(24)
    bottom()
    expect(page.locator(".movimiento")).to_have_count(48)
    bottom()
    expect(page.locator(".movimiento")).to_have_count(50)
    bottom()
    page.wait_for_timeout(250)
    assert loans == [("true", 0), ("false", 0), ("false", 24), ("false", 48)], loans

    nav("Mi lista")
    count_cards(24)
    bottom()
    count_cards(48)
    bottom()
    count_cards(50)
    no_more_button()

    nav("Inicio")
    # Los carruseles de inicio se solicitan también al acercarse a ellos.
    for _ in range(14):
        bottom()
        page.wait_for_timeout(200)
        if page.locator(".por-prestamo").count() == 6:
            break
    expect(page.locator(".por-prestamo")).to_have_count(6)
    bottom()
    page.wait_for_timeout(250)
    assert cursors == [0, 2, 4], cursors
    no_more_button()
    page.locator(".fila").first.get_by_role("button", name="Ver todo").click()
    count_cards(24)
    bottom()
    count_cards(48)
    bottom()
    count_cards(50)
    bottom()
    page.wait_for_timeout(250)
    assert personal == [0, 24, 48], personal
    assert not errors, errors
    page.close()
    print(f"OK {width}x{height}: exploración, fallo/reintento, búsqueda, filtro, semántica, préstamos, lista y recomendaciones")


if __name__ == "__main__":
    with sync_playwright() as p:
        options = {"executable_path": os.environ["CHROMIUM_PATH"]} if os.environ.get("CHROMIUM_PATH") else {}
        browser = p.chromium.launch(**options)
        try:
            prueba(browser, 1366, 768)
            prueba(browser, 390, 820)
        finally:
            browser.close()
