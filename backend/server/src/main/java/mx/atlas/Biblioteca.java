package mx.atlas;

import static org.springframework.http.HttpStatus.NOT_FOUND;

import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

@Repository
class Biblioteca {
  private final JdbcClient sql;

  Biblioteca(JdbcClient sql) {
    this.sql = sql;
  }

  record Lector(int id, String nombre) {}

  record Prestamo(long id, int libro, Instant inicio, Instant devolucion) {}

  List<Libro> libros() {
    return sql.sql(Catalogo.FICHA + "ORDER BY id").query(Libro.class).list();
  }

  List<Lector> lectores(int id) {
    if (id==0) return List.of(new Lector(0,"Visitante"));
    return sql.sql("SELECT id,nombre FROM lectores WHERE visible AND id=?")
        .param(id).query(Lector.class).list();
  }

  void comprobarLector(int lector) {
    if (lector==0) return;
    boolean visible =
        sql.sql("SELECT EXISTS (SELECT FROM lectores WHERE visible AND id=?)")
            .param(lector)
            .query(Boolean.class)
            .single();
    if (!visible) throw new ResponseStatusException(NOT_FOUND);
  }

  void comprobar(int lector, int libro) {
    if (!sql.sql(
            """
            SELECT (?=0 OR EXISTS(SELECT FROM lectores WHERE visible AND id=?))
               AND EXISTS(SELECT FROM libros WHERE id=?)
            """)
        .params(lector, lector, libro)
        .query(Boolean.class)
        .single()) throw new ResponseStatusException(NOT_FOUND);
  }

  record Activo(long id, int libro) {}

  List<Activo> activos(int lector) {
    return sql.sql(
            "SELECT id,libro FROM prestamos WHERE lector=? AND devolucion IS NULL"
                + " ORDER BY inicio DESC,id DESC")
        .param(lector)
        .query(Activo.class)
        .list();
  }

  record Cuenta(long movimientos, int titulos) {}

  Cuenta cuenta(int lector) {
    return sql.sql(
            "SELECT count(*) AS movimientos,count(DISTINCT libro)::int AS titulos FROM prestamos"
                + " WHERE lector=?")
        .param(lector)
        .query(Cuenta.class)
        .single();
  }

  Catalogo.Pagina<Prestamo> historial(int lector, int desde, boolean activos) {
    var datos =
        sql.sql(
                "SELECT id,libro,inicio,devolucion FROM prestamos WHERE lector=? "
                    + (activos ? "AND devolucion IS NULL " : "")
                    + "ORDER BY inicio DESC,id DESC LIMIT ? OFFSET ?")
            .params(lector, Catalogo.PAGINA + 1, Catalogo.desde(desde))
            .query(Prestamo.class)
            .list();
    return Catalogo.Pagina.de(datos, Catalogo.PAGINA);
  }

  List<Prestamo> prestamos(int lector) {
    return sql.sql(
            """
            SELECT id,libro,inicio,devolucion FROM prestamos
            WHERE lector=? ORDER BY inicio DESC,id DESC
            """)
        .param(lector)
        .query(Prestamo.class)
        .list();
  }

  List<Integer> guardados(int lector) {
    return sql.sql("SELECT libro FROM guardados JOIN libros ON id=libro WHERE lector=? ORDER BY fecha DESC, libro")
        .param(lector)
        .query(Integer.class)
        .list();
  }

  void guardar(int lector, int libro, boolean guardar) {
    comprobar(lector, libro);
    sql.sql(
            guardar
                ? "INSERT INTO guardados(lector,libro) VALUES (?,?) ON CONFLICT DO NOTHING"
                : "DELETE FROM guardados WHERE lector=? AND libro=?")
        .params(lector, libro)
        .update();
  }

  // La lista de ids procede exclusivamente de los préstamos del lector activo.
  Map<Integer, Double> similitudesPerfil(Set<Integer> mios, String modelo) {
    if (mios.isEmpty()) return Map.of();
    return sql.sql(
            """
            WITH perfil AS (
              SELECT avg(embedding) AS centro
              FROM libros
              WHERE id IN (:mios) AND modelo=:modelo
              HAVING count(embedding)=:cantidad
            )
            SELECT l.id, 1 - (l.embedding <=> p.centro) AS similitud
            FROM perfil p CROSS JOIN libros l
            WHERE l.id NOT IN (:mios) AND l.modelo=:modelo
              AND l.embedding IS NOT NULL
            """)
        .param("mios", mios)
        .param("cantidad", mios.size())
        .param("modelo", modelo)
        .query(
            rs -> {
              var resultado = new HashMap<Integer, Double>();
              while (rs.next()) resultado.put(rs.getInt(1), rs.getDouble(2));
              return resultado;
            });
  }

  // Se comparan todos los títulos del historial en una sola consulta.
  Map<Integer, Map<Integer, Double>> similitudesPorLibro(Set<Integer> mios, String modelo) {
    if (mios.isEmpty()) return Map.of();
    return sql.sql(
            """
            SELECT origen.id, candidato.id, 1 - (origen.embedding <=> candidato.embedding)
            FROM libros origen CROSS JOIN libros candidato
            WHERE origen.id IN (:mios) AND candidato.id NOT IN (:mios)
              AND origen.modelo=:modelo AND candidato.modelo=:modelo
              AND origen.embedding IS NOT NULL AND candidato.embedding IS NOT NULL
            """)
        .param("mios", mios)
        .param("modelo", modelo)
        .query(
            rs -> {
              var porLibro = new HashMap<Integer, Map<Integer, Double>>();
              while (rs.next()) {
                porLibro
                    .computeIfAbsent(rs.getInt(1), id -> new HashMap<>())
                    .put(rs.getInt(2), rs.getDouble(3));
              }
              return porLibro;
            });
  }

  // Solo participan lectores con algún título en común. El denominador incluye
  // su historial completo, antes de excluir los títulos que ya conoce el lector.
  List<Motor.Comunitaria> comunidad(int lector, Set<Integer> mios) {
    if (mios.isEmpty()) return List.of();
    return sql.sql(
            """
            WITH coincidencias AS (
              SELECT lector, count(DISTINCT libro)::float8 AS comunes
              FROM prestamos
              WHERE lector <> :lector AND libro IN (:mios)
              GROUP BY lector
            ), pares AS (
              SELECT DISTINCT p.lector, p.libro, c.comunes
              FROM coincidencias c JOIN prestamos p USING (lector)
            ), aportes AS (
              SELECT lector, libro, comunes /
                sqrt(CAST(:cantidad AS float8) * count(*) OVER (PARTITION BY lector)) AS peso
              FROM pares
            )
            SELECT libro, count(*) AS vecinos, sum(peso ORDER BY lector) AS votos
            FROM aportes
            WHERE libro NOT IN (:mios)
            GROUP BY libro
            ORDER BY votos DESC, libro
            """)
        .param("lector", lector)
        .param("mios", mios)
        .param("cantidad", mios.size())
        .query(Motor.Comunitaria.class)
        .list();
  }

  // El mismo top para todos. Cada préstamo real cuenta incluso si el libro se devolvió.
  List<Motor.Popular> populares() {
    return sql.sql(
            """
            SELECT libro, count(*) AS prestamos
            FROM prestamos
            GROUP BY libro
            ORDER BY prestamos DESC, libro
            LIMIT 10
            """)
        .query(Motor.Popular.class)
        .list();
  }

  List<Integer> buscarVector(String vector, String modelo, boolean acelerado) {
    if (acelerado) {
      var ids =
          sql.sql(
                  """
                  WITH cercanos AS MATERIALIZED (
                    SELECT id,embedding FROM libros WHERE modelo=:modelo AND vector_dims(embedding)=1024
                    ORDER BY embedding::halfvec(1024) <=> CAST(:q AS halfvec(1024)) LIMIT 144
                  )
                  SELECT id FROM cercanos ORDER BY embedding <=> CAST(:q AS vector),id LIMIT 12
                  """)
              .param("modelo", modelo)
              .param("q", vector)
              .query(Integer.class)
              .list();
      if (ids.size() == 12) return ids;
    }
    return sql.sql(
            """
            SELECT id FROM libros WHERE embedding IS NOT NULL AND modelo=?
            ORDER BY embedding <=> CAST(? AS vector), id LIMIT 12
            """)
        .params(modelo, vector)
        .query(Integer.class)
        .list();
  }
}
