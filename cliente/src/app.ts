import {
  Component,
  afterNextRender,
  inject,
  Injector,
  computed,
  signal,
  ElementRef,
  ViewChild,
  viewChildren,
  HostListener,
  OnDestroy,
} from "@angular/core";
import { DecimalPipe, NgTemplateOutlet } from "@angular/common";
import { Icono } from "./icono";
import {
  Afinidades,
  Buscado,
  Comunitaria,
  Grupo,
  Inicio,
  Lote,
  Motivos,
  Pagina,
  Popular,
  Reciente,
  Tarjeta,
  Datos,
  Estado,
  Fila,
  Libro,
  Prestamo,
  PorPrestamo,
  Resultado,
  Seccion,
} from "./tipos";

type Tipo = Fila["icono"];
type Usuario = { username: string; displayName: string; roles: string[] };

function api<T>(ruta: string, method = "GET", signal?: AbortSignal, datos?: object) {
  return solicitar<T>("/lumina" + ruta, method, signal, datos);
}

async function solicitar<T>(
  ruta: string,
  method = "GET",
  signal?: AbortSignal,
  datos?: object,
): Promise<T> {
  const token=sessionStorage.getItem("bf-token");
  const r = await fetch("/api" + ruta, {
    method,
    signal,
    cache: "no-store",
    headers: {
      ...(token ? { Authorization:"Bearer "+token } : {}),
      ...(datos ? { "Content-Type": "application/json" } : {})
    },
    body: datos ? JSON.stringify(datos) : undefined,
  });
  if(r.status===401 && token) {
    sessionStorage.removeItem("bf-token");
    location.replace("/?acceso=lector");
  }
  if (!r.ok) {
    const error = await r.json().catch(() => ({}));
    throw new Error(
      error.mensaje || error.detail || error.message || "No se pudo completar la operación. Inténtalo de nuevo.",
    );
  }
  return r.status === 204 ? (undefined as T) : r.json();
}

@Component({
  selector: "lumina-app",
  imports: [Icono, DecimalPipe, NgTemplateOutlet],
  templateUrl: "./app.html",
})
export class App implements OnDestroy {
  @ViewChild("entrada") entrada?: ElementRef<HTMLInputElement>;
  @ViewChild("dialogo") dialogo?: ElementRef<HTMLDialogElement>;
  private readonly injector = inject(Injector);
  private readonly bandas = viewChildren<ElementRef<HTMLElement>>("banda");
  readonly secciones: Seccion[] = [
    "Inicio",
    "Explorar",
    "Mi lista",
    "Mis préstamos",
  ];
  readonly destacados = computed(() => this.datos()?.libros.map(x=>x.id) ?? []);
  readonly zona=signal("America/Mexico_City");
  // La cuenta del personal puede existir sin una matrícula de lector.
  readonly sesion = signal<Usuario | null>(null);
  readonly admin = computed(() => this.sesion()?.roles.includes("ADMIN") ?? false);
  readonly reservas=signal<{id:string,libro:number,titulo:string}[]>([]);
  reservada(id:number){return this.reservas().find(r=>r.libro===id);}
  async salir(){
    try{ await fetch("/api/auth/logout",{method:"POST",headers:{Authorization:"Bearer "+sessionStorage.getItem("bf-token")}}); }
    finally{sessionStorage.removeItem("bf-token");location.replace("/");}
  }
  fecha(iso:string, largo=false){
    return new Intl.DateTimeFormat("es-MX",{timeZone:this.zona(),dateStyle:largo?"long":"medium"}).format(new Date(iso));
  }
  readonly seccion = signal<Seccion>("Inicio");
  readonly portada = signal(1);
  readonly lector = signal(0);
  readonly datos = signal<Datos | null>(null);
  readonly motor = signal<Estado | null>(null);
  readonly perfil = signal(false);
  readonly genero = signal("Todos");
  private generoExplorar = "Todos";
  readonly consulta = signal("");
  readonly buscando = signal(false);
  readonly semantica = signal(false);
  readonly historialAbierto = signal(false);
  readonly confirmarBorrado = signal(false);
  readonly resultados = signal<Resultado | null>(null);
  readonly fila = signal<Fila | null>(null);
  readonly mensaje = signal("");
  readonly error = signal("");
  readonly ocupado = signal(false);
  readonly cambiando = signal(false);
  readonly ficha = signal<Libro | null>(null);
  readonly afines = signal<number[]>([]);
  readonly pasoPrestamos = 2;
  readonly totalFilas = signal(0);
  private cursor: number | null = null;
  readonly filasPrestamo = computed(() => {
    const visibles = this.datos()?.recomendaciones.porPrestamo ?? [];
    return {
      visibles,
      total: this.totalFilas(),
      hayMas: this.cursor !== null && visibles.length < this.totalFilas(),
    };
  });
  private readonly desdePrestamo = signal<PorPrestamo | null>(null);
  readonly modoHistorial = signal(false);
  readonly nombre = computed(
    () =>
      this.datos()?.lectores.find((l) => l.id === this.lector())?.nombre ?? "",
  );
  readonly nombreCuenta = computed(() => this.sesion()?.displayName || this.nombre());
  readonly activos = computed(() => this.datos()?.activos ?? []);
  readonly enInicio = computed(
    () =>
      this.seccion() === "Inicio" && !this.consulta().trim() && !this.fila(),
  );
  readonly generos = signal(["Todos"]);
  private readonly porId = new Map<number, Tarjeta>();
  readonly destacado = computed(
    () => this.datos()!.libros.find((l) => l.id === this.portada())!,
  );
  readonly referencias = computed(() =>
    (this.datos()?.busquedas.referencias ?? []).map(
      (id) => "«" + this.libro(id).titulo + "»",
    ),
  );
  private readonly motivos = signal<Motivos | null>(null);
  readonly recomendacion = computed(() => {
    const m = this.motivos();
    if (!m) return null;
    const fila = this.desdePrestamo();
    const s = fila?.sugerencias.find((x) => x.libro === this.ficha()?.id);
    const motivo =
      fila && s
        ? { titulo: this.libro(fila.origen).titulo, puntaje: s.puntaje }
        : null;
    return m.propia ||
      m.comunidad ||
      m.popular ||
      m.busqueda ||
      m.buscado ||
      motivo
      ? { ...m, motivo }
      : null;
  });
  readonly filas = computed(() => {
    const r = this.datos()?.recomendaciones;
    if (!r) return [];
    const historial =
      r.titulos === 1
        ? "el título que pediste prestado"
        : "los " + r.titulos + " títulos que pediste prestados";
    // Cada fila conserva su orden aunque un libro destaque por varios motivos.
    const filas: Fila[] = [
      {
        nombre: "Para ti, " + this.nombre(),
        descripcion: "Según el contenido de " + historial + ".",
        icono: "destello",
        ids: r.paraTi.map((x) => x.libro),
      },
      {
        nombre: "Lectores con gustos similares",
        descripcion:
          "Otros libros que pidieron quienes tienen títulos en común contigo.",
        icono: "comunidad",
        ids: r.comunidad.map((x) => x.libro),
      },
      {
        nombre: "Los más prestados",
        descripcion: r.titulos
          ? "En toda la biblioteca. Cada préstamo cuenta, incluso si se repite el título."
          : "Pide un libro para ver sugerencias basadas en tus préstamos.",
        icono: "tendencia",
        ids: r.populares.map((x) => x.libro),
      },
    ];
    const busquedas = this.datos()!.busquedas;
    const referencias = this.referencias();
    filas.push(
      {
        nombre: "Según tus búsquedas",
        descripcion:
          "Por tu interés en " +
          referencias.slice(0, 2).join(" y ") +
          (referencias.length > 2 ? ", entre otros títulos." : "."),
        icono: "buscar",
        ids: busquedas.sugerencias.map((x) => x.libro),
      },
      {
        nombre: "Los más buscados",
        descripcion:
          "Los títulos más buscados por los lectores de la biblioteca.",
        icono: "popular",
        ids: busquedas.masBuscados.map((x) => x.libro),
      },
    );
    for (const fila of this.filasPrestamo().visibles) {
      const origen = this.libro(fila.origen);
      filas.push({
        nombre: "Porque viste «" + origen.titulo + "»",
        descripcion:
          "Por tu préstamo del " +
          this.fecha(fila.inicio,true) +
          " · " +
          origen.genero,
        icono: "vista",
        porPrestamo: fila,
        ids: fila.sugerencias.map((x) => x.libro),
      });
    }
    return filas.filter((f) => f.ids.length);
  });
  private readonly rejilla = signal<number[]>([]);
  readonly seleccion = computed(() => {
    if (this.fila()) return this.fila()!.ids;
    if (this.consulta().trim()) {
      const r = this.resultados();
      const ids = r?.libros ?? [];
      return r?.semantica && this.genero() !== "Todos"
        ? ids.filter((id) => this.libro(id).genero === this.genero())
        : ids;
    }
    return this.rejilla();
  });
  private readonly masFila = signal<Partial<Record<Tipo, boolean>>>({});
  private readonly masRejilla = signal(false);
  readonly hayPagina = computed(() => {
    const fila = this.fila();
    return fila
      ? this.masFila()[fila.icono]
      : this.consulta().trim()
        ? this.resultados()?.hayMas
        : this.masRejilla();
  });
  readonly cargandoPagina = signal(false);
  readonly errorPagina = signal<{ mas: boolean } | null>(null);
  readonly errorMasPrestamos = signal(false);
  readonly cargandoHistorial = signal(false);
  readonly errorHistorial = signal(false);
  readonly cargandoFilas = signal(false);
  readonly errorFila = signal(false);
  readonly pendientes = signal<Tipo[]>([]);
  private readonly orden: Tipo[] = [
    "destello",
    "comunidad",
    "tendencia",
    "buscar",
    "popular",
    "vista",
  ];
  // Al invalidar solo búsquedas o préstamos, el marcador vuelve a la posición
  // de esa sección aunque todavía haya filas válidas por debajo.
  readonly bloques = computed(() => {
    const pendientes = this.pendientes();
    const bloques: { clave: string | number; fila: Fila | null }[] =
      this.filas()
        .filter((f) => !pendientes.includes(f.icono))
        .map((f) => ({ clave: f.porPrestamo?.prestamo ?? f.icono, fila: f }));
    if (pendientes.length) {
      const posicion = this.orden.indexOf(pendientes[0]);
      const i = bloques.findIndex(
        (b) => this.orden.indexOf(b.fila!.icono) > posicion,
      );
      bloques.splice(i < 0 ? bloques.length : i, 0, {
        clave: "carga-" + this.ronda + "-" + pendientes[0],
        fila: null,
      });
    }
    return bloques;
  });
  private observador?: IntersectionObserver;
  private observadorContinuacion?: IntersectionObserver;
  private carga = 0;
  private ronda = 0;
  private pagina = 0;
  private reloj = 0;
  private modificado = 0;
  private espera?: number;
  private notificacion?: number;
  private controlador?: AbortController;
  private resultadoElegido = false;
  private vigilancia = window.setInterval(() => this.comprobar(), 5500);

  constructor() {
    void this.cargar();
  }
  ngOnDestroy() {
    clearInterval(this.vigilancia);
    clearTimeout(this.espera);
    clearTimeout(this.notificacion);
    this.controlador?.abort();
    this.observador?.disconnect();
    this.observadorContinuacion?.disconnect();
  }
  private recordar(libros: Tarjeta[]) {
    for (const l of libros) this.porId.set(l.id, l);
  }
  libro(id: number): Tarjeta {
    return this.porId.get(id)!;
  }
  private readonly porLibroActivo = computed(
    () => new Map(this.activos().map((p) => [p.libro, p])),
  );
  private readonly guardados = computed(() => new Set(this.datos()?.guardados));
  activo(id: number) {
    return this.porLibroActivo().get(id);
  }
  guardado(id: number) {
    return this.guardados().has(id);
  }
  private ruta() { return "/yo"; }
  async cargar() {
    const version = ++this.carga;
    try {
      const [d, reloj, usuario] = await Promise.all([
        api<Inicio>("/yo/inicio"),
        fetch("/api/public/reloj", {cache:"no-store"}).then(r => r.json()),
        sessionStorage.getItem("bf-token") ? solicitar<Usuario>("/auth/me") : null,
      ]);
      if(version!==this.carga) return;
      this.sesion.set(usuario);
      this.zona.set(reloj.zona);
      this.lector.set(d.lectores[0].id);
      this.portada.set(d.libros[0]?.id??0);
      if(this.lector()) await this.leerReservas();
      this.recordar(d.libros);
      this.motor.set(d.estado);
      this.datos.set({
        ...d,
        prestamos: [],
        recomendaciones: {
          titulos: d.cuenta.titulos,
          paraTi: [],
          comunidad: [],
          populares: [],
          porPrestamo: [],
          metodo: "sin_historial",
        },
        busquedas: {
          limite: 10,
          recientes: [],
          sugerencias: [],
          referencias: [],
          masBuscados: [],
          metodo: "sin_historial",
        },
      });
      this.error.set("");
      this.totalFilas.set(0);
      this.cursor = null;
      this.masFila.set({});
      this.programar(this.orden);
      afterNextRender(
        () => {
          for (const b of this.bandas())
            b.nativeElement.scrollTo({ left: 0, behavior: "instant" });
        },
        { injector: this.injector },
      );
    } catch {
      if (version !== this.carga) return;
      this.error.set("No pudimos cargar la biblioteca. Comprueba la conexión con el servidor.");
    }
  }
  async comprobar() {
    if (document.hidden || !this.datos() || this.ocupado()) return;
    const version = this.carga;
    try {
      const estado = await api<Estado>("/estado");
      if (version !== this.carga || this.ocupado()) return;
      const anterior = this.motor();
      this.motor.set(estado);
      if ((estado.fase === "listo") !== (anterior?.fase === "listo")) {
        this.programar(["destello", "buscar", "vista"]);
        if (this.ficha()) this.cargarAfines(this.ficha()!.id);
      }
    } catch {
      /* Se conservan las filas si falla el sondeo. */
    }
  }

  // Solo hay un marcador. Tras añadir una sección, el marcador se mueve hacia
  // abajo y el navegador decide si la siguiente está cerca de la pantalla.
  @ViewChild("proxima") set proxima(ref: ElementRef<HTMLElement> | undefined) {
    this.observador?.disconnect();
    if (!ref) return;
    this.observador = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) void this.siguienteFila();
      },
      { rootMargin: "400px 0px" },
    );
    this.observador.observe(ref.nativeElement);
  }
  // El marcador desaparece durante una petición, al fallar o al agotar los resultados.
  // Al recrearse después de renderizar una página, vuelve a comprobar la distancia.
  @ViewChild("continuar") set continuar(ref: ElementRef<HTMLElement> | undefined) {
    this.observadorContinuacion?.disconnect();
    this.observadorContinuacion = undefined;
    if (!ref) return;
    const observador = new IntersectionObserver(
      (entries) => {
        if (this.observadorContinuacion !== observador || !entries.some((e) => e.isIntersecting)) return;
        if (this.enInicio()) {
          if (!this.errorMasPrestamos()) void this.cargarMasPrestamos();
        } else if (!this.errorPagina() && !this.buscando()) {
          void this.cargarPagina();
        }
      },
      { rootMargin: "400px 0px" },
    );
    this.observadorContinuacion = observador;
    observador.observe(ref.nativeElement);
  }
  private programar(tipos: Tipo[]) {
    ++this.ronda;
    this.errorFila.set(false);
    if (tipos.includes("vista")) this.errorMasPrestamos.set(false);
    this.cargandoFilas.set(false);
    const todos = new Set([...tipos, ...this.pendientes()]);
    const conPrestamos = !!this.datos()?.cuenta.movimientos;
    this.pendientes.set(
      this.orden.filter(
        (t) =>
          todos.has(t) &&
          (conPrestamos || !["destello", "comunidad", "vista"].includes(t)),
      ),
    );
  }
  async siguienteFila() {
    const tipo = this.pendientes()[0];
    if (!tipo || this.cargandoFilas() || !this.enInicio()) return;
    const ronda = this.ronda;
    this.cargandoFilas.set(true);
    this.errorFila.set(false);
    try {
      await this.pedirFila(tipo, false);
      if (ronda === this.ronda) this.pendientes.update((p) => p.slice(1));
    } catch {
      if (ronda === this.ronda) this.errorFila.set(true);
    } finally {
      if (ronda === this.ronda) this.cargandoFilas.set(false);
    }
  }
  private async pedirFila(tipo: Tipo, mas: boolean, pagina?: number) {
    const actual = this.datos()!;
    const ronda = this.ronda;
    const r = actual.recomendaciones;
    const lector = this.ruta();
    const desde = mas
      ? tipo === "destello"
        ? r.paraTi.length
        : r.comunidad.length
      : 0;
    let rec: Partial<Datos["recomendaciones"]> = {};
    let bus: Partial<Datos["busquedas"]> = {};
    let libros: Tarjeta[] = [];
    let hayMas = false;
    switch (tipo) {
      case "destello": {
        const p = await api<Afinidades>(
          lector + "/para-ti/pagina?desde=" + desde,
        );
        rec = {
          paraTi: mas ? [...r.paraTi, ...p.items] : p.items,
          metodo: p.metodo,
        };
        libros = p.libros;
        hayMas = p.hayMas && p.items.length > 0;
        break;
      }
      case "comunidad": {
        const p = await api<Grupo<Comunitaria>>(
          lector + "/comunidad?desde=" + desde,
        );
        rec = { comunidad: mas ? [...r.comunidad, ...p.items] : p.items };
        libros = p.libros;
        hayMas = p.hayMas && p.items.length > 0;
        break;
      }
      case "tendencia": {
        const p = await api<Grupo<Popular>>("/populares");
        rec = { populares: p.items };
        libros = p.libros;
        break;
      }
      case "buscar": {
        const p = await api<Afinidades>(lector + "/por-busquedas");
        bus = {
          sugerencias: p.items,
          metodo: p.metodo,
          referencias: p.referencias,
        };
        libros = p.libros;
        break;
      }
      case "popular": {
        const p = await api<Grupo<Buscado>>("/mas-buscados");
        bus = { masBuscados: p.items };
        libros = p.libros;
        break;
      }
      case "vista": {
        const lote = await api<Lote>(
          lector +
            "/por-prestamo?limite=2" +
            (mas ? "&cursor=" + this.cursor : ""),
        );
        if (ronda !== this.ronda) return;
        rec = {
          porPrestamo: mas ? [...r.porPrestamo, ...lote.filas] : lote.filas,
        };
        this.totalFilas.set(
          lote.filas.length ? lote.total : rec.porPrestamo!.length,
        );
        this.cursor = lote.cursor;
        libros = lote.libros;
        break;
      }
    }
    if (ronda !== this.ronda || (pagina !== undefined && pagina !== this.pagina)) return;
    this.recordar(libros);
    this.masFila.update((m) => ({ ...m, [tipo]: hayMas }));
    this.datos.update((d) => ({
      ...d!,
      recomendaciones: { ...d!.recomendaciones, ...rec },
      busquedas: { ...d!.busquedas, ...bus },
    }));
    if (this.fila()?.icono === tipo)
      this.fila.set(this.filas().find((f) => f.icono === tipo) ?? null);
  }
  async cargarMasPrestamos() {
    if (!this.enInicio() || this.pendientes().length || this.cargandoFilas() || !this.filasPrestamo().hayMas) return;
    const ronda = this.ronda;
    this.errorMasPrestamos.set(false);
    this.cargandoFilas.set(true);
    try {
      await this.pedirFila("vista", true);
    } catch {
      if (ronda === this.ronda) this.errorMasPrestamos.set(true);
    } finally {
      if (ronda === this.ronda) this.cargandoFilas.set(false);
    }
  }
  ir(seccion: Seccion) {
    if(["Mis préstamos","Mi lista"].includes(seccion) && this.requiereLector()) return;
    this.limpiar();
    this.perfil.set(false);
    this.fila.set(null);
    this.seccion.set(seccion);
    this.generoExplorar = "Todos";
    this.genero.set("Todos");
    this.modoHistorial.set(false);
    if (seccion !== "Inicio") void this.cargarPagina(false);
    if (seccion === "Explorar") void this.cargarGeneros();
    window.scrollTo(0, 0);
  }
  private async cargarGeneros() {
    if (this.generos().length > 1) return;
    try {
      this.generos.set(["Todos", ...(await api<string[]>("/generos")).sort()]);
    } catch {
      this.notificar("No se pudieron consultar los géneros.");
    }
  }
  cambiarGenero(g: string) {
    this.genero.set(g);
    if (!this.consulta().trim()) this.generoExplorar = g;
    if (!this.resultados()?.semantica) void this.cargarPagina(false);
  }
  verHistorial(activo: boolean) {
    this.modoHistorial.set(activo);
    void this.cargarPagina(false);
  }
  async cargarPagina(mas = true) {
    if (mas && (this.cargandoPagina() || this.buscando() || !this.hayPagina() || this.enInicio())) return;
    this.errorPagina.set(null);
    const version = ++this.pagina;
    this.cargandoPagina.set(true);
    const d = this.datos()!;
    if (!mas && !this.consulta().trim()) {
      this.rejilla.set([]);
      this.masRejilla.set(false);
    }
    const inicio = mas ? this.rejilla().length : 0;
    const genero = this.genero() === "Todos" ? undefined : this.genero();
    try {
      if (this.fila()) {
        await this.pedirFila(this.fila()!.icono, true, version);
        return;
      }
      if (this.consulta().trim()) {
        const previo = this.resultados();
        const p = await api<Resultado>("/buscar", "POST", undefined, {
          texto: this.consulta().trim(),
          genero,
          desde: mas ? previo?.libros.length : 0,
          semantica: false,
        });
        if (version !== this.pagina) return;
        this.recordar(p.tarjetas);
        this.resultados.set({
          ...p,
          idBusqueda: this.resultados()?.idBusqueda ?? previo?.idBusqueda,
          hayMas: p.hayMas && p.libros.length > 0,
          libros: mas ? [...(previo?.libros ?? []), ...p.libros] : p.libros,
        });
      } else if (this.seccion() === "Explorar") {
        const p = await api<Pagina<Tarjeta>>(
          "/libros?desde=" +
            inicio +
            (genero ? "&genero=" + encodeURIComponent(genero) : ""),
        );
        if (version !== this.pagina) return;
        this.recordar(p.items);
        this.rejilla.update((ids) => [...ids, ...p.items.map((l) => l.id)]);
        this.masRejilla.set(p.hayMas && p.items.length > 0);
      } else if (this.seccion() === "Mi lista") {
        const ids = d.guardados.slice(inicio, inicio + 24);
        const libros = await this.obtenerTarjetas(ids);
        if (version !== this.pagina) return;
        this.recordar(libros);
        this.rejilla.update((prev) => [...prev, ...ids]);
        this.masRejilla.set(d.guardados.length > this.rejilla().length);
      } else if (this.seccion() === "Mis préstamos") {
        if (!mas)
          this.datos.update((actual) => ({ ...actual!, prestamos: [] }));
        const p = await api<Grupo<Prestamo>>(
          this.ruta() +
            "/prestamos?activos=" +
            !this.modoHistorial() +
            "&desde=" +
            (mas ? d.prestamos.length : 0),
        );
        if (version !== this.pagina) return;
        this.recordar(p.libros);
        this.datos.update((actual) => ({
          ...actual!,
          prestamos: mas ? [...actual!.prestamos, ...p.items] : p.items,
        }));
        this.masRejilla.set(p.hayMas && p.items.length > 0);
      }
    } catch {
      if (version === this.pagina) this.errorPagina.set({ mas });
    } finally {
      if (version === this.pagina) this.cargandoPagina.set(false);
    }
  }
  private obtenerTarjetas(ids: number[]) {
    const faltan = ids.filter((id) => !this.porId.has(id));
    return faltan.length
      ? api<Tarjeta[]>("/tarjetas?ids=" + faltan.join(","))
      : Promise.resolve([]);
  }
  mostrarFila(f: Fila) {
    this.errorPagina.set(null);
    this.fila.set(f);
    window.scrollTo(0, 0);
  }
  desplazar(div: HTMLElement, sentido: number) {
    const fin = div.scrollWidth - div.clientWidth;
    const salto = div.clientWidth * 0.85 * sentido;
    const left =
      sentido > 0 && div.scrollLeft >= fin - 3
        ? 0
        : sentido < 0 && div.scrollLeft < 3
          ? fin
          : div.scrollLeft + salto;
    div.scrollTo({ left, behavior: "smooth" });
  }
  cambiarPortada(salto: number) {
    const ids=this.destacados();
    if(ids.length)this.portada.set(ids[(ids.indexOf(this.portada())+salto+ids.length)%ids.length]);
  }
  async abrirHistorial() {
    if(!this.lector()) return;
    if (this.consulta().trim()) return;
    this.perfil.set(false);
    this.historialAbierto.set(true);
    if (this.cargandoHistorial()) return;
    const v = ++this.reloj;
    this.cargandoHistorial.set(true);
    this.errorHistorial.set(false);
    try {
      const recientes = await api<Reciente[]>(this.ruta() + "/historial");
      if (v === this.reloj)
        this.datos.update((d) => ({
          ...d!,
          busquedas: { ...d!.busquedas, recientes },
        }));
    } catch {
      if (v === this.reloj) this.errorHistorial.set(true);
    } finally {
      if (v === this.reloj) this.cargandoHistorial.set(false);
    }
  }
  cerrarHistorial() {
    ++this.reloj;
    this.cargandoHistorial.set(false);
    this.historialAbierto.set(false);
    this.confirmarBorrado.set(false);
  }
  borrarHistorial() {
    this.cerrarHistorial();
    return this.modificar(
      "/busquedas",
      "DELETE",
      "Se borró el historial de búsquedas de " + this.nombre() + ".",
      () => this.actualizarBusquedas(),
    );
  }
  limpiar() {
    ++this.pagina;
    this.errorPagina.set(null);
    this.cargandoPagina.set(false);
    this.cerrarHistorial();
    this.resultadoElegido = false;
    clearTimeout(this.espera);
    this.controlador?.abort();
    this.consulta.set("");
    this.buscando.set(false);
    this.resultados.set(null);
    this.semantica.set(false);
    this.genero.set(
      this.seccion() === "Explorar" ? this.generoExplorar : "Todos",
    );
  }
  buscar(texto: string, semantica = false, confirmar = true) {
    if (this.cambiando()) return;
    this.limpiar();
    this.fila.set(null);
    this.consulta.set(texto);
    if (texto.trim()) this.genero.set("Todos");
    this.perfil.set(false);
    if (!texto.trim()) return;
    window.scrollTo(0, 0);
    void this.cargarGeneros();
    this.semantica.set(semantica);
    confirmar = confirmar && !!this.lector();
    this.buscando.set(true);
    const lector = this.lector();
    const control = (this.controlador = new AbortController());
    this.espera = window.setTimeout(
      async () => {
        try {
          // La vista previa se cancela al escribir de nuevo. Una consulta confirmada
          // conserva el lector original aunque el usuario abandone los resultados.
          const resultado = await api<Resultado>(
            confirmar ? "/yo/busquedas" : "/buscar",
            "POST",
            confirmar ? undefined : control.signal,
            { texto: texto.trim(), semantica },
          );
          if (!control.signal.aborted && lector === this.lector()) {
            this.recordar(resultado.tarjetas);
            this.resultados.set(resultado);
            this.semantica.set(resultado.semantica);
          }
          if (confirmar && lector === this.lector()) this.actualizarBusquedas();
        } catch (error) {
          if (!control.signal.aborted)
            this.resultados.set({
              libros: [],
              tarjetas: [],
              hayMas: false,
              semantica: false,
              aviso:
                error instanceof Error
                  ? error.message
                  : "No se pudo completar la búsqueda.",
            });
        } finally {
          if (!control.signal.aborted) this.buscando.set(false);
        }
      },
      confirmar ? 0 : 220,
    );
  }

  private async elegirResultado(resultado: Resultado, id: number) {
    const lector = this.lector();
    if(!lector) return;
    const ruta = "/yo/busquedas";
    const control = this.controlador;
    const actual = () => control === this.controlador && !control?.signal.aborted;
    this.resultadoElegido = true;
    try {
      if (resultado.idBusqueda) {
        await api(ruta + "/" + resultado.idBusqueda + "/libros/" + id, "PUT");
      } else {
        const guardado = await api<Resultado>(ruta, "POST", undefined, {
          texto: this.consulta().trim(),
          semantica: false,
          libro: id,
        });
        if (actual())
          this.resultados.update((r) => r ? { ...r, idBusqueda: guardado.idBusqueda } : r);
      }
      if (lector === this.lector()) this.actualizarBusquedas();
    } catch {
      if (actual()) {
        this.resultadoElegido = false;
        this.notificar("No pudimos guardar la búsqueda.");
      }
    }
  }

  async ver(id: number, fila?: PorPrestamo) {
    const resultado = this.resultados();
    if (
      !this.dialogo?.nativeElement.open &&
      !this.resultadoElegido &&
      resultado?.libros.includes(id)
    )
      void this.elegirResultado(resultado, id);
    const v = ++this.modificado;
    this.desdePrestamo.set(fila ?? null);
    this.motivos.set(null);
    this.afines.set([]);
    try {
      const libro = await api<Libro>("/libros/" + id);
      if (v !== this.modificado) return;
      this.ficha.set(libro);
      this.abrir();
      this.cargarAfines(id);
    } catch {
      if (v === this.modificado) this.notificar("No pudimos cargar la ficha.");
    }
  }
  private cargarMotivos(id: number) {
    const v = ++this.versionMotivos;
    api<Motivos>(this.ruta() + "/motivos/" + id)
      .then((m) => {
        if (v === this.versionMotivos && this.ficha()?.id === id)
          this.motivos.set(m);
      })
      .catch(() => {
        if (v === this.versionMotivos) this.motivos.set(null);
      });
  }
  private versionMotivos = 0;
  private async cargarAfines(id: number) {
    this.cargarMotivos(id);
    const v = this.modificado;
    try {
      const ids = (await api<number[]>("/libros/" + id + "/similares")).slice(
        0,
        6,
      );
      const libros = await this.obtenerTarjetas(ids);
      if (v !== this.modificado) return;
      this.recordar(libros);
      this.afines.set(ids);
    } catch {
      if (v === this.modificado) this.afines.set([]);
    }
  }
  ayuda() {
    this.ficha.set(null);
    this.abrir();
  }
  abrir() {
    this.perfil.set(false);
    const dialog = this.dialogo!.nativeElement;
    if (!dialog.open) dialog.showModal();
    dialog.scrollTop = 0;
  }
  cerrar() {
    ++this.modificado;
    this.dialogo?.nativeElement.close();
  }
  notificar(texto: string) {
    clearTimeout(this.notificacion);
    this.mensaje.set(texto);
    this.notificacion = window.setTimeout(() => this.mensaje.set(""), 3300);
  }
  private actualizarBusquedas() {
    this.datos.update((d) => ({
      ...d!,
      busquedas: {
        ...d!.busquedas,
        recientes: [],
        sugerencias: [],
        referencias: [],
        masBuscados: [],
      },
    }));
    this.programar(["buscar", "popular"]);
    if (this.historialAbierto()) {
      this.cerrarHistorial();
      void this.abrirHistorial();
    }
    if (this.ficha()) this.cargarMotivos(this.ficha()!.id);
  }
  private async modificar(
    ruta: string,
    metodo: string,
    mensaje: string,
    actualizar: () => void | Promise<void>,
  ) {
    if (this.ocupado()) return;
    this.ocupado.set(true);
    try {
      await api<void>(this.ruta() + ruta, metodo);
      await actualizar();
      this.notificar(mensaje);
    } catch (e) {
      this.notificar(
        e instanceof Error ? e.message : "No se guardaron los cambios.",
      );
    } finally {
      this.ocupado.set(false);
    }
  }
  private async leerReservas(){
    this.reservas.set(await api<{id:string,libro:number,titulo:string}[]>("/yo/reservas"));
  }
  requiereLector(){
    if(this.lector()) return false;
    if(!this.sesion()) location.href="/?acceso=lector";
    else this.notificar("Tu cuenta necesita una matrícula vinculada en Administración.");
    return true;
  }
  async reservar(id:number){
    if(this.requiereLector() || this.ocupado()) return;
    if(this.activo(id)){ this.cerrar();this.ir("Mis préstamos");return; }
    const actual=this.reservada(id);
    if(actual && !window.confirm("¿Cancelar la reserva de esta obra?")) return;
    this.ocupado.set(true);
    try{
      if(actual) await api("/yo/reservas/"+actual.id,"DELETE");
      else await api("/yo/reservas/"+id,"POST");
      await this.leerReservas();
      this.notificar(actual?"Reserva cancelada.":"Reserva registrada. Recoge el ejemplar en la biblioteca.");
    } catch(e){ this.notificar(e instanceof Error?e.message:"No se pudo actualizar la reserva."); }
    finally{this.ocupado.set(false);}
  }
  guardar(id: number) {
    if(this.requiereLector()) return;
    const esta = this.guardado(id);
    return this.modificar(
      "/guardados/" + id,
      esta ? "DELETE" : "PUT",
      esta ? "Eliminado de Mi lista." : "Guardado en Mi lista.",
      () => {
        this.datos.update((d) => ({
          ...d!,
          guardados: esta
            ? d!.guardados.filter((i) => i !== id)
            : [id, ...d!.guardados],
        }));
        if (this.seccion() === "Mi lista") {
          this.rejilla.update((ids) =>
            esta ? ids.filter((i) => i !== id) : [id, ...ids],
          );
          this.masRejilla.set(
            this.rejilla().length < this.datos()!.guardados.length,
          );
        }
      },
    );
  }
  @HostListener("window:pageshow", ["$event"])
  alVolver(evento: PageTransitionEvent) {
    if (evento.persisted) location.reload();
  }
  @HostListener("document:click", ["$event"])
  fuera(e: Event) {
    if (!(e.target as HTMLElement)?.closest(".perfil")) this.perfil.set(false);
    if (!(e.target as HTMLElement)?.closest(".buscar")) this.cerrarHistorial();
  }
  @HostListener("document:keydown", ["$event"])
  teclas(e: KeyboardEvent) {
    if (this.dialogo?.nativeElement.open) return;
    if (e.key === "Escape") {
      if (this.historialAbierto()) this.cerrarHistorial();
      else if (this.perfil()) this.perfil.set(false);
      else this.limpiar();
    }
    if (
      e.key === "/" &&
      !(e.target instanceof HTMLInputElement) &&
      !e.ctrlKey &&
      !e.metaKey
    ) {
      e.preventDefault();
      this.entrada?.nativeElement.focus();
    }
  }
}
