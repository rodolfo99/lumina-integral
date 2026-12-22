package mx.atlas;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;

class MotorTest {
  private final List<Libro> libros =
      List.of(
          libro(1, "Python"),
          libro(2, "Aprendizaje automático"),
          libro(3, "Python y aprendizaje"),
          libro(4, "Java"),
          libro(5, "Historia"));

  private static Libro libro(int id, String titulo) {
    return new Libro(id, titulo, "", "", 2024, 120, "", "", null, null, 1);
  }

  @Test
  void personalExcluyePrestadosYDesempataPorId() {
    var perfil = Motor.personal(libros, Set.of(1, 2), Map.of(1, 0.98, 3, 0.85, 4, 0.85, 5, 0.12));
    assertEquals("embeddings", perfil.metodo());
    assertEquals(List.of(3, 4, 5), perfil.paraTi().stream().map(Motor.Sugerencia::libro).toList());
    assertEquals(0.85, perfil.paraTi().getFirst().puntaje());
  }

  @Test
  void personalIndependienteDeVotosYPopularidad() {
    var perfil = Motor.personal(libros, Set.of(1, 2), Map.of());
    var a = new Motor.Panel(perfil, List.of(), List.of(), List.of());
    var b =
        new Motor.Panel(
            perfil,
            List.of(new Motor.Comunitaria(4, 100, 85.3)),
            List.of(new Motor.Popular(5, 1234)),
            List.of(new Motor.PorPrestamo(7, 2, Instant.EPOCH, List.of())));
    assertEquals(a.paraTi(), b.paraTi());
    assertEquals(List.of(3), b.paraTi().stream().map(Motor.Sugerencia::libro).toList());
    assertEquals(2, b.titulos());
  }

  @Test
  void centroDeDosVectoresOrtogonales() {
    var libros =
        List.of(libro(1, "Bosque"), libro(2, "Costa"), libro(3, "Bosque Costa"), libro(4, "Costa"));
    var valores = new Tfidf(libros).similitudesPerfil(Set.of(1, 2));
    assertEquals(1 / Math.sqrt(2), valores.get(4), 1e-9);
    assertTrue(valores.get(3) > valores.get(4));
  }

  @Test
  void incompletoUsaSoloTexto() {
    var p = Motor.personal(libros, Set.of(1), Map.of(5, 1.0));
    assertEquals("tfidf", p.metodo());
    assertEquals(List.of(3), p.paraTi().stream().map(Motor.Sugerencia::libro).toList());
  }

  @Test
  void sinHistorialSoloHayTopGlobal() {
    var p =
        new Motor.Panel(
            Motor.personal(libros, Set.of(), Map.of()),
            List.of(),
            List.of(new Motor.Popular(5, 7)),
            List.of());
    assertTrue(p.paraTi().isEmpty());
    assertTrue(p.comunidad().isEmpty());
    assertEquals(7, p.populares().getFirst().prestamos());
    assertEquals("sin_historial", p.metodo());
  }

  @Test
  void unTituloDevueltoYRepetidoCuentaUnaVez() {
    var hoy = Instant.now();
    var historial =
        Motor.historial(
            List.of(
                new Biblioteca.Prestamo(1, 1, hoy, hoy),
                new Biblioteca.Prestamo(2, 1, hoy, null),
                new Biblioteca.Prestamo(3, 2, hoy, hoy)));
    assertEquals(Set.of(1, 2), historial);
  }

  @Test
  void busquedaSinAcentos() {
    assertEquals(List.of(2), Tfidf.buscar(libros, "  AUTOMATICO aprendizaje "));
  }

  @Test
  void laFichaNoSeRecomiendaASiMisma() {
    var ids = Motor.similares(libros, 1, Map.of(1, 1.0, 3, 0.7));
    assertEquals(List.of(3), ids);
  }

  @Test
  void porPrestamoExcluyeTodoElHistorialAntesDeOrdenar() {
    var vistos = Set.of(1, 2);
    var excluir = new HashSet<>(vistos);
    excluir.add(3);
    var valores = Map.of(1, 0.99, 2, 0.98, 3, 0.97, 4, 0.40, 5, 0.80);
    var fila = Motor.porContenido(libros, new Tfidf(libros), 1, valores, excluir);
    assertEquals(List.of(5, 4), fila.stream().map(Motor.Sugerencia::libro).toList());
    assertEquals(0.65 * 0.80, fila.getFirst().puntaje(), 1e-9);
  }

  @Test
  void cadaPrestamoUsaSuPropioContenidoInclusoSinOllama() {
    var catalogo =
        List.of(
            libro(1, "Bosque"),
            libro(2, "Java"),
            libro(3, "Bosque verde"),
            libro(4, "Java avanzado"));
    var texto = new Tfidf(catalogo);
    var excluir = Set.of(1, 2);
    var primera = Motor.porContenido(catalogo, texto, 1, Map.of(), excluir);
    var segunda = Motor.porContenido(catalogo, texto, 2, Map.of(), excluir);
    assertEquals(List.of(3), primera.stream().map(Motor.Sugerencia::libro).toList());
    assertEquals(List.of(4), segunda.stream().map(Motor.Sugerencia::libro).toList());
  }

  @Test
  void unaFilaPorMovimientoInclusoSiSeRepiteElTitulo() {
    var hoy = Instant.now();
    var antes = hoy.minusSeconds(86400);
    var historial =
        List.of(
            new Biblioteca.Prestamo(10, 1, hoy, null),
            new Biblioteca.Prestamo(9, 2, antes, hoy),
            new Biblioteca.Prestamo(8, 1, antes, hoy));
    var filas = Motor.porPrestamo(libros, historial, Motor.historial(historial), Map.of());
    assertEquals(List.of(10L, 9L, 8L), filas.stream().map(Motor.PorPrestamo::prestamo).toList());
    assertEquals(List.of(1, 2, 1), filas.stream().map(Motor.PorPrestamo::origen).toList());
    assertEquals(filas.get(0).sugerencias(), filas.get(2).sugerencias());
    assertEquals(antes, filas.getLast().inicio());
  }

  @Test
  void noGeneraFilasVacias() {
    var p = new Biblioteca.Prestamo(123, 5, Instant.EPOCH, null);
    assertTrue(Motor.porPrestamo(libros, List.of(p), Set.of(5), Map.of()).isEmpty());
    assertTrue(Motor.porPrestamo(libros, List.of(), Set.of(), Map.of()).isEmpty());
  }

  @Test
  void busquedaAmbiguaNoSumaImpresionesComoBusquedasDeLibros() {
    assertNull(Busquedas.objetivo("aprendizaje", List.of(2, 3), null, libros));
    assertNull(Busquedas.objetivo("sin resultados", List.of(), null, libros));
    assertEquals(3, Busquedas.objetivo("aprendizaje", List.of(2, 3), 3, libros));
  }

  @Test
  void busquedaPorTituloExactoIgnoraAcentosYMayusculas() {
    assertEquals(2, Busquedas.objetivo("APRENDIZAJE  automatico", List.of(1, 2, 3), null, libros));
    assertEquals(4, Busquedas.objetivo("jav", List.of(4), null, libros));
  }

  @Test
  void noSeAdmiteUnTituloQueNoEstabaEnLosResultados() {
    assertThrows(
        org.springframework.web.server.ResponseStatusException.class,
        () -> Busquedas.objetivo("aprendizaje", List.of(2, 3), 4, libros));
  }

  @Test
  void unMismoTituloNoSeDuplicaEnElPerfilDeBusquedas() {
    var recientes =
        List.of(
            new Busquedas.Reciente(14L, "Java", false, Instant.EPOCH, 4, 4),
            new Busquedas.Reciente(13L, "jav", false, Instant.EPOCH, 4, 4),
            new Busquedas.Reciente(12L, "aprendizaje", true, Instant.EPOCH, null, 2),
            new Busquedas.Reciente(11L, "desconocido", false, Instant.EPOCH, null, null));
    assertEquals(Set.of(2, 4), Busquedas.referencias(recientes));
  }
}
