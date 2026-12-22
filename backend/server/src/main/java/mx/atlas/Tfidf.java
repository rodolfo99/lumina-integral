package mx.atlas;

import java.text.Normalizer;
import java.util.*;

// Frecuencia directa e IDF suavizado. Cada mapa contiene solo los términos presentes.
final class Tfidf {
  private static final Set<String> VACIAS =
      Set.of(
          ("un una unos unas en con como de del la las el los que y por lo se es son o su a al"
                  + " entre sus para tras desde le cada donde ha sobre mas sin hasta quien vez muy"
                  + " hay")
              .split(" "));
  private final Map<Integer, Map<String, Double>> vectores = new HashMap<>();

  static String limpio(String s) {
    String base = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
    return base.replaceAll("\\p{M}+", "").replaceAll("[^a-z0-9]+", " ").strip();
  }

  Tfidf(List<Libro> libros) {
    Map<String, Integer> df = new HashMap<>();
    for (Libro l : libros) {
      var tf = new HashMap<String, Double>();
      for (String t : limpio(l.contenido()).split(" ")) {
        if (!VACIAS.contains(t) && t.length() > 1) tf.merge(t, 1.0, Double::sum);
      }
      tf.keySet().forEach(t -> df.merge(t, 1, Integer::sum));
      vectores.put(l.id(), tf);
    }
    for (var v : vectores.values()) {
      v.replaceAll((t, f) -> f * (1 + Math.log((1.0 + libros.size()) / (1 + df.get(t)))));
      double norma = Math.sqrt(v.values().stream().mapToDouble(x -> x * x).sum());
      if (norma > 0) v.replaceAll((t, w) -> w / norma);
    }
  }

  double coseno(int a, int b) {
    return producto(vectores.get(a), vectores.get(b));
  }

  // Normalizar la suma da la misma dirección que normalizar el promedio.
  Map<Integer, Double> similitudesPerfil(Set<Integer> mios) {
    var centro = new HashMap<String, Double>();
    for (int id : mios) {
      vectores.get(id).forEach((t, peso) -> centro.merge(t, peso, Double::sum));
    }
    double norma = Math.sqrt(producto(centro, centro));
    if (norma == 0) return Map.of();
    centro.replaceAll((t, peso) -> peso / norma);
    var resultado = new HashMap<Integer, Double>();
    vectores.forEach(
        (id, v) -> {
          if (!mios.contains(id)) resultado.put(id, producto(v, centro));
        });
    return resultado;
  }

  private static double producto(Map<String, Double> vector, Map<String, Double> otro) {
    return vector.entrySet().stream()
        .mapToDouble(p -> p.getValue() * otro.getOrDefault(p.getKey(), 0.0))
        .sum();
  }

  static List<Integer> buscar(List<Libro> libros, String consulta) {
    String q = limpio(consulta);
    if (q.isBlank()) return List.of();
    String[] palabras = q.split(" ");
    return libros.stream()
        .filter(
            l -> {
              var datos = limpio(l.contenido() + " " + l.autor());
              return Arrays.stream(palabras).allMatch(datos::contains);
            })
        .sorted(
            Comparator.comparingInt(
                l -> limpio(l.titulo()).contains(q) ? 0 : limpio(l.autor()).contains(q) ? 1 : 2))
        .map(Libro::id)
        .toList();
  }
}
