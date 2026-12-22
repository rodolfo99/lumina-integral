"use strict";
const $=id=>document.getElementById(id);
const modules=[
  ["adquisiciones","Adquisiciones","Presupuestos, pedidos, donaciones y recepción de material.","M3 4h3l2 12h11l2-8H7 M9 20h1m7 0h1 M14 2v4m-2-2h4"],
  ["analisis","Análisis","Fichas, ediciones, portadas, autoridades e intercambio de datos.","M4 4h5l3 2 3-2h5v15h-5l-3 2-3-2H4z M12 6v15 M7 8h2m-2 4h2m6-4h2m-2 4h2"],
  ["prestamos","Préstamos","Lectores, reservas, renovaciones y devoluciones.","M3 7h17l-4-4m4 4-4 4M21 17H4l4-4m-4 4 4 4"],
  ["inventario","Inventario","Ejemplares, conteo físico, traslados y faltantes.","M8 5H4v16h16V5h-4 M8 3h8v4H8z M8 13l3 3 5-6"],
  ["servicios","Servicios","Equipos de cómputo, espacios, visitas y atenciones.","M3 4h18v12H3z M12 16v4m-4 0h8 M3 13h18"],
  ["repositorio","Repositorio digital","Colecciones, depósitos, revisión y archivos publicados.","M3 6V4h7l2 2h9v14H3z M12 17V10m-3 3 3-3 3 3"],
  ["administracion","Administración","Cuentas, permisos, zona horaria, reportes y respaldos.","M4 6h8m4 0h4M4 12h3m4 0h9M4 18h10m4 0h2 M12 4h4v4h-4zM7 10h4v4H7zM14 16h4v4h-4z"],
  ["opac","OPAC público","Búsqueda avanzada, disponibilidad por biblioteca y citas.","M20 20l-5-5 M17 10a7 7 0 1 1-14 0 7 7 0 1 1 14 0"]
];
const token=()=>sessionStorage.getItem("bf-token");
let destino="";
const acceso=(dest="")=>{
  destino=dest;
  $("error").textContent="";
  $("indicacion").textContent=dest==="/consultas/"?"Entra con tu cuenta de lector para ver tus recomendaciones y reservas.":"Usa tu cuenta de la biblioteca.";
  $("dialogo").showModal();
};
const roles={
  analisis:["ANALYSIS"], inventario:["INVENTORY"], prestamos:["LOANS"],
  adquisiciones:["ACQUISITIONS"], administracion:["ADMIN"], servicios:["SERVICES"],
  repositorio:["REPOSITORY","REPOSITORY_REVIEW"]
};
function identify(user){
  $("nombre").textContent=user.displayName;
  $("acceso").textContent="Salir";
  $("modulos").replaceChildren();
  const permitted=id=>user.roles.includes("ADMIN") || roles[id]?.some(r=>user.roles.includes(r));
  const staff=modules.filter(([id])=>id!=="opac" && permitted(id));
  $("gestion").hidden=!staff.length;
  $("pie").textContent=staff.length?"BIBFRAME 2.0 · MARC 21":"";
  if(!staff.length) return;
  for (const [id,title,description,icon] of modules){
    if(id!=="opac" && !permitted(id)) continue;
    const a=document.createElement("a");
    a.href="/"+id+"/";
    a.innerHTML='<span class="icon"><svg aria-hidden="true" viewBox="0 0 24 24"><path d="'+icon+'"/></svg><i class="ir" aria-hidden="true"></i></span><b>'+title+'</b><p>'+description+'</p>';
    $("modulos").append(a);
  }
}
async function start(){
  if(token()){
    const res=await fetch("/api/auth/me",{headers:{Authorization:"Bearer "+token()}});
    if(res.ok) identify(await res.json());
    else if(res.status===401) sessionStorage.removeItem("bf-token");
  }
  if(!token()&&new URLSearchParams(location.search).get("acceso")==="lector") acceso("/consultas/");
  const info=await fetch("/api/public/reloj",{cache:"no-store"}).then(r=>r.json());
  const fmt=new Intl.DateTimeFormat("es-MX",{timeStyle:"short",timeZone:info.zona});
  const tick=()=>{$("reloj").textContent=info.zona.replaceAll("_"," ")+" · "+fmt.format(new Date());};
  tick();setInterval(tick,20000);
}
$("acceso").onclick=async()=>{
  if(!token()){ acceso();return; }
  try{ await fetch("/api/auth/logout",{method:"POST",headers:{Authorization:"Bearer "+token()}}); }
  finally {sessionStorage.removeItem("bf-token");location.replace("/");}
};
document.querySelector(".cerrar").onclick=()=>$("dialogo").close();
$("dialogo").onclose=()=>{$("clave").value="";history.replaceState(null,"","/");};
$("autenticar").onsubmit=async e=>{
  e.preventDefault();
  const button=e.currentTarget.querySelector('[type="submit"]');
  button.disabled=true;
  $("error").textContent="";
  try{
    const r=await fetch("/api/auth/login",{method:"POST",headers:{"Content-Type":"application/json"},
      body:JSON.stringify({username:$("usuario").value.trim(),password:$("clave").value})});
    const result=await r.json();
    if(!r.ok){$("error").textContent=result.detail || "Revisa tu usuario y contraseña.";return;}
    sessionStorage.setItem("bf-token",result.token);
    const reader=result.user.roles.every(x=>x==="QUERY");
    identify(result.user);
    $("dialogo").close();
    if(destino || reader) location.assign(destino||"/consultas/");
  }catch{ $("error").textContent="No se pudo iniciar sesión. Comprueba la conexión."; }
  finally{button.disabled=false;}
};
window.addEventListener("pageshow",e=>{if(e.persisted)location.reload();});
start().catch(()=>{$("reloj").textContent="No se pudo consultar el reloj";});
