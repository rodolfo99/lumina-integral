"""Aceptación en una base nueva y desechable con datos de demostración. Ver docs/PRUEBAS.md."""
import datetime as dt
import os
from pathlib import Path
import httpx

assert os.environ.get("LUMINA_PRUEBAS") == "1", "Usar sólo en una base temporal de pruebas."
api = httpx.Client(base_url=os.environ.get("BF_URL", "http://127.0.0.1:8091")+"/api/", trust_env=False, timeout=45)
def call(method, path, session=None, status=200, **kwargs):
    headers = {"Authorization": "Bearer " + session} if session else {}
    r = api.request(method, path, headers=headers, **kwargs)
    assert r.status_code == status, (path, r.status_code, r.text[:260])
    if "application/json" in r.headers.get("content-type","") and r.content:
        return r.json()
    return r.content

def get(path, session=None, **kwargs):
    return call("GET", path, session, **kwargs)

def login(name):
    return call("POST","auth/login",json={"username":name,"password":os.environ["ADMIN_PASSWORD" if name=="admin" else "DEMO_PASSWORD"]})["token"]

admin,rod,sof = map(login,("admin","rodolfo","sofia"))
a=get("admin/dashboard",admin)
assert [a[k] for k in ("works","instances","items","patrons","openLoans")]==[32,32,32,22,3],a
assert get("public/catalog")["total"]==32
inicio=get("lumina/yo/inicio",rod)
assert inicio["cuenta"]=={"movimientos":4,"titulos":4} and len(inicio["lectores"])==1
assert get("lumina/yo/inicio")["lectores"][0]["id"]==0
assert get("lumina/yo/inicio",sof)["lectores"][0]["id"]==2
get("admin/users",rod,status=403)
call("PUT","lumina/yo/guardados/1",status=401)
call("PUT","lumina/yo/guardados/1",rod,status=204)
assert get("lumina/yo/inicio",rod)["guardados"]==[1] and not get("lumina/yo/inicio",sof)["guardados"]
call("DELETE","lumina/yo/guardados/1",rod,status=204)
assert len(get("lumina/yo/historial",rod))==2
for path in ("yo/para-ti/pagina","yo/comunidad","yo/por-busquedas","yo/por-prestamo","populares","mas-buscados","libros/1/similares","yo/motivos/1"):
    assert get("lumina/"+path,rod),path
assert 9 in call("POST","lumina/buscar",json={"texto":"inteligencia artificial","semantica":True})["libros"]
call("POST","lumina/yo/busquedas",rod,201,json={"texto":"astronomía","semantica":False})
assert get("lumina/yo/historial",rod)[0]["texto"]=="astronomía"
print("OK · Datos iniciales, búsqueda sin modelo, seis filas, perfiles y favoritos privados")
book=inicio["libros"][0]
wid=book["obra"]
record=get("catalog/works/"+wid,admin)
for visitante in (None, rod, admin):
    publica=get("public/catalog/"+wid,visitante)
    assert publica["title"]==record["title"] and publica["portada"]
    assert "classificationScheme" not in publica and "classification" not in publica
    for ed in publica["instances"]:
        assert not {"workId","version","responsibilityStatement"}.intersection(ed)
        for item in ed["items"]:
            assert set(item)=={"libraryName","shelfmark","status"},item
for usuario,estado in ((None,401),(rod,403)):
    for path in ("catalog/works","catalog/works/"+wid,"catalog/works/"+wid+"/rdf","catalog/exchange/"+wid):
        get(path,usuario,status=estado)
    call("POST","catalog/works",usuario,estado,json={})
print("OK · OPAC sin campos de gestión y acceso a Análisis limitado al personal")
instance=record["instances"][0]["id"]
cover="catalog/instances/"+instance+"/cover"
jpeg=Path(__file__).with_name("portada-ejemplo.jpg").read_bytes()
files={"file":("cubierta.jpg",jpeg,"image/jpeg")}
call("POST",cover,rod,403,files=files)
call("POST",cover,admin,400,files={"file":("invalida.jpg",b"invalid","image/jpeg")})
first=call("POST",cover,admin,files=files)["coverRevision"]
call("POST",cover,admin,409,files=files)
link=get("lumina/libros/1")["portada"]
assert link.endswith(first)
assert get("public/catalog/"+wid)["instances"][0]["coverRevision"]==first
assert get("public/catalog?q=Atlas")["items"][0]["portada"]==link
assert get(link[5:]).startswith(b"\xff\xd8") and get(link[5:]+"?mini=true").startswith(b"\xff\xd8")
second=call("POST",cover,admin,params={"revision":first},files=files)["coverRevision"]
assert first!=second
get(link[5:],status=404)
call("DELETE",cover,admin,409,params={"revision":first})
call("DELETE",cover,admin,204,params={"revision":second})
assert get("lumina/libros/1")["portada"]=="arte/1.webp"
print("OK · Protección de portada, carga, miniatura, versión, edición concurrente y retiro")
assert "America/Mexico_City" in get("admin/zonas",admin)
for s,status in [(rod,403),(admin,400)]:
    call("PUT","admin/zona",s,status,json={"zona":"Falsa/Zona"})
def zone(z):
    return call("PUT","admin/zona",admin,json={"zona":z})
west=zone("Pacific/Honolulu")
east=zone("Pacific/Kiritimati")
assert dt.date.fromisoformat(east["hoy"])-dt.date.fromisoformat(west["hoy"])==dt.timedelta(days=1)
assert get("public/reloj")["zona"]==east["zona"]
assert get("services/hora",admin,params={"local":"2026-12-21T12:30","zona":east["zona"]})["instante"].endswith("+14:00")
assert "+14:00" in get("admin/reports/loans",admin).decode("utf8")
print("OK · Cambio de día en dos zonas, reloj, horas de reserva y reporte CSV")
rid=call("POST","lumina/yo/reservas/1",rod)["id"]
call("DELETE","lumina/yo/reservas/"+rid,sof,404)
assert get("lumina/yo/reservas",rod)[0]["libro"]==1
call("DELETE","lumina/yo/reservas/"+rid,rod,204)
call("POST","lumina/yo/reservas/1",rod)
pid=get("circulation/patrons?q=LECTOR-001",admin)["items"][0]["id"]
loan=call("POST","circulation/loans",admin,json={"patronId":pid,"barcode":"LUM-0001"})
assert loan["dueOn"]==str(dt.date.fromisoformat(east["hoy"])+dt.timedelta(days=14)),loan
assert not get("lumina/yo/reservas",rod)
assert get("lumina/libros/1")["disponibles"]==0
assert len(get("lumina/yo/inicio",rod)["activos"])==2
zone("America/Mexico_City")
call("POST","circulation/loans/"+loan["id"]+"/return",admin,json={})
assert get("lumina/libros/1")["disponibles"]==1
assert get("lumina/yo/inicio",rod)["cuenta"]["movimientos"]==5
print("OK · Reserva del lector, autorización, préstamo, vencimiento local y devolución")
w=call("POST","catalog/works",admin,json=dict(title="Prueba única milpa",subtitle="",language="spa",summary="Cultivo de maíz en Colima",classification="123",classificationScheme="DDC",status="DRAFT",version=0,contributions=[],subjects=[]))
inst=call("POST","catalog/instances",admin,json=dict(workId=w["id"],title=w["title"],isbn="978-2-00-221331-6",publisher="Universidad de prueba",publicationPlace="Colima",publicationYear=2026,edition="1",extent="100 p.",carrier="volume",version=0))
rev=call("POST","catalog/instances/"+inst["id"]+"/cover",admin,files=files)["coverRevision"]
route="public/portadas/"+inst["id"]+"/"+rev
get(route,status=404)
assert not get("lumina/buscar?q=milpa")["libros"]
def save(w, state):
    return call("PUT","catalog/works/"+w["id"],admin,json={**w,"status":state,"subjects":[],"contributions":[]})
w=save(w,"PUBLISHED")
num=get("lumina/buscar?q=milpa")["libros"][0]
assert get("lumina/buscar?q=9782002213316")["libros"]==[num]
assert get(route)
call("PUT","lumina/yo/guardados/"+str(num),rod,204)
w=save(w,"WITHDRAWN")
assert not get("lumina/buscar?q=milpa")["libros"]
assert not get("lumina/yo/inicio",rod)["guardados"]
get(route,status=404)
w=save(w,"PUBLISHED")
assert get("lumina/yo/inicio",rod)["guardados"]==[num]
import pymarc, io, base64
from rdflib import Graph, Namespace, RDF
from rdflib.compare import isomorphic
from crear_muestra import muestra
BF=Namespace("http://id.loc.gov/ontologies/bibframe/")
graphs=[]
for fmt,parser in [("turtle","turtle"),("rdfxml","xml"),("jsonld","json-ld")]:
    data=get("catalog/works/"+wid+"/rdf?format="+fmt,admin)
    graph=Graph().parse(data=data, format=parser)
    for entity in (BF.Work,BF.Instance,BF.Item):
        assert list(graph.subjects(RDF.type,entity)),(fmt,entity)
    graphs.append(graph)
assert isomorphic(graphs[0],graphs[1]) and isomorphic(graphs[1],graphs[2])
marc=get("catalog/exchange/"+wid+"?format=marc",admin)
xml=get("catalog/exchange/"+wid+"?format=xml",admin)
rec=next(pymarc.MARCReader(marc))
assert rec["245"]["a"]==pymarc.parse_xml_to_array(io.BytesIO(xml))[0]["245"]["a"]
print("OK · Publicación, retiro, BIBFRAME isomorfo en tres formatos y títulos MARC leídos con pymarc")

repair="catalog/exchange/repair"
batch=Path(__file__).with_name("siabuc9-simulado.iso").read_bytes()
def corregir(data,carets=False,usuario=admin,estado=200):
    return call("POST",repair,usuario,estado,files={"file":("entrada.iso",data)},data={"carets":str(carets).lower()})
def importar(data,estado=200):
    return call("POST","catalog/exchange/import",admin,estado,files={"file":("copia.mrc",data)})
originales=get("lumina/buscar?q=volcanes")["libros"]
antes=get("admin/dashboard",admin)["works"]
corregir(batch,True,rod,403)
corregir(batch,estado=400)
corregir(batch[:-2],True,estado=400)
corregir(b"\xf0\xa8\xff",estado=400)
corregir(xml,estado=400)
corregir(marc*501,estado=400)
fixed=corregir(batch,True)
assert fixed["missingTitle"]==0 and fixed["titles"]==["Colima y sus volcanes","La región del Pacífico"],fixed["titles"]
assert fixed["summary"]["caretSubfieldsConverted"]==8
assert fixed["summary"]["recordsValidated"]==2
data=base64.b64decode(fixed["summary"]["corrected"])
for codec,prefix in [("utf-16le",b""),("utf-16be",b""),("utf-16be",b"\xfe\xff"),("utf8",b"\xef\xbb\xbf"),("utf8",b"")]:
    lote=prefix+muestra().encode(codec)
    assert base64.b64decode(corregir(lote)["summary"]["corrected"])==data
literal=corregir(muestra().replace("región","región ^x").encode())
assert literal["titles"][1]=="La región ^x del Pacífico"
records=list(pymarc.MARCReader(data))
assert len(records)==2 and records[1]["999"]["a"]=="Etiqueta local"
assert records[1]["245"]["a"]=="La región del Pacífico"
# El registro 2 carece de 245. Un fallo en el último registro revierte el primero.
mal=data.replace(b"245",b"246",2)
mal=records[0].as_marc()+mal.split(b"\x1d")[1]+b"\x1d"
assert corregir(mal)["missingTitle"]==1
importar(mal,400)
assert get("admin/dashboard",admin)["works"]==antes
lote=importar(data)
assert len(lote["imported"])==2 and lote["skipped"]==0
assert importar(data)["skipped"]==2
for item in lote["imported"]:
    assert get("catalog/works/"+item["id"],admin)["status"]=="DRAFT"
    exported=next(pymarc.MARCReader(get("catalog/exchange/"+item["id"]+"?format=marc",admin)))
    assert exported["999"]["a"]=="Etiqueta local"
assert get("admin/dashboard",admin)["works"]==antes+2
assert get("lumina/buscar?q=volcanes")["libros"]==originales
assert not get("lumina/buscar?q=9786070000018")["libros"]
print("OK · SIABUC 9 simulado, UTF-8 y UTF-16, ^ literal y convertido, 999, validación, reversión y duplicados")
ejemplo=Path(__file__).with_name("catalogo-utf16-caret.marc").read_bytes()
original=corregir(ejemplo,True)
assert original["titles"]==["Titulo"]
assert original["summary"]["caretSubfieldsConverted"]==1
r=next(pymarc.MARCReader(base64.b64decode(original["summary"]["corrected"])))
assert r["001"].data=="123" and r["245"]["a"]=="Titulo"
print("OK · Ejemplo original de Marc2BF recuperado, con su identificador y su título")
motor="admin/procesamiento"
get(motor,rod,status=403)
call("PUT",motor,rod,403,json={"modo":"amd"})
call("PUT",motor,admin,400,json={"modo":"incorrecto"})
config=get(motor,admin)
try:
    for opcion in ("cpu","amd","nvidia","base","auto"):
        result=call("PUT",motor,admin,json={"modo":opcion})
        assert result["preferido"]==opcion and result["activo"]==config["activo"]
        assert get(motor,admin)["preferido"]==opcion
    if not config["habilitado"]:
        call("POST",motor+"/probar",admin,409)
finally:
    call("PUT",motor,admin,json={"modo":config["preferido"]})
print("OK · Preferencia de CPU y GPU por administrador, activa al reiniciar")
