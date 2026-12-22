import {cpSync,rmSync,mkdirSync,existsSync} from "node:fs";
import {fileURLToPath} from "node:url";
process.chdir(fileURLToPath(new URL("..",import.meta.url)));
const dir="build/web";
rmSync(dir,{recursive:true,force:true});
mkdirSync(dir,{recursive:true});
cpSync("portal",dir,{recursive:true});
for(const name of ["analisis","administracion","inventario","prestamos","servicios","repositorio","adquisiciones","opac","consultas"]){
 const path=name==="consultas"?"cliente/dist/lumina":"frontend/dist/"+name;
 if(!existsSync(path+"/browser/index.html"))throw new Error("Falta compilar "+name);
 cpSync(path+"/browser",dir+"/"+name,{recursive:true});
 if(existsSync(path+"/3rdpartylicenses.txt"))cpSync(path+"/3rdpartylicenses.txt",dir+"/"+name+"/licencias.txt");
}
cpSync("cliente/node_modules/@fontsource-variable/manrope/files/manrope-latin-wght-normal.woff2",dir+"/manrope.woff2");
cpSync("cliente/node_modules/@fontsource/dm-serif-display/files/dm-serif-display-latin-400-normal.woff2",dir+"/dm.woff2");
