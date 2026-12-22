package mx.atlas;

import java.util.*;
import org.springframework.http.*;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/lumina")
class Api {
  private final Biblioteca biblioteca;
  private final Ollama ollama;

  private final Busquedas busquedas;

  private final Catalogo catalogo;
  private final Recomendaciones recomendaciones;

  Api(
      Biblioteca biblioteca,
      Ollama ollama,
      Busquedas busquedas,
      Catalogo catalogo,
      Recomendaciones recomendaciones) {
    this.catalogo = catalogo;
    this.recomendaciones = recomendaciones;
    this.busquedas = busquedas;
    this.biblioteca = biblioteca;
    this.ollama = ollama;
  }

  record Busqueda(
      List<Integer> libros,
      boolean semantica,
      String aviso,
      List<Catalogo.Tarjeta> tarjetas,
      boolean hayMas) {}

  @GetMapping("/estado")
  Ollama.Estado estado() {
    return ollama.estado();
  }

  @GetMapping("/libros/{id}/similares")
  List<Integer> similares(@PathVariable int id) {
    catalogo.comprobarLibro(id);
    return recomendaciones.similares(recomendaciones.contexto(0), id).stream()
        .map(Motor.Sugerencia::libro)
        .toList();
  }

  record Consulta(String texto, boolean semantica, Integer libro, int desde, String genero) {}

  record Confirmada(
      long idBusqueda,
      List<Integer> libros,
      boolean semantica,
      String aviso,
      List<Catalogo.Tarjeta> tarjetas,
      boolean hayMas) {}

  private String validar(String texto) {
    if (texto == null || texto.length() > 200 || Tfidf.limpio(texto).isEmpty())
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escribe un título, autor o tema.");
    return texto.strip().replaceAll("\\s+", " ");
  }

  // La vista previa, incluso al escribir con pausas, no guarda movimientos.
  @PostMapping("/buscar")
  Busqueda vistaPrevia(@RequestBody Consulta consulta) {
    return buscarPagina(
        validar(consulta.texto()), consulta.semantica(), consulta.desde(), consulta.genero());
  }

  @PostMapping("/yo/busquedas")
  @ResponseStatus(HttpStatus.CREATED)
  Confirmada confirmar(@RequestAttribute("lector") int lector, @RequestBody Consulta consulta) {
    biblioteca.comprobarLector(lector);
    var texto = validar(consulta.texto());
    var resultado = buscarPagina(texto, consulta.semantica(), 0, null);
    var id =
        busquedas.registrar(
            lector, texto, resultado.semantica(), resultado.libros(), consulta.libro());
    return new Confirmada(
        id,
        resultado.libros(),
        resultado.semantica(),
        resultado.aviso(),
        resultado.tarjetas(),
        resultado.hayMas());
  }

  @PutMapping("/yo/busquedas/{id}/libros/{libro}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void elegir(@RequestAttribute("lector") int lector, @PathVariable long id, @PathVariable int libro) {
    busquedas.elegir(lector, id, libro);
  }

  @DeleteMapping("/yo/busquedas")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void borrarBusquedas(@RequestAttribute("lector") int lector) {
    busquedas.borrar(lector);
  }

  @GetMapping("/buscar")
  Busqueda buscar(
      @RequestParam String q,
      @RequestParam(defaultValue = "false") boolean semantica,
      @RequestParam(defaultValue = "0") int desde,
      @RequestParam(required = false) String genero) {
    return buscarPagina(validar(q), semantica, desde, genero);
  }

  private Busqueda buscarPagina(String q, boolean semantica, int desde, String genero) {
    String aviso = "";
    if (semantica) {
      try {
        var ids = ollama.buscar(q);
        return new Busqueda(ids, true, "", catalogo.tarjetas(ids), false);
      } catch (org.springframework.web.client.RestClientException | IllegalStateException ex) {
        aviso = "La búsqueda semántica no está disponible. Mostramos coincidencias de texto.";
      }
    }
    var pagina = catalogo.buscar(q, genero, desde);
    return new Busqueda(
        pagina.items(), false, aviso, catalogo.tarjetas(pagina.items()), pagina.hayMas());
  }

  @PutMapping("/yo/guardados/{libro}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void guardar(@RequestAttribute("lector") int lector, @PathVariable int libro) {
    biblioteca.guardar(lector, libro, true);
  }

  @DeleteMapping("/yo/guardados/{libro}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void quitar(@RequestAttribute("lector") int lector, @PathVariable int libro) {
    biblioteca.guardar(lector, libro, false);
  }

  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<Map<String, String>> error(ResponseStatusException e) {
    String mensaje =
        e.getReason() == null ? "No se encontró el recurso solicitado." : e.getReason();
    return ResponseEntity.status(e.getStatusCode()).body(Map.of("mensaje", mensaje));
  }
}
