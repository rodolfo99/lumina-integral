package mx.atlas;

import static org.springframework.http.HttpStatus.*;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.*;
import java.util.function.Function;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

@Repository
class Catalogo {
  static final int PAGINA = 24;
  private final JdbcClient sql;

  Catalogo(JdbcClient sql) {
    this.sql = sql;
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  record Tarjeta(int id, String titulo, String autor, String genero, String portada) {}

  private static final String TARJETA =
      "SELECT id,titulo,autor,genero,portada FROM lumina_fichas ";
  static final String FICHA =
      "SELECT id,titulo,autor,genero,anio,paginas,temas,resumen,portada,obra,disponibles FROM lumina_fichas ";

  record Pagina<T>(List<T> items, boolean hayMas) {
    static <T> Pagina<T> de(List<T> datos, int cantidad) {
      return new Pagina<>(
          List.copyOf(datos.subList(0, Math.min(cantidad, datos.size()))), datos.size() > cantidad);
    }
  }

  record Grupo<T>(List<T> items, List<Tarjeta> libros, boolean hayMas) {}

  static int desde(int valor) {
    if (valor < 0) throw new ResponseStatusException(BAD_REQUEST);
    return valor;
  }

  List<Tarjeta> tarjetas(Collection<Integer> ids) {
    if (ids.isEmpty()) return List.of();
    return sql.sql(TARJETA + "WHERE id IN (:ids)")
        .param("ids", new LinkedHashSet<>(ids))
        .query(Tarjeta.class)
        .list();
  }

  <T> Grupo<T> grupo(Pagina<T> pagina, Function<T, Integer> libro) {
    return new Grupo<>(
        pagina.items(), tarjetas(pagina.items().stream().map(libro).toList()), pagina.hayMas());
  }

  void comprobarLibro(int id) {
    if (!sql.sql("SELECT EXISTS(SELECT FROM libros WHERE id=?)")
        .param(id)
        .query(Boolean.class)
        .single()) throw new ResponseStatusException(NOT_FOUND);
  }

  Libro ficha(int id) {
    return sql.sql(FICHA + "WHERE id=?")
        .param(id)
        .query(Libro.class)
        .optional()
        .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
  }

  List<Libro> destacados() {
    return sql.sql(FICHA + "ORDER BY (id<=3) DESC, id LIMIT 3").query(Libro.class).list();
  }

  List<String> generos() {
    return sql.sql("SELECT DISTINCT genero FROM libros ORDER BY genero").query(String.class).list();
  }

  Pagina<Tarjeta> explorar(String genero, int desde) {
    var q =
        sql.sql(
                TARJETA
                    + (genero == null ? "" : "WHERE genero=:genero ")
                    + "ORDER BY id LIMIT :n OFFSET :desde")
            .param("n", PAGINA + 1)
            .param("desde", desde(desde));
    if (genero != null) q = q.param("genero", genero);
    return Pagina.de(q.query(Tarjeta.class).list(), PAGINA);
  }

  // Todas las palabras deben estar presentes. Los parámetros solo contienen
  // letras y números normalizados, nunca fragmentos SQL proporcionados por el lector.
  private JdbcClient.StatementSpec coincidencias(
      String texto, String genero, Integer id, int desde, int n) {
    String clave = Tfidf.limpio(texto);
    var terminos = new LinkedHashSet<>(List.of(clave.split(" ")));
    StringBuilder sentencia = new StringBuilder("SELECT id FROM texto_catalogo WHERE true");
    var params = new HashMap<String, Object>();
    for (String termino : terminos) {
      String nombre = "t" + params.size();
      sentencia.append(" AND contenido LIKE :").append(nombre);
      params.put(nombre, "%" + termino + "%");
    }
    if (genero != null) {
      sentencia.append(" AND genero=:genero");
      params.put("genero", genero);
    }
    if (id != null) {
      sentencia.append(" AND id=:id");
      params.put("id", id);
    }
    sentencia.append(" ORDER BY (titulo LIKE :frase) DESC,id LIMIT :n OFFSET :desde");
    return sql.sql(sentencia.toString())
        .params(params)
        .param("frase", "%" + clave + "%")
        .param("n", n)
        .param("desde", desde(desde));
  }

  Pagina<Integer> buscar(String texto, String genero, int desde) {
    if (Tfidf.limpio(texto).isEmpty()) return new Pagina<>(List.of(), false);
    var datos = coincidencias(texto, genero, null, desde, PAGINA + 1).query(Integer.class).list();
    return Pagina.de(datos, PAGINA);
  }

  boolean coincide(String texto, int id) {
    return !Tfidf.limpio(texto).isEmpty()
        && !coincidencias(texto, null, id, 0, 1).query(Integer.class).list().isEmpty();
  }

  Integer tituloExacto(String texto, List<Integer> resultados, boolean semantica) {
    if (resultados.isEmpty()) return null;
    if (resultados.size() == 1) return resultados.getFirst();
    var q =
        sql.sql(
                "SELECT id FROM texto_catalogo WHERE titulo=:titulo "
                    + (semantica ? "AND id IN (:ids) " : "")
                    + "LIMIT 2")
            .param("titulo", Tfidf.limpio(texto));
    if (semantica) q = q.param("ids", resultados);
    var ids = q.query(Integer.class).list();
    return ids.size() == 1 ? ids.getFirst() : null;
  }
}
