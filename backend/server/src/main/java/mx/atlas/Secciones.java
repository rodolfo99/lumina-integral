package mx.atlas;

import static mx.atlas.Catalogo.*;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/lumina")
class Secciones {
  private final Biblioteca biblioteca;
  private final Catalogo catalogo;
  private final Busquedas busquedas;
  private final Ollama ollama;
  private final Recomendaciones motor;

  Secciones(
      Biblioteca biblioteca,
      Catalogo catalogo,
      Busquedas busquedas,
      Ollama ollama,
      Recomendaciones motor) {
    this.biblioteca = biblioteca;
    this.catalogo = catalogo;
    this.busquedas = busquedas;
    this.ollama = ollama;
    this.motor = motor;
  }

  record Inicio(
      List<Biblioteca.Lector> lectores,
      List<Libro> libros,
      List<Biblioteca.Activo> activos,
      Biblioteca.Cuenta cuenta,
      List<Integer> guardados,
      Ollama.Estado estado) {}

  @GetMapping("/yo/inicio")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  Inicio inicio(@RequestAttribute("lector") int id) {
    var lectores = biblioteca.lectores(id);
    if (lectores.stream().noneMatch(l -> l.id() == id))
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    var activos = biblioteca.activos(id);
    return new Inicio(
        lectores,
        catalogo.destacados(),
        activos,
        biblioteca.cuenta(id),
        biblioteca.guardados(id),
        ollama.estado());
  }

  record Movimientos(List<Biblioteca.Activo> activos, Biblioteca.Cuenta cuenta) {}

  @GetMapping("/yo/movimientos")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  Movimientos movimientos(@RequestAttribute("lector") int id) {
    biblioteca.comprobarLector(id);
    var activos = biblioteca.activos(id);
    return new Movimientos(activos, biblioteca.cuenta(id));
  }

  @GetMapping("/libros")
  Pagina<Tarjeta> explorar(
      @RequestParam(required = false) String genero, @RequestParam(defaultValue = "0") int desde) {
    return catalogo.explorar(genero, desde);
  }

  @GetMapping("/generos")
  List<String> generos() {
    return catalogo.generos();
  }

  @GetMapping("/libros/{id}")
  Libro ficha(@PathVariable int id) {
    return catalogo.ficha(id);
  }

  @GetMapping("/tarjetas")
  List<Tarjeta> tarjetas(@RequestParam List<Integer> ids) {
    if (ids.size() > PAGINA) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    return catalogo.tarjetas(ids);
  }

  @GetMapping("/yo/prestamos")
  Grupo<Biblioteca.Prestamo> historialPrestamos(
      @RequestAttribute("lector") int id,
      @RequestParam(defaultValue = "0") int desde,
      @RequestParam(defaultValue = "false") boolean activos) {
    biblioteca.comprobarLector(id);
    return catalogo.grupo(biblioteca.historial(id, desde, activos), Biblioteca.Prestamo::libro);
  }

  @GetMapping("/yo/historial")
  List<Busquedas.Reciente> historial(@RequestAttribute("lector") int id) {
    biblioteca.comprobarLector(id);
    return busquedas.recientes(id);
  }

  record Afinidades(
      List<Motor.Sugerencia> items,
      List<Tarjeta> libros,
      boolean hayMas,
      String metodo,
      List<Integer> referencias) {}

  private Afinidades afinidades(Recomendaciones.Seleccion seleccion, List<Integer> referencias) {
    var pagina = seleccion.pagina();
    var ids = new ArrayList<>(referencias);
    pagina.items().forEach(item -> ids.add(item.libro()));
    return new Afinidades(
        pagina.items(),
        catalogo.tarjetas(ids),
        referencias.isEmpty() && pagina.hayMas(),
        seleccion.metodo(),
        referencias);
  }

  @GetMapping("/yo/para-ti/pagina")
  Afinidades paraTi(@RequestAttribute("lector") int id, @RequestParam(defaultValue = "0") int desde) {
    biblioteca.comprobarLector(id);
    return afinidades(motor.perfil(motor.contexto(id), null, desde, null), List.of());
  }

  @GetMapping("/yo/comunidad")
  Grupo<Motor.Comunitaria> comunidad(
      @RequestAttribute("lector") int id, @RequestParam(defaultValue = "0") int desde) {
    biblioteca.comprobarLector(id);
    return catalogo.grupo(motor.comunidad(id, desde, null), Motor.Comunitaria::libro);
  }

  @GetMapping("/populares")
  Grupo<Motor.Popular> populares() {
    return catalogo.grupo(new Pagina<>(motor.populares(), false), Motor.Popular::libro);
  }

  @GetMapping("/yo/por-busquedas")
  Afinidades porBusquedas(@RequestAttribute("lector") int id) {
    biblioteca.comprobarLector(id);
    var referencias = busquedas.referencias(id);
    var perfil = motor.perfil(motor.contexto(id), referencias, 0, null);
    return afinidades(perfil, referencias);
  }

  @GetMapping("/mas-buscados")
  Grupo<Busquedas.Buscado> masBuscados() {
    return catalogo.grupo(new Pagina<>(motor.buscados(), false), Busquedas.Buscado::libro);
  }

  record PorPrestamo(
      List<Motor.PorPrestamo> filas, long total, Long cursor, List<Tarjeta> libros) {}

  @GetMapping("/yo/por-prestamo")
  PorPrestamo porPrestamo(
      @RequestAttribute("lector") int id,
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "2") int limite) {
    biblioteca.comprobarLector(id);
    var pagina = motor.lote(id, cursor, limite);
    var ids = new LinkedHashSet<Integer>();
    for (var fila : pagina.filas()) {
      ids.add(fila.origen());
      fila.sugerencias().forEach(s -> ids.add(s.libro()));
    }
    return new PorPrestamo(pagina.filas(), pagina.total(), pagina.cursor(), catalogo.tarjetas(ids));
  }

  // Una ficha puede abrirse antes de que sus carruseles sean visibles.
  record Motivos(
      Motor.Sugerencia propia,
      Motor.Comunitaria comunidad,
      Motor.Popular popular,
      int puesto,
      Motor.Sugerencia busqueda,
      Busquedas.Buscado buscado,
      int ranking,
      String metodo,
      String metodoBusqueda) {}

  @GetMapping("/yo/motivos/{libro}")
  Motivos motivos(@RequestAttribute("lector") int id, @PathVariable int libro) {
    biblioteca.comprobar(id, libro);
    var c = motor.contexto(id);
    var personal = motor.perfil(c, null, 0, libro);
    var comunidad = motor.comunidad(id, 0, libro);
    var perfil = motor.perfil(c, busquedas.referencias(id), 0, null);
    var populares = motor.populares();
    var buscados = motor.buscados();
    var popular = populares.stream().filter(l -> l.libro() == libro).findFirst().orElse(null);
    var buscado = buscados.stream().filter(l -> l.libro() == libro).findFirst().orElse(null);
    return new Motivos(
        personal.pagina().items().stream().findFirst().orElse(null),
        comunidad.items().stream().findFirst().orElse(null),
        popular,
        populares.indexOf(popular) + 1,
        perfil.pagina().items().stream().filter(l -> l.libro() == libro).findFirst().orElse(null),
        buscado,
        buscados.indexOf(buscado) + 1,
        personal.metodo(),
        perfil.metodo());
  }
}
