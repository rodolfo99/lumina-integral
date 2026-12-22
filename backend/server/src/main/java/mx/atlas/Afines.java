package mx.atlas;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** El índice compartido nunca contiene datos de lectores. */
@Service
class Afines {
  private final JdbcClient sql;

  Afines(JdbcClient sql) {
    this.sql = sql;
  }

  // Una palabra poco frecuente también puede recuperar un vecino que el grafo
  // semántico haya omitido. Se limita el tamaño de ambas listas antes de puntuar.
  private static final String CANDIDATOS =
      """
      cercanos AS MATERIALIZED (
        SELECT id FROM libros WHERE id<>:id AND vector_dims(embedding)=1024
        ORDER BY embedding::halfvec(1024) <=> (SELECT embedding::halfvec(1024) FROM libros WHERE id=:id)
        LIMIT 144
      ), palabras AS MATERIALIZED (
        SELECT termino FROM terminos_tfidf JOIN documentos_tfidf USING(termino)
        WHERE libro=:id AND df BETWEEN 2 AND 512 ORDER BY df,termino LIMIT 2
      ), texto AS MATERIALIZED (
        SELECT libro AS id FROM palabras JOIN terminos_tfidf USING(termino)
        WHERE libro<>:id GROUP BY libro ORDER BY count(*) DESC,libro LIMIT 64
      ), candidatos AS MATERIALIZED (SELECT id FROM cercanos UNION SELECT id FROM texto)
      """;

  // La búsqueda aproximada usa media precisión. La fórmula final siempre usa
  // el vector original y los pesos normalizados de la revisión vigente.
  void calcular(int ficha, long catalogo, long vectores, boolean acelerado) {
    String candidatos =
        acelerado ? CANDIDATOS : "candidatos AS (SELECT id FROM libros WHERE id<>:id)";
    sql.sql(
            "WITH "
                + candidatos
                + """
                , base AS MATERIALIZED (SELECT termino,peso FROM pesos_actuales WHERE libro=:id),
                puntuaciones AS MATERIALIZED (
                  SELECT c.id,0.35*coalesce(lexica.valor,0) +
                    0.65*greatest(0.0,least(1.0,1-(o.embedding <=> l.embedding))) AS puntaje
                  FROM candidatos c JOIN libros l USING(id) CROSS JOIN libros o
                  CROSS JOIN LATERAL (
                    SELECT sum(a.peso*b.peso) AS valor FROM base a JOIN
                      (SELECT termino,peso FROM pesos_actuales WHERE libro=c.id) b USING(termino)
                  ) lexica WHERE o.id=:id
                ), mejores AS (
                  SELECT id,puntaje FROM puntuaciones WHERE puntaje>0 ORDER BY puntaje DESC,id LIMIT 50
                )
                INSERT INTO afines(origen,catalogo,vectores,ids,puntajes)
                SELECT :id,:catalogo,:vectores,
                  ARRAY(SELECT id FROM mejores ORDER BY puntaje DESC,id),
                  ARRAY(SELECT puntaje FROM mejores ORDER BY puntaje DESC,id)
                WHERE (SELECT valor FROM revisiones WHERE clave='catalogo')=:catalogo
                  AND (SELECT valor FROM revisiones WHERE clave='vectores')=:vectores
                  AND EXISTS (SELECT FROM libros WHERE id=:id)
                ON CONFLICT(origen) DO UPDATE SET catalogo=excluded.catalogo,vectores=excluded.vectores,
                  ids=excluded.ids,puntajes=excluded.puntajes
                WHERE (afines.catalogo,afines.vectores)<(excluded.catalogo,excluded.vectores)
                """)
        .param("id", ficha)
        .param("catalogo", catalogo)
        .param("vectores", vectores)
        .update();
  }

  List<Motor.Sugerencia> leer(Recomendaciones.Contexto c, int ficha) {
    return sql.sql(
            """
            SELECT s.libro,s.puntaje FROM afines a
            CROSS JOIN LATERAL unnest(a.ids,a.puntajes) WITH ORDINALITY AS s(libro,puntaje,pos)
            WHERE a.origen=:id AND a.catalogo=:catalogo AND a.vectores=:vectores
              AND (:lector=0 OR NOT EXISTS(SELECT FROM prestamos WHERE lector=:lector AND libro=s.libro))
            ORDER BY s.pos LIMIT 12
            """)
        .param("lector", c.lector())
        .param("id", ficha)
        .param("catalogo", c.catalogo())
        .param("vectores", c.vectores())
        .query(Motor.Sugerencia.class)
        .list();
  }
}
