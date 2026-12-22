package mx.atlas;

import java.util.LinkedHashMap;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Indices {
  private final JdbcClient sql;

  Indices(JdbcClient sql) {
    this.sql = sql;
  }

  record Version(long catalogo, long tfidf, long vectores, long prestamos, long busquedas) {}

  Version version() {
    return sql.sql(
            """
            SELECT max(valor) FILTER (WHERE clave='catalogo') AS catalogo,
              max(valor) FILTER (WHERE clave='tfidf') AS tfidf,
              max(valor) FILTER (WHERE clave='vectores') AS vectores,
              max(valor) FILTER (WHERE clave='prestamos') AS prestamos,
              max(valor) FILTER (WHERE clave='busquedas') AS busquedas
            FROM revisiones
            """)
        .query(Version.class)
        .single();
  }

  // El bloqueo solo se toma al cambiar el catálogo. Una segunda petición que
  // espera al constructor vuelve a comprobar la revisión antes de reconstruir.
  @Scheduled(initialDelay = 100, fixedDelay = 30000)
  @Transactional
  public Version preparar() {
    Version v = version();
    if (v.tfidf() == v.catalogo()) return v;
    sql.sql("SELECT valor FROM revisiones WHERE clave='tfidf' FOR UPDATE")
        .query(Long.class)
        .single();
    v = version();
    if (v.tfidf() != v.catalogo()) {
      actualizarTerminos();
      sql.sql("UPDATE revisiones SET valor=? WHERE clave='tfidf'").param(v.catalogo()).update();
    }
    return version();
  }

  private void actualizarTerminos() {
    // Al liberar la transacción se borran las tablas temporales. Una edición
    // concurrente vuelve a encolar su ficha aunque ya estuviera pendiente.
    sql.sql(
            """
            CREATE TEMP TABLE cambios ON COMMIT DROP AS
            WITH lote AS (DELETE FROM pendientes_tfidf RETURNING libro) SELECT libro FROM lote
            """)
        .update();
    sql.sql("ANALYZE cambios").update();
    sql.sql(
            """
            CREATE TEMP TABLE bajas ON COMMIT DROP AS
            WITH anteriores AS (
              DELETE FROM terminos_tfidf t USING cambios c WHERE t.libro=c.libro RETURNING termino
            ) SELECT termino,-count(*) AS delta FROM anteriores GROUP BY termino
            """)
        .update();
    sql.sql(
            """
            CREATE TEMP TABLE modificados ON COMMIT DROP AS
            WITH altas AS (
              INSERT INTO terminos_tfidf(libro,termino,tf)
              SELECT l.id,termino,count(*)::int FROM cambios c JOIN libros l ON l.id=c.libro
              CROSS JOIN LATERAL string_to_table(
                lumina_limpio(concat_ws(' ',l.titulo,l.genero,l.temas,l.resumen)), ' ') AS t(termino)
              WHERE length(termino)>1 AND termino <> ALL(string_to_array(
                'un una unos unas en con como de del la las el los que y por lo se es son o su a al entre sus para tras desde le cada donde ha sobre mas sin hasta quien vez muy hay',' '))
              GROUP BY l.id,termino RETURNING termino
            ), diferencias AS (
              SELECT termino,count(*) AS delta FROM altas GROUP BY termino
              UNION ALL SELECT termino,delta FROM bajas
            )
            , actualizados AS (INSERT INTO documentos_tfidf(termino,df)
            SELECT termino,sum(delta) FROM diferencias GROUP BY termino HAVING sum(delta)<>0
            ON CONFLICT(termino) DO UPDATE SET df=documentos_tfidf.df+excluded.df RETURNING termino)
            SELECT termino FROM actualizados
            """)
        .update();
    sql.sql("DELETE FROM documentos_tfidf d USING bajas b WHERE d.termino=b.termino AND d.df=0")
        .update();
    sql.sql("UPDATE revisiones SET valor=(SELECT count(*) FROM libros) WHERE clave='documentos'")
        .update();
    if (sql.sql("SELECT count(*) FROM cambios").query(Long.class).single() >= 500) {
      sql.sql("ANALYZE terminos_tfidf").update();
      sql.sql("ANALYZE documentos_tfidf").update();
    }
    actualizarNormas();
  }

  private void actualizarNormas() {
    // Para un término cuyo DF se conserva, el nuevo IDF equivale al anterior
    // más d = ln((1+N)/(1+N0)). Expandir la norma al cuadrado evita recalcular
    // todos los libros cada vez que se inserta una ficha con palabras nuevas.
    sql.sql("ANALYZE modificados").update();
    sql.sql(
            """
            CREATE TEMP TABLE afectados ON COMMIT DROP AS
            SELECT libro FROM cambios UNION
            SELECT t.libro FROM modificados m JOIN terminos_tfidf t USING(termino)
            """)
        .update();
    sql.sql("ANALYZE afectados").update();
    sql.sql("DELETE FROM normas_tfidf n USING cambios c WHERE n.libro=c.libro").update();
    sql.sql(
            """
            WITH datos AS (
              SELECT libro,tf::float8 * tf AS tf2,1+ln((1.0::float8+
                (SELECT valor FROM revisiones WHERE clave='documentos'))/(1+df)) AS idf
              FROM afectados JOIN terminos_tfidf USING(libro) JOIN documentos_tfidf USING(termino)
            )
            INSERT INTO normas_tfidf(libro,n0,constante,lineal,cuadratico)
            SELECT libro,(SELECT valor FROM revisiones WHERE clave='documentos'),
              sum(tf2*idf*idf),2*sum(tf2*idf),sum(tf2)
            FROM datos GROUP BY libro
            ON CONFLICT(libro) DO UPDATE SET n0=excluded.n0,constante=excluded.constante,
              lineal=excluded.lineal,cuadratico=excluded.cuadratico
            """)
        .update();
    if (sql.sql("SELECT count(*) FROM afectados").query(Long.class).single() >= 500)
      sql.sql("ANALYZE normas_tfidf").update();
  }

  long historial(int lector) {
    return sql.sql("SELECT revision_prestamos FROM lectores WHERE id=?")
        .param(lector)
        .query(Long.class)
        .single();
  }

  boolean pausada() {
    return sql.sql("SELECT pausada FROM indexacion").query(Boolean.class).single();
  }

  static final int MINIMO_HNSW = 1000;

  boolean acelerado(Ollama.Estado estado) {
    return estado.listo()
        && estado.total() >= MINIMO_HNSW
        && estado.dimensiones() == 1024
        && sql.sql(
                """
                SELECT activa AND EXISTS(SELECT FROM pg_index
                  WHERE indexrelid=to_regclass('lumina_semantico_1024') AND indisvalid) FROM indexacion
                """)
            .query(Boolean.class)
            .single();
  }

  boolean hayHnsw() {
    return sql.sql(
            "SELECT EXISTS(SELECT FROM pg_index WHERE"
                + " indexrelid=to_regclass('lumina_semantico_1024') AND indisvalid)")
        .query(Boolean.class)
        .single();
  }

  // Solo páginas pequeñas e inmutables, sin fichas ni textos de búsqueda.
  // El trabajo en PostgreSQL se hace fuera del bloqueo de la caché.
  static final class Cache<K, V> {
    private final LinkedHashMap<K, V> valores = new LinkedHashMap<>(16, 0.75f, true);
    private final int maximo;

    Cache(int maximo) {
      this.maximo = maximo;
    }

    V obtener(K clave, Supplier<V> consulta) {
      synchronized (valores) {
        var v = valores.get(clave);
        if (v != null) return v;
      }
      V nuevo = consulta.get();
      synchronized (valores) {
        valores.put(clave, nuevo);
        if (valores.size() > maximo) valores.pollFirstEntry();
      }
      return nuevo;
    }
  }
}
