import {cpSync,rmSync,mkdirSync,existsSync,readFileSync,writeFileSync} from "node:fs";
import {fileURLToPath} from "node:url";
process.chdir(fileURLToPath(new URL("..",import.meta.url)));
const dir="build/web";
rmSync(dir,{recursive:true,force:true});
mkdirSync(dir,{recursive:true});
cpSync("portal",dir,{recursive:true});
// El portal y los nueve módulos empaquetados se sirven desde el mismo proceso.
function incluirConexion(carpeta) {
  const index = carpeta + "/index.html";
  const html = readFileSync(index, "utf8");
  const conexion = '<link rel="stylesheet" href="/conexion.css"><script defer src="/conexion.js"></script>';
  if (!html.includes("</head>")) throw new Error("Falta la cabecera de " + index);
  writeFileSync(index, html.replace("</head>", conexion + "</head>"));
}
incluirConexion(dir);
for(const name of ["analisis","administracion","inventario","prestamos","servicios","repositorio","adquisiciones","opac","consultas"]){
 const path=name==="consultas"?"cliente/dist/lumina":"frontend/dist/"+name;
 if(!existsSync(path+"/browser/index.html"))throw new Error("Falta compilar "+name);
 cpSync(path+"/browser",dir+"/"+name,{recursive:true});
 incluirConexion(dir+"/"+name);
 if(existsSync(path+"/3rdpartylicenses.txt"))cpSync(path+"/3rdpartylicenses.txt",dir+"/"+name+"/licencias.txt");
}
cpSync("cliente/node_modules/@fontsource-variable/manrope/files/manrope-latin-wght-normal.woff2",dir+"/manrope.woff2");
cpSync("cliente/node_modules/@fontsource/dm-serif-display/files/dm-serif-display-latin-400-normal.woff2",dir+"/dm.woff2");
