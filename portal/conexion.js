// Las pestañas abiertas pueden seguir mostrando datos aun después de detener Docker.
(() => {
  let aviso, boton, espera, comprobando = false, fallos = 0;

  function mostrarAviso() {
    if (aviso) return;
    aviso = document.createElement("dialog");
    aviso.id = "lumina-conexion";
    aviso.setAttribute("aria-labelledby", "conexion-titulo");
    aviso.setAttribute("aria-describedby", "conexion-texto");
    aviso.innerHTML = `
      <svg width="46" height="46" viewBox="0 0 24 24" fill="none" stroke="currentColor"
           stroke-width="1.6" stroke-linecap="round" aria-hidden="true">
        <path d="M3 3l18 18M2 8q2-1.6 4-2.3M9.5 5Q16 3.8 22 8M5 12q2-1.5 5-2M15 10q2 .4 4 2M8.5 16q3.5-2.6 7 0"/>
        <circle cx="12" cy="19.5" r="1" fill="currentColor"/>
      </svg>
      <h2 id="conexion-titulo">Sin conexión con Lúmina</h2>
      <p id="conexion-texto">El servidor no responde. Podrás continuar cuando se restablezca la conexión.</p>
      <button type="button">Reintentar ahora</button>`;
    boton = aviso.querySelector("button");
    boton.addEventListener("click", comprobar);
    // Los atajos del módulo que está detrás no deben modificar el formulario.
    aviso.addEventListener("keydown", evento => evento.stopPropagation());
    aviso.addEventListener("cancel", e => e.preventDefault());
    document.body.append(aviso);
    aviso.showModal();
  }

  function programar(ms) {
    clearTimeout(espera);
    if (!document.hidden) espera = setTimeout(comprobar, ms);
  }

  async function comprobar() {
    if (comprobando || document.hidden) return;
    comprobando = true;
    if (boton) boton.disabled = true;
    const control = new AbortController();
    const limite = setTimeout(() => control.abort(), 4000);
    try {
      const respuesta = await fetch("/actuator/health/readiness", {
        cache: "no-store", credentials: "omit", signal: control.signal
      });
      if (!respuesta.ok || (await respuesta.json()).status !== "UP") throw new Error();
      fallos = 0;
      // Cerrar sin recargar conserva lo que el personal estaba capturando.
      if (aviso) {
        aviso.close();
        aviso.remove();
        aviso = boton = null;
      }
    } catch {
      if (++fallos >= 2) mostrarAviso();
    } finally {
      clearTimeout(limite);
      comprobando = false;
      if (boton) boton.disabled = false;
      programar(aviso ? 5000 : fallos ? 1500 : 10000);
    }
  }

  document.addEventListener("visibilitychange", () => programar(0));
  window.addEventListener("online", comprobar);
  window.addEventListener("offline", comprobar);
  window.addEventListener("pageshow", evento => { if (evento.persisted) comprobar(); });
  programar(10000);
})();
