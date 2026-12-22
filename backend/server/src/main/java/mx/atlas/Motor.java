package mx.atlas;

import java.time.Instant;
import java.util.*;

// Las filas se ordenan de forma independiente. Una similitud no representa una probabilidad.
final class Motor {
  record Sugerencia(int libro, double puntaje) {}

  record Comunitaria(int libro, long vecinos, double votos) {}

  record Popular(int libro, long prestamos) {}

  record PorPrestamo(long prestamo, int origen, Instant inicio, List<Sugerencia> sugerencias) {}

  record Perfil(List<Sugerencia> paraTi, String metodo, int titulos) {}

  record Panel(
      List<Sugerencia> paraTi,
      String metodo,
      int titulos,
      List<Comunitaria> comunidad,
      List<Popular> populares,
      List<PorPrestamo> porPrestamo) {
    Panel(
        Perfil perfil,
        List<Comunitaria> comunidad,
        List<Popular> populares,
        List<PorPrestamo> porPrestamo) {
      this(perfil.paraTi(), perfil.metodo(), perfil.titulos(), comunidad, populares, porPrestamo);
    }
  }

  static Set<Integer> historial(List<Biblioteca.Prestamo> prestamos) {
    var titulos = new TreeSet<Integer>();
    for (var p : prestamos) titulos.add(p.libro());
    return titulos;
  }

  // Esta función desconoce los votos de vecinos y la popularidad del catálogo.
  static Perfil personal(List<Libro> libros, Set<Integer> mios, Map<Integer, Double> semantica) {
    if (mios.isEmpty()) return new Perfil(List.of(), "sin_historial", 0);
    boolean completo =
        !semantica.isEmpty()
            && libros.stream()
                .filter(l -> !mios.contains(l.id()))
                .allMatch(l -> Double.isFinite(semantica.getOrDefault(l.id(), Double.NaN)));
    var cosenos = completo ? semantica : new Tfidf(libros).similitudesPerfil(mios);
    var candidatos =
        libros.stream()
            .filter(l -> !mios.contains(l.id()))
            .map(l -> new Sugerencia(l.id(), Math.min(1.0, cosenos.getOrDefault(l.id(), 0.0))))
            .filter(s -> s.puntaje() > 0)
            .sorted(
                Comparator.comparingDouble(Sugerencia::puntaje)
                    .reversed()
                    .thenComparingInt(Sugerencia::libro))
            .toList();
    return new Perfil(candidatos, completo ? "embeddings" : "tfidf", mios.size());
  }

  // La ficha compara dos libros sin usar el historial del lector.
  static List<Integer> similares(List<Libro> libros, int origen, Map<Integer, Double> semantica) {
    return porContenido(libros, new Tfidf(libros), origen, semantica, Set.of()).stream()
        .map(Sugerencia::libro)
        .toList();
  }

  // Una fila por movimiento, del más reciente al más antiguo. Para las renovaciones
  // del mismo título reutilizamos las afinidades sin perder la fecha de cada préstamo.
  static List<PorPrestamo> porPrestamo(
      List<Libro> libros,
      List<Biblioteca.Prestamo> prestamos,
      Set<Integer> mios,
      Map<Integer, Map<Integer, Double>> semantica) {
    if (prestamos.isEmpty()) return List.of();
    var texto = new Tfidf(libros);
    var cache = new HashMap<Integer, List<Sugerencia>>();
    var filas = new ArrayList<PorPrestamo>();
    for (var p : prestamos) {
      var sugerencias =
          cache.computeIfAbsent(
              p.libro(),
              id -> porContenido(libros, texto, id, semantica.getOrDefault(id, Map.of()), mios));
      if (!sugerencias.isEmpty())
        filas.add(new PorPrestamo(p.id(), p.libro(), p.inicio(), sugerencias));
    }
    return filas;
  }

  // Cada fila "Porque viste" parte del contenido de un solo libro prestado.
  static List<Sugerencia> porContenido(
      List<Libro> libros,
      Tfidf texto,
      int origen,
      Map<Integer, Double> semantica,
      Set<Integer> excluir) {
    return libros.stream()
        .filter(l -> l.id() != origen && !excluir.contains(l.id()))
        .map(
            l -> {
              double palabras = texto.coseno(origen, l.id());
              Double vector = semantica.get(l.id());
              double afinidad =
                  vector == null || !Double.isFinite(vector)
                      ? palabras
                      : 0.35 * palabras + 0.65 * Math.clamp(vector, 0.0, 1.0);
              return new Sugerencia(l.id(), afinidad);
            })
        .filter(s -> s.puntaje() > 0)
        .sorted(
            Comparator.comparingDouble(Sugerencia::puntaje)
                .reversed()
                .thenComparingInt(Sugerencia::libro))
        .limit(12)
        .toList();
  }
}
