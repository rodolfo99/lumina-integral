package mx.atlas;

import java.sql.*;
import org.slf4j.*;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
class Indexador {
  private static final Logger log = LoggerFactory.getLogger(Indexador.class);
  private final JdbcClient sql;
  private final JdbcTemplate jdbc;
  private final Indices indices;
  private final Ollama ollama;
  private final Afines afines;
  private long esperarHasta;

  Indexador(JdbcClient sql, JdbcTemplate jdbc, Indices indices, Ollama ollama, Afines afines) {
    this.sql = sql;
    this.jdbc = jdbc;
    this.indices = indices;
    this.ollama = ollama;
    this.afines = afines;
  }

  record Trabajo(String fase, long catalogo, long vectores, long ultimo) {}

  private void fase(String nombre) {
    sql.sql("UPDATE indexacion SET fase=?,actualizado=now() WHERE fase<>?")
        .params(nombre, nombre)
        .update();
  }

  @Scheduled(initialDelay = 2500, fixedDelay = 120)
  void avanzar() {
    if (System.nanoTime() < esperarHasta) return;
    try {
      if (!lote()) esperarHasta = System.nanoTime() + 2_000_000_000L;
    } catch (RuntimeException ex) {
      esperarHasta = System.nanoTime() + 30_000_000_000L;
      log.error("Error de indexación. Se reintentará en 30 segundos", ex);
      fase("error, consulte el registro de servidor");
    }
  }

  private boolean lote() {
    var trabajo =
        sql.sql("SELECT fase,catalogo,vectores,ultimo FROM indexacion WHERE activa AND NOT pausada")
            .query(Trabajo.class)
            .optional();
    if (trabajo.isEmpty()) return false;
    var t = trabajo.get();
    var v = indices.version();
    if (v.catalogo() != v.tfidf() || !ollama.vigente(v)) {
      fase("esperando TF-IDF y vectores");
      return false;
    }
    var estado = ollama.estado();
    boolean grande = estado.total() >= Indices.MINIMO_HNSW;
    if (grande && estado.dimensiones() != 1024) {
      fase("búsqueda exacta, HNSW requiere 1024 dimensiones");
      return false;
    }
    if (grande && !indices.hayHnsw()) {
      fase("construyendo HNSW");
      construir();
      return false;
    }
    boolean misma = t.catalogo() == v.catalogo() && t.vectores() == v.vectores();
    if (misma && t.fase().equals("completa")) return false;
    long ultimo = misma ? t.ultimo() : (long) Integer.MIN_VALUE - 1;
    var lote =
        sql.sql(
                """
                SELECT id FROM libros l WHERE id>? AND NOT EXISTS (
                  SELECT FROM afines a WHERE a.origen=l.id AND a.catalogo=? AND a.vectores=?)
                ORDER BY id LIMIT 12
                """)
            .params(ultimo, v.catalogo(), v.vectores())
            .query(Integer.class)
            .list();
    for (int id : lote) {
      afines.calcular(id, v.catalogo(), v.vectores(), grande);
      ultimo = id;
    }
    sql.sql(
            """
            UPDATE indexacion SET fase=?,ultimo=?,catalogo=?,vectores=?,actualizado=now()
            WHERE activa AND NOT pausada
            """)
        .params(
            lote.isEmpty() ? "completa" : "calculando similares",
            ultimo,
            v.catalogo(),
            v.vectores())
        .update();
    return !lote.isEmpty();
  }

  // CREATE INDEX CONCURRENTLY requiere autocommit y una sesión dedicada.
  // La exclusión se mantiene hasta liberar la conexión, incluso tras un fallo.
  private void construir() {
    jdbc.execute(
        (ConnectionCallback<Void>)
            conexion -> {
              try (Statement s = conexion.createStatement()) {
                try (ResultSet r = s.executeQuery("SELECT pg_try_advisory_lock(150,1024)")) {
                  r.next();
                  if (!r.getBoolean(1)) return null;
                }
                try {
                  boolean incompleto;
                  try (ResultSet r =
                      s.executeQuery(
                          """
                          SELECT EXISTS(SELECT FROM pg_index WHERE indexrelid=to_regclass('lumina_semantico_1024')
                            AND indrelid='libros'::regclass AND NOT indisvalid)
                          """)) {
                    r.next();
                    incompleto = r.getBoolean(1);
                  }
                  if (incompleto) s.execute("DROP INDEX CONCURRENTLY lumina_semantico_1024");
                  s.execute("SET max_parallel_maintenance_workers=0");
                  s.execute("SET maintenance_work_mem='256MB'");
                  s.execute(
                      """
                      CREATE INDEX CONCURRENTLY IF NOT EXISTS lumina_semantico_1024
                      ON libros USING hnsw ((embedding::halfvec(1024)) halfvec_cosine_ops)
                      WITH (m=12,ef_construction=64) WHERE vector_dims(embedding)=1024
                      """);
                  s.execute("ANALYZE libros");
                } finally {
                  s.execute("SELECT pg_advisory_unlock(150,1024)");
                  s.execute("RESET max_parallel_maintenance_workers");
                  s.execute("RESET maintenance_work_mem");
                }
              }
              return null;
            });
  }
}
