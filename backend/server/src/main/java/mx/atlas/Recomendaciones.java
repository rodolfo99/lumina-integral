package mx.atlas;

import static mx.atlas.Catalogo.*;
import static org.springframework.http.HttpStatus.*;

import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class Recomendaciones {
  static final int TAMANO = 12;
  private final JdbcClient sql;
  private final Indices indices;
  private final Ollama ollama;
  private final Busquedas busquedas;
  private final Biblioteca biblioteca;
  private final Afines afines;

  Recomendaciones(
      JdbcClient sql,
      Indices indices,
      Ollama ollama,
      Busquedas busquedas,
      Biblioteca biblioteca,
      Afines afines) {
    this.afines = afines;
    this.sql = sql;
    this.indices = indices;
    this.ollama = ollama;
    this.busquedas = busquedas;
    this.biblioteca = biblioteca;
  }

  // Cada clave contiene solo las revisiones que afectan a su cálculo.
  record Contexto(int lector, long catalogo, long vectores, long prestamos, boolean acelerado) {
    boolean semantica() {
      return vectores >= 0;
    }
  }

  record Consulta(Contexto contexto, List<Integer> referencias, int desde) {}

  record Vecinos(int lector, long prestamos, int desde) {}

  record Origen(Contexto contexto, int libro) {}

  record Lote(List<Motor.PorPrestamo> filas, long total, Long cursor) {}

  record Seleccion(Pagina<Motor.Sugerencia> pagina, String metodo) {}

  private final Indices.Cache<Consulta, List<Motor.Sugerencia>> primeras = new Indices.Cache<>(128);
  private final Indices.Cache<Consulta, Seleccion> perfiles = new Indices.Cache<>(128);
  private final Indices.Cache<Vecinos, Pagina<Motor.Comunitaria>> comunidades =
      new Indices.Cache<>(128);
  private final Indices.Cache<Origen, List<Motor.Sugerencia>> porLibro = new Indices.Cache<>(512);
  private final Indices.Cache<Contexto, Long> totales = new Indices.Cache<>(128);
  private final Indices.Cache<Long, List<Motor.Popular>> populares = new Indices.Cache<>(4);
  private final Indices.Cache<Long, List<Busquedas.Buscado>> buscados = new Indices.Cache<>(4);

  Contexto contexto(int lector) {
    var v = indices.preparar();
    boolean listo = ollama.vigente(v);
    return new Contexto(
        lector,
        v.catalogo(),
        listo ? v.vectores() : -1,
        lector == 0 ? 0 : indices.historial(lector),
        listo && indices.acelerado(ollama.estado()));
  }

  List<Motor.Popular> populares() {
    return populares.obtener(indices.version().prestamos(), biblioteca::populares);
  }

  List<Busquedas.Buscado> buscados() {
    return buscados.obtener(indices.version().busquedas(), busquedas::masBuscados);
  }

  // null usa los préstamos. Una lista, incluso vacía, usa exclusivamente búsquedas.
  Seleccion perfil(Contexto c, List<Integer> referencias, int desde, Integer solo) {
    if (referencias == null
        && !sql.sql("SELECT EXISTS(SELECT FROM prestamos WHERE lector=?)")
            .param(c.lector())
            .query(Boolean.class)
            .single()) return new Seleccion(new Pagina<>(List.of(), false), "sin_historial");
    if (referencias != null && referencias.isEmpty())
      return new Seleccion(new Pagina<>(List.of(), false), "sin_historial");
    if (solo != null) return calcularPerfil(c, referencias, 0, solo);
    return perfiles.obtener(
        new Consulta(c, referencias, desde(desde)),
        () -> calcularPerfil(c, referencias, desde, null));
  }

  // Compatibilidad para consumidores que solicitan todas las puntuaciones personales.
  Motor.Perfil perfilCompleto(int lector, int titulos) {
    if (titulos == 0) return new Motor.Perfil(List.of(), "sin_historial", 0);
    var p = consultarPerfil(contexto(lector), null, 0, null, Integer.MAX_VALUE);
    return new Motor.Perfil(p.pagina().items(), p.metodo(), titulos);
  }

  private Seleccion calcularPerfil(Contexto c, List<Integer> referencias, int desde, Integer solo) {
    return consultarPerfil(c, referencias, desde, solo, TAMANO);
  }

  private Seleccion consultarPerfil(
      Contexto c, List<Integer> referencias, int desde, Integer solo, int cantidad) {
    String fuente =
        referencias == null
            ? "SELECT DISTINCT libro FROM prestamos WHERE lector=:lector"
            : "SELECT id AS libro FROM libros WHERE id IN (:referencias)";
    List<Integer> excluir = List.of();
    // Las primeras cinco páginas comparten un conjunto fijo. A partir de ahí
    // se recorre el resto en orden exacto, sin volver a mostrar esas fichas.
    if (c.acelerado() && solo == null && cantidad == TAMANO) {
      var inicio =
          primeras.obtener(
              new Consulta(c, referencias, 0), () -> candidatas(c, referencias, fuente));
      if (inicio.size() > VENTANA) {
        if (desde < VENTANA && desde + TAMANO <= VENTANA) {
          return new Seleccion(
              new Pagina<>(List.copyOf(inicio.subList(desde, desde + TAMANO)), true), "embeddings");
        }
        excluir = inicio.subList(0, VENTANA).stream().map(Motor.Sugerencia::libro).toList();
        if (desde < VENTANA) {
          var resto = consultarPerfil(c, referencias, VENTANA, null, TAMANO).pagina();
          var pagina = new ArrayList<>(inicio.subList(desde, VENTANA));
          pagina.addAll(resto.items());
          return new Seleccion(Pagina.de(pagina, TAMANO), "embeddings");
        }
        desde -= VENTANA;
      }
    }
    String calcular =
        c.semantica()
            ? """
            centro AS (SELECT avg(embedding ORDER BY id) AS v FROM libros JOIN origen ON id=libro WHERE modelo=:modelo)
            SELECT id AS libro, least(1.0,1-(embedding <=> centro.v)) AS puntaje
            FROM libros CROSS JOIN centro WHERE modelo=:modelo AND centro.v IS NOT NULL AND embedding IS NOT NULL
            """
            : """
            suma AS (SELECT termino,sum(peso) AS valor FROM pesos_actuales JOIN origen USING(libro) GROUP BY termino),
            centro AS (SELECT termino,valor/sqrt(sum(valor*valor) OVER ()) AS peso FROM suma)
            SELECT p.libro,least(1.0,sum(p.peso*c.peso)) AS puntaje
            FROM centro c JOIN pesos_actuales p USING(termino) GROUP BY p.libro
            """;
    String sentencia =
        "WITH origen AS ("
            + fuente
            + "), afinidad AS ("
            + "WITH "
            + calcular
            + ") "
            + """
            SELECT a.libro, a.puntaje FROM afinidad a
            WHERE a.puntaje>0 AND NOT EXISTS (SELECT FROM origen WHERE libro=a.libro)
              AND NOT EXISTS (SELECT FROM prestamos WHERE lector=:lector AND libro=a.libro)
            """
            + (solo == null ? "" : " AND a.libro=:solo ")
            + (excluir.isEmpty() ? "" : " AND a.libro NOT IN (:excluir) ")
            + "ORDER BY puntaje DESC, a.libro LIMIT :n OFFSET :desde";
    var q =
        sql.sql(sentencia)
            .param("lector", c.lector())
            .param("desde", desde)
            .param("n", (long) cantidad + 1);
    if (!excluir.isEmpty()) q = q.param("excluir", excluir);
    if (c.semantica()) q = q.param("modelo", ollama.modelo);
    if (referencias != null) q = q.param("referencias", referencias);
    if (solo != null) q = q.param("solo", solo);
    return new Seleccion(
        Pagina.de(q.query(Motor.Sugerencia.class).list(), cantidad),
        c.semantica() ? "embeddings" : "tfidf");
  }

  private static final int VENTANA = 5 * TAMANO;

  private List<Motor.Sugerencia> candidatas(Contexto c, List<Integer> referencias, String fuente) {
    var q =
        sql.sql(
                "WITH origen AS ("
                    + fuente
                    + """
                    ), centro AS MATERIALIZED (
                      SELECT avg(embedding ORDER BY id) AS v FROM libros JOIN origen ON id=libro WHERE modelo=:modelo
                    ), cercanos AS MATERIALIZED (
                      SELECT id,embedding FROM libros WHERE vector_dims(embedding)=1024 AND modelo=:modelo
                      ORDER BY embedding::halfvec(1024) <=> (SELECT v::halfvec(1024) FROM centro) LIMIT 144
                    ), afinidad AS (
                      SELECT id AS libro,least(1.0,1-(embedding <=> v)) AS puntaje
                      FROM cercanos CROSS JOIN centro WHERE v IS NOT NULL
                    )
                    SELECT a.libro,a.puntaje FROM afinidad a WHERE puntaje>0
                      AND NOT EXISTS (SELECT FROM origen WHERE libro=a.libro)
                      AND NOT EXISTS (SELECT FROM prestamos WHERE lector=:lector AND libro=a.libro)
                    ORDER BY puntaje DESC,a.libro LIMIT :ventana
                    """)
            .param("lector", c.lector())
            .param("modelo", ollama.modelo)
            .param("ventana", VENTANA + 1);
    if (referencias != null) q = q.param("referencias", referencias);
    return q.query(Motor.Sugerencia.class).list();
  }

  Pagina<Motor.Comunitaria> comunidad(int lector, int desde, Integer solo) {
    if (solo != null) return consultarComunidad(lector, 0, solo);
    var clave = new Vecinos(lector, indices.version().prestamos(), desde(desde));
    return comunidades.obtener(clave, () -> consultarComunidad(lector, desde, null));
  }

  private Pagina<Motor.Comunitaria> consultarComunidad(int lector, int desde, Integer solo) {
    String sentencia =
        """
        WITH propios AS (SELECT DISTINCT libro FROM prestamos WHERE lector=:lector),
        coincidencias AS (
          SELECT lector,count(DISTINCT libro)::float8 AS comunes
          FROM prestamos JOIN propios USING(libro) WHERE lector<>:lector GROUP BY lector
        ), pares AS (
          SELECT DISTINCT p.lector,p.libro,c.comunes FROM prestamos p JOIN coincidencias c USING(lector)
        ), aportes AS (
          SELECT lector,libro,comunes / sqrt((SELECT count(*)::float8 FROM propios)
            * count(*) OVER(PARTITION BY lector)) AS peso FROM pares
        )
        SELECT libro,count(*) AS vecinos,sum(peso ORDER BY lector) AS votos
        FROM aportes WHERE libro NOT IN (SELECT libro FROM propios)
        """
            + (solo == null ? "" : " AND libro=:solo ")
            + " GROUP BY libro ORDER BY votos DESC,libro LIMIT :n OFFSET :desde";
    var q = sql.sql(sentencia).param("lector", lector).param("n", TAMANO + 1).param("desde", desde);
    if (solo != null) q = q.param("solo", solo);
    return Pagina.de(q.query(Motor.Comunitaria.class).list(), TAMANO);
  }

  // Las fichas usan el lector 0, sin exclusiones por préstamos.
  List<Motor.Sugerencia> similares(Contexto c, int origen) {
    return porLibro.obtener(
        new Origen(c, origen),
        () -> {
          if (c.semantica() && (c.acelerado() || ollama.estado().total() < Indices.MINIMO_HNSW)) {
            var datos = afines.leer(c, origen);
            if (datos.isEmpty() && c.acelerado()) {
              afines.calcular(origen, c.catalogo(), c.vectores(), true);
              datos = afines.leer(c, origen);
            }
            if (datos.size() == TAMANO) return datos;
            // Si el lector ya conoce casi todos los 50, buscar en todo el catálogo.
          }
          String candidatos =
              c.semantica()
                  ? """
                  SELECT l.id AS libro,CASE WHEN o.embedding IS NULL OR l.embedding IS NULL
                    THEN coalesce(t.palabras,0)
                    ELSE 0.35*coalesce(t.palabras,0) + 0.65*greatest(0.0,least(1.0,1-(o.embedding <=> l.embedding)))
                    END AS puntaje
                  FROM libros o CROSS JOIN libros l LEFT JOIN texto t ON t.libro=l.id
                  WHERE o.id=:id AND l.id<>:id
                  """
                  : "SELECT libro,palabras AS puntaje FROM texto WHERE true ";
          String excluir =
              c.lector() == 0
                  ? ""
                  : c.semantica()
                      ? " AND NOT EXISTS (SELECT FROM prestamos p WHERE p.lector=:lector AND"
                          + " p.libro=l.id)"
                      : " AND NOT EXISTS (SELECT FROM prestamos p WHERE p.lector=:lector AND"
                          + " p.libro=texto.libro)";
          var q =
              sql.sql(
                      """
                      WITH texto AS (
                        SELECT b.libro,sum(a.peso*b.peso) AS palabras
                        FROM pesos_actuales a JOIN pesos_actuales b USING(termino)
                        WHERE a.libro=:id AND b.libro<>:id GROUP BY b.libro
                      ), afinidad AS MATERIALIZED (
                      """
                          + candidatos
                          + excluir
                          + """
                          ) SELECT libro,puntaje FROM afinidad WHERE puntaje>0
                            ORDER BY puntaje DESC,libro LIMIT 12
                          """)
                  .param("id", origen);
          if (c.lector() != 0) q = q.param("lector", c.lector());
          return q.query(Motor.Sugerencia.class).list();
        });
  }

  // Una coincidencia de texto es suficiente. Solo en su ausencia hay que
  // comprobar si existe algún candidato con similitud semántica positiva.
  private String conCandidatos(Contexto c) {
    String vector =
        c.semantica()
            ? """
            (SELECT true FROM libros a CROSS JOIN libros b WHERE a.id=m.libro
              AND NOT EXISTS (SELECT FROM prestamos WHERE lector=:lector AND libro=b.id)
              AND (a.embedding <=> b.embedding)<1 LIMIT 1),
            """
            : "";
    // LATERAL empieza por las palabras del origen. Así se evita que una palabra
    // muy frecuente produzca el cruce de todo el vocabulario con el catálogo.
    return """
    coalesce((SELECT true FROM terminos_tfidf a JOIN LATERAL (
      SELECT FROM terminos_tfidf b WHERE b.termino=a.termino AND NOT EXISTS (
        SELECT FROM prestamos WHERE lector=:lector AND libro=b.libro
      ) LIMIT 1
    ) candidato ON true WHERE a.libro=m.libro LIMIT 1),
    """
        + vector
        + "false)";
  }

  private long contar(Contexto c) {
    return sql.sql(
            """
            SELECT coalesce(sum(n),0)::bigint FROM (
              SELECT libro,count(*) AS n FROM prestamos WHERE lector=:lector GROUP BY libro
            ) m WHERE
            """
                + conCandidatos(c))
        .param("lector", c.lector())
        .query(Long.class)
        .single();
  }

  Lote lote(int lector, Long cursor, int limite) {
    if (limite < 1 || limite > 2) throw new ResponseStatusException(BAD_REQUEST);
    Contexto c = contexto(lector);
    long total = totales.obtener(c, () -> contar(c));

    if (cursor != null) {
      var p =
          sql.sql("SELECT id FROM prestamos WHERE lector=? AND id=?")
              .params(lector, cursor)
              .query(Long.class)
              .optional();
      if (p.isEmpty())
        throw new ResponseStatusException(BAD_REQUEST, "El cursor no corresponde al lector.");
    }
    if (total == 0) return new Lote(List.of(), 0, null);
    String condicion =
        cursor == null
            ? ""
            : " AND (inicio,id)<(SELECT inicio,id FROM prestamos WHERE id=:cursor AND"
                + " lector=:lector)";
    var q =
        sql.sql(
                "SELECT id,libro,inicio,devolucion FROM prestamos m WHERE lector=:lector"
                    + condicion
                    + " AND "
                    + conCandidatos(c)
                    + " ORDER BY inicio DESC,id DESC LIMIT :n")
            .param("lector", lector)
            .param("n", limite);
    if (cursor != null) q = q.param("cursor", cursor);
    var filas = new ArrayList<Motor.PorPrestamo>();
    for (var p : q.query(Biblioteca.Prestamo.class).list()) {
      var sugerencias = similares(c, p.libro());
      if (!sugerencias.isEmpty())
        filas.add(new Motor.PorPrestamo(p.id(), p.libro(), p.inicio(), sugerencias));
    }
    return new Lote(filas, total, filas.isEmpty() ? null : filas.getLast().prestamo());
  }
}
