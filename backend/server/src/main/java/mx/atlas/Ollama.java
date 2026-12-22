package mx.atlas;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
class Ollama {
  record Estado(String modelo, String fase, int listos, int total, int dimensiones) {
    boolean listo() {
      return fase.equals("listo");
    }
  }

  private final Logger log = LoggerFactory.getLogger(Ollama.class);
  private final RestClient api;
  private final Biblioteca biblioteca;
  private final JdbcClient sql;
  final String modelo;
  private final boolean descargar, habilitado;
  private volatile Estado estado;
  private final Indices indices;
  private volatile long catalogoListo = -1;
  private volatile long vectoresListos = -1;
  private String digestListo = "";

  Ollama(
      @Value("${lumina.ollama}") String url,
      @Value("${lumina.modelo}") String modelo,
      @Value("${lumina.descargar}") boolean descargar,
      Biblioteca biblioteca,
      JdbcClient sql,
      Indices indices) {
    this.indices = indices;
    this.biblioteca = biblioteca;
    this.sql = sql;
    this.modelo = modelo;
    this.descargar = descargar;
    this.habilitado = !url.isBlank();
    var factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofSeconds(3));
    factory.setReadTimeout(Duration.ofSeconds(45));
    api = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    estado = new Estado(modelo, "conectando", 0, 0, 0);
  }

  Estado estado() {
    return estado;
  }

  boolean listo(long catalogo) {
    return estado.listo() && catalogoListo == catalogo;
  }

  boolean vigente(Indices.Version revision) {
    return listo(revision.catalogo()) && vectoresListos == revision.vectores();
  }

  // Los contadores también se consultan desde psql, sin abrir rutas de administración.
  private void publicar(Estado nuevo) {
    estado = nuevo;
    sql.sql(
            """
            UPDATE indexacion SET modelo=?, listos=?, total=?, dimension=?, ollama=?, actualizado=now()
            WHERE (modelo,listos,total,dimension,ollama) IS DISTINCT FROM (?,?,?,?,?)
            """)
        .params(
            modelo,
            nuevo.listos(),
            nuevo.total(),
            nuevo.dimensiones(),
            nuevo.fase(),
            modelo,
            nuevo.listos(),
            nuevo.total(),
            nuevo.dimensiones(),
            nuevo.fase())
        .update();
  }

  private String digest() {
    var json = api.get().uri("/api/tags").retrieve().body(JsonNode.class);
    for (var m : Objects.requireNonNull(json).path("models"))
      if (modelo.equals(m.path("name").asText())
          || (modelo + ":latest").equals(m.path("name").asText())) return m.path("digest").asText();
    return "";
  }

  private JsonNode vectores(List<String> textos) {
    var json =
        api.post()
            .uri("/api/embed")
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("model", modelo, "input", textos))
            .retrieve()
            .body(JsonNode.class);
    var datos = Objects.requireNonNull(json).path("embeddings");
    if (datos.size() != textos.size() || datos.get(0).size() == 0)
      throw new IllegalStateException("Respuesta sin vectores");
    return datos;
  }

  List<Integer> buscar(String frase) {
    if (!estado.listo()) throw new IllegalStateException("El modelo se está preparando");
    var actual = estado;
    if (!vigente(indices.version())) throw new IllegalStateException("Catálogo pendiente");
    return biblioteca.buscarVector(
        vectores(List.of(frase)).get(0).toString(), modelo, indices.acelerado(actual));
  }

  // No bloquea el arranque. El modelo y las firmas sobreviven a los reinicios.
  @Scheduled(initialDelay = 1500, fixedDelay = 30000)
  void sincronizar() {
    if (!habilitado) {
      publicar(new Estado(modelo,"opcional",0,total(),0));
      return;
    }
    try {
      var revision = indices.version();
      String version = digest();
      if (version.isBlank() && indices.pausada()) {
        publicar(new Estado(modelo, "en pausa", estado.listos(), total(), estado.dimensiones()));
        return;
      }
      if (version.isBlank() && descargar) {
        publicar(new Estado(modelo, "descargando", 0, total(), 0));
        log.info("Descargando el modelo {} en el volumen de Ollama", modelo);
        var larga = new SimpleClientHttpRequestFactory();
        larga.setConnectTimeout(Duration.ofSeconds(5));
        larga.setReadTimeout(Duration.ofMinutes(30));
        api.mutate()
            .requestFactory(larga)
            .build()
            .post()
            .uri("/api/pull")
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("model", modelo, "stream", false))
            .retrieve()
            .toBodilessEntity();
        version = digest();
      }
      if (version.isBlank()) throw new IllegalStateException("Modelo pendiente de descarga");
      if (revision.catalogo() != catalogoListo
          || revision.vectores() != vectoresListos
          || !version.equals(digestListo)
          || !estado.listo()) {
        indexar(revision.catalogo(), version);
      }
    } catch (RuntimeException e) {
      publicar(
          new Estado(
              modelo, "sin conexión", estado.listos(), estado.total(), estado.dimensiones()));
      log.warn("Ollama no disponible. Reintento en 30 segundos. {}", e.getMessage());
    }
  }

  private int total() {
    return sql.sql("SELECT count(*) FROM libros").query(Integer.class).single();
  }

  record Pendiente(int id, String contenido) {}

  private void indexar(long revision, String version) {
    int total = total();
    String contenido = "titulo || '. ' || genero || '. ' || temas || '. ' || resumen";
    String filtro =
        "embedding IS NULL OR modelo IS DISTINCT FROM :modelo OR firma IS DISTINCT FROM"
            + " (:version || '|' || "
            + contenido
            + ")";
    int faltan =
        sql.sql("SELECT count(*) FROM libros WHERE " + filtro)
            .param("modelo", modelo)
            .param("version", version)
            .query(Integer.class)
            .single();
    int n = total - faltan;
    int dimension =
        sql.sql(
                "SELECT vector_dims(embedding) FROM libros WHERE modelo=? AND embedding IS NOT NULL"
                    + " LIMIT 1")
            .param(modelo)
            .query(Integer.class)
            .optional()
            .orElse(0);
    long ultimo = (long) Integer.MIN_VALUE - 1;
    while (n < total) {
      if (indices.pausada()) {
        publicar(new Estado(modelo, "en pausa", n, total, dimension));
        return;
      }
      publicar(new Estado(modelo, "indexando", n, total, dimension));
      var lote =
          sql.sql(
                  "SELECT id,"
                      + contenido
                      + " AS contenido FROM libros WHERE id>:ultimo AND ("
                      + filtro
                      + ") ORDER BY id LIMIT 4")
              .param("ultimo", ultimo)
              .param("modelo", modelo)
              .param("version", version)
              .query(Pendiente.class)
              .list();
      if (lote.isEmpty()) break;
      ultimo = lote.getLast().id();
      var embeddings = vectores(lote.stream().map(Pendiente::contenido).toList());
      for (int j = 0; j < lote.size(); j++) {
        var l = lote.get(j);
        dimension = embeddings.get(j).size();
        n +=
            sql.sql(
                    "UPDATE libros SET embedding=CAST(? AS vector),modelo=?,firma=? WHERE id=? AND"
                        + " ("
                        + contenido
                        + ")=?")
                .params(
                    embeddings.get(j).toString(),
                    modelo,
                    version + "|" + l.contenido(),
                    l.id(),
                    l.contenido())
                .update();
      }
    }
    var fin = indices.version();
    if (fin.catalogo() != revision || n != total) {
      publicar(new Estado(modelo, "indexando", n, total(), dimension));
      return;
    }
    catalogoListo = revision;
    vectoresListos = fin.vectores();
    digestListo = version;
    publicar(new Estado(modelo, "listo", total, total, dimension));
    if (faltan > 0) log.info("Índice completo: {} libros, {} dimensiones", n, dimension);
  }
}
