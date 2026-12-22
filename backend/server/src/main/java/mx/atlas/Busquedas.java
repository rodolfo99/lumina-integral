package mx.atlas;

import static org.springframework.http.HttpStatus.*;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Repository
class Busquedas {
  private static final int LIMITE = 10;

  record Reciente(
      long id, String texto, boolean semantica, Instant fecha, Integer libro, Integer referencia) {}

  record Buscado(int libro, long cantidad) {}

  record Panel(
      int limite,
      List<Reciente> recientes,
      List<Motor.Sugerencia> sugerencias,
      String metodo,
      List<Buscado> masBuscados) {}

  private final JdbcClient sql;
  private final Biblioteca biblioteca;
  private final Catalogo catalogo;

  Busquedas(JdbcClient sql, Biblioteca biblioteca, Catalogo catalogo) {
    this.catalogo = catalogo;
    this.sql = sql;
    this.biblioteca = biblioteca;
  }

  // Las búsquedas abiertas por tema solo participan en el ranking al elegir un resultado.
  static Integer objetivo(
      String texto, List<Integer> resultados, Integer elegido, List<Libro> libros) {
    if (elegido != null) {
      if (!resultados.contains(elegido)) throw new ResponseStatusException(BAD_REQUEST);
      return elegido;
    }
    if (resultados.size() == 1) return resultados.getFirst();
    var clave = Tfidf.limpio(texto);
    var exactos =
        libros.stream()
            .filter(l -> resultados.contains(l.id()) && Tfidf.limpio(l.titulo()).equals(clave))
            .map(Libro::id)
            .toList();
    return exactos.size() == 1 ? exactos.getFirst() : null;
  }

  // Serializa altas y borrados del mismo lector incluso si hay varias pestañas.
  private void bloquearLector(int lector) {
    sql.sql("SELECT id FROM lectores WHERE id=? AND visible FOR NO KEY UPDATE")
        .param(lector)
        .query(Integer.class)
        .optional()
        .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
  }

  @Transactional
  public long registrar(
      int lector, String texto, boolean semantica, List<Integer> resultados, Integer elegido) {
    // Un resultado de una página posterior se comprueba contra la misma consulta.
    var titulo = elegido == null ? catalogo.tituloExacto(texto, resultados, semantica) : elegido;
    if (titulo != null && !resultados.contains(titulo)) {
      if (semantica || !catalogo.coincide(texto, titulo))
        throw new ResponseStatusException(BAD_REQUEST);
      resultados = new ArrayList<>(resultados);
      resultados.add(titulo);
    }
    var ids = resultados.stream().map(Object::toString).collect(Collectors.joining(",", "{", "}"));
    bloquearLector(lector);
    long id =
        sql.sql(
                """
                INSERT INTO busquedas (lector,texto,semantica,resultados,libro)
                VALUES (?, ?, ?, CAST(? AS integer[]), ?) RETURNING id
                """)
            .param(lector)
            .param(texto)
            .param(semantica)
            .param(ids)
            .param(titulo)
            .query(Long.class)
            .single();
    // El recorte y el incremento son atómicos. No se conserva ningún dato
    // individual de la consulta que sale de las diez más recientes.
    sql.sql(
            """
            WITH anteriores AS (
              DELETE FROM busquedas WHERE id IN (
                SELECT id FROM busquedas WHERE lector=? ORDER BY id DESC OFFSET ?
              ) RETURNING libro
            )
            INSERT INTO busquedas_acumuladas(libro,cantidad)
            SELECT libro, count(*) FROM anteriores WHERE libro IS NOT NULL GROUP BY libro
            ON CONFLICT (libro) DO UPDATE
              SET cantidad=busquedas_acumuladas.cantidad + excluded.cantidad
            """)
        .params(lector, LIMITE)
        .update();
    return id;
  }

  @Transactional
  public void elegir(int lector, long busqueda, int libro) {
    // Un resultado abierto después de confirmar no crea una búsqueda adicional.
    int filas =
        sql.sql(
                """
                UPDATE busquedas b SET libro=coalesce(b.libro, ?)
                WHERE b.id=? AND b.lector=? AND ?=ANY(b.resultados)
                  AND EXISTS (SELECT FROM lectores l WHERE l.id=b.lector AND l.visible)
                """)
            .params(libro, busqueda, lector, libro)
            .update();
    if (filas == 0) {
      var texto =
          sql.sql(
                  """
                  SELECT texto FROM busquedas WHERE id=? AND lector=? AND NOT semantica
                    AND EXISTS (SELECT FROM lectores WHERE id=? AND visible) FOR UPDATE
                  """)
              .params(busqueda, lector, lector)
              .query(String.class)
              .optional();
      if (texto.isEmpty() || !catalogo.coincide(texto.get(), libro))
        throw new ResponseStatusException(NOT_FOUND);
      sql.sql(
              "UPDATE busquedas SET resultados=array_append(resultados,?),libro=coalesce(libro,?)"
                  + " WHERE id=? AND lector=? AND libro IS NULL")
          .params(libro, libro, busqueda, lector)
          .update();
    }
  }

  @Transactional
  public void borrar(int lector) {
    bloquearLector(lector);
    sql.sql("DELETE FROM busquedas WHERE lector=?").param(lector).update();
  }

  List<Integer> referencias(int lector) {
    return sql.sql(
            """
            SELECT referencia FROM (
              SELECT coalesce(libro,resultados[1]) AS referencia,id FROM busquedas
              WHERE lector=? ORDER BY id DESC LIMIT 10
            ) b WHERE referencia IN (SELECT id FROM libros) GROUP BY referencia ORDER BY max(id) DESC
            """)
        .param(lector)
        .query(Integer.class)
        .list();
  }

  List<Reciente> recientes(int lector) {
    return sql.sql(
            """
            SELECT id, texto, semantica, fecha, libro, coalesce(libro, resultados[1]) AS referencia
            FROM busquedas WHERE lector=? ORDER BY id DESC LIMIT ?
            """)
        .params(lector, LIMITE)
        .query(Reciente.class)
        .list();
  }

  List<Buscado> masBuscados() {
    return sql.sql(
            """
            SELECT libro, cantidad FROM totales_busquedas ORDER BY cantidad DESC, libro LIMIT 10
            """)
        .query(Buscado.class)
        .list();
  }

  static Set<Integer> referencias(List<Reciente> recientes) {
    var ids = new TreeSet<Integer>();
    for (var b : recientes) if (b.referencia() != null) ids.add(b.referencia());
    return ids;
  }

  Panel panel(int lector, List<Libro> libros, Set<Integer> prestados, Ollama.Estado estado) {
    var historial = recientes(lector);
    var origenes = referencias(historial);
    var perfil =
        Motor.personal(
            libros,
            origenes,
            estado.listo() ? biblioteca.similitudesPerfil(origenes, estado.modelo()) : Map.of());
    var sugerencias =
        perfil.paraTi().stream().filter(x -> !prestados.contains(x.libro())).limit(12).toList();
    return new Panel(LIMITE, historial, sugerencias, perfil.metodo(), masBuscados());
  }
}
