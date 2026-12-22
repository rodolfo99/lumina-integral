"""Servidor local simulado para comprobar los criterios del diagnóstico. No mide una GPU física."""
from http.server import BaseHTTPRequestHandler,ThreadingHTTPServer
from threading import Thread
from pathlib import Path
import os, subprocess, json

MODELO="qwen3-embedding:0.6b"
class Servicio(BaseHTTPRequestHandler):
    def log_message(self,*args): pass
    def responder(self,data):
        contenido=json.dumps(data).encode("utf8")
        self.send_response(200)
        self.send_header("Content-Type","application/json")
        self.send_header("Content-Length",str(len(contenido)))
        self.end_headers()
        self.wfile.write(contenido)
    def do_GET(self):
        if self.path=="/api/tags":
            self.responder({"models":[{"name":MODELO,"digest":"ejemplo"}]})
        elif self.path=="/api/ps":
            fila={"name":self.server.nombre}
            if self.server.memoria is not None: fila["size_vram"]=self.server.memoria
            self.responder({"models":[{"name":"modelo-diferente","size_vram":98765},fila]})
        else: self.send_error(404)
    def do_POST(self):
        datos=json.loads(self.rfile.read(int(self.headers.get("Content-Length"))))
        if self.path!="/api/embed" or datos["model"]!=MODELO:
            self.send_error(400)
            return
        lista=datos["input"]
        n=len(lista) if isinstance(lista,list) else 1
        self.responder({"embeddings":[[1.0]+[0.0]*1023 for i in range(n)] if self.server.valido else []})

def comprobar():
    jar=Path(__file__).absolute().parents[1]/"dist/lumina-integral.jar"
    assert jar.is_file()
    with ThreadingHTTPServer(("127.0.0.1",0),Servicio) as servidor:
        Thread(target=servidor.serve_forever,daemon=True).start()
        try:
            for modo,nombre,memoria,valido,esperado in [
                ("rocm",MODELO,0,True,False),
                ("rocm",MODELO,456789,True,True),
                ("vulkan",MODELO,0,True,False),
                ("vulkan",MODELO,123456,True,True),
                ("amd-windows",MODELO,0,True,False),
                ("rocm","otro",345678,True,False),
                ("rocm",MODELO,None,True,False),
                ("rocm",MODELO,123456,False,False),
                ("cpu",MODELO,0,True,True),
                ("cpu",MODELO,345678,True,False),
            ]:
                servidor.nombre,servidor.memoria,servidor.valido=nombre,memoria,valido
                env=dict(os.environ,MODO_EN_USO=modo,MODELO=MODELO,AUTO_DESCARGA="false",
                         OLLAMA_URL="http://127.0.0.1:"+str(servidor.server_port))
                r=subprocess.run(["java","-Xmx192m","-jar",str(jar),"probar-ia"],capture_output=True,timeout=45,env=env)
                out=(r.stdout+r.stderr).decode("utf8",errors="replace").strip()
                assert (r.returncode==0)==esperado,(modo,out)
                if esperado: assert "1024" in out and MODELO in out
                else: assert "No se pudo verificar" in out,out
                print("OK · Simulación",modo,nombre,memoria,valido,out.splitlines()[-1],flush=True)
        finally:
            servidor.shutdown()
if __name__=="__main__": comprobar()
