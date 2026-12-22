package mx.atlas;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.Map;
import java.util.Set;

/** Diagnóstico común al iniciador y a Administración. Solo envía texto sintético. */
public final class PruebaMotor {
  private final ObjectMapper json = new ObjectMapper();
  private final HttpClient cliente = HttpClient.newBuilder()
      .connectTimeout(Duration.ofSeconds(5)).build();
  private final String base, modelo;

  public record Resultado(String dispositivo, int dimensiones, long memoriaGpu) {}
  static final class SinDispositivo extends IOException {
    SinDispositivo(String mensaje) { super(mensaje); }
  }

  PruebaMotor(String base, String modelo) {
    this.base = base.endsWith("/") ? base.substring(0, base.length()-1) : base;
    this.modelo = modelo;
  }

  private JsonNode solicitar(String ruta, Object datos, Duration limite)
      throws IOException, InterruptedException {
    var peticion = HttpRequest.newBuilder(URI.create(base + ruta)).timeout(limite);
    if (datos != null) peticion.header("Content-Type","application/json")
        .POST(BodyPublishers.ofByteArray(json.writeValueAsBytes(datos)));
    var respuesta = cliente.send(peticion.build(), BodyHandlers.ofByteArray());
    if (respuesta.statusCode() != 200) throw new IOException("HTTP " + respuesta.statusCode() + " en " + ruta);
    return json.readTree(respuesta.body());
  }

  private JsonNode encontrar(JsonNode datos) {
    for (var m : datos.path("models")) {
      String nombre = m.path("name").asText();
      if (modelo.equals(nombre) || (modelo + ":latest").equals(nombre)) return m;
    }
    return null;
  }

  private void preparar(boolean descargar) throws IOException, InterruptedException {
    JsonNode catalogo = null;
    for (int intento=0; intento<30; intento++) {
      try {
        catalogo=solicitar("/api/tags", null, Duration.ofSeconds(5));
        break;
      } catch (IOException e) {
        if (intento==29) throw e;
        Thread.sleep(1000);
      }
    }
    if (encontrar(catalogo)==null) {
      if (!descargar) throw new IOException("Falta el modelo " + modelo);
      System.out.println("Descargando " + modelo + " para la verificación inicial…");
      var respuesta=solicitar("/api/pull",Map.of("model",modelo,"stream",false),Duration.ofMinutes(30));
      if (!"success".equals(respuesta.path("status").asText()))
        throw new IOException("No finalizó la descarga del modelo");
    }
  }

  Resultado verificar(String modo) throws IOException, InterruptedException {
    var respuesta=solicitar("/api/embed", Map.of("model",modelo,"input","Prueba de Lúmina Integral",
        "keep_alive","10m"), Duration.ofSeconds(120));
    var vector=respuesta.path("embeddings").path(0);
    if (!vector.isArray() || vector.isEmpty() || !vector.get(0).isNumber())
      throw new IOException("El modelo no devolvió un vector");
    var m=encontrar(solicitar("/api/ps",null,Duration.ofSeconds(10)));
    if (m==null || !m.path("size_vram").isIntegralNumber() || m.path("size_vram").asLong()<0)
      throw new SinDispositivo("El motor no informó el dispositivo del modelo seleccionado.");
    long vram=m.get("size_vram").asLong();
    if (Set.of("rocm","vulkan","amd","amd-windows","nvidia").contains(modo) && vram==0)
      throw new SinDispositivo("Ollama respondió solo con CPU. No se confirmó el uso de la GPU.");
    if ("cpu".equals(modo) && vram>0)
      throw new SinDispositivo("Ollama asignó memoria de GPU en modo CPU.");
    return new Resultado(vram>0?"GPU":"CPU",vector.size(),vram);
  }

  /** Se ejecuta desde la misma red y con el mismo modelo que usará el servidor. */
  public static void ejecutar() {
    try {
      var env=System.getenv();
      var motor=new PruebaMotor(env.get("OLLAMA_URL"),env.getOrDefault("MODELO","qwen3-embedding:0.6b"));
      motor.preparar(Boolean.parseBoolean(env.getOrDefault("AUTO_DESCARGA","false")));
      var r=motor.verificar(env.getOrDefault("MODO_EN_USO","base"));
      System.out.printf("Modelo %s · Prueba completada en %s · %d dimensiones · %d bytes en GPU%n",
          motor.modelo, r.dispositivo(), r.dimensiones(), r.memoriaGpu());
    } catch (Exception e) {
      System.err.println("No se pudo verificar el motor. " + e.getMessage());
      System.exit(1);
    }
  }
}
