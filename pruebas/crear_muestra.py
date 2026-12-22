"""Muestra ficticia de dos fichas con BOM, UTF-16LE, marcadores ^ y longitudes incorrectas."""
from pathlib import Path
import pymarc

def ficha(n, titulo):
    record=pymarc.Record(force_utf8=True)
    record.add_field(pymarc.Field(tag="001", data=f"PRUEBA-S9-{n}"))
    for tag,ind,campo,valor in [
        ("020","  ","a",("9786070000001","9786070000018")[n-1]),
        ("245","00","a",titulo), ("650"," 4","a","Bibliotecas de México"),
        ("999","  ","a","Etiqueta local")
    ]:
        record.add_field(pymarc.Field(tag=tag,indicators=list(ind),subfields=[pymarc.Subfield(campo,valor)]))
    dato=bytearray(record.as_marc())
    dato[:5]=b"00000"
    dato[12:17]=b"00000"
    dato[27:36]=b"000000000"
    return dato.decode("utf8")

def muestra():
    return ficha(1,"Colima y sus volcanes") + ficha(2,"La región del Pacífico")

if __name__=="__main__":
    archivo=Path(__file__).with_name("siabuc9-simulado.iso")
    with archivo.open("xb") as salida:
        salida.write(b"\xff\xfe"+muestra().replace("\x1f","^").encode("utf-16le"))
