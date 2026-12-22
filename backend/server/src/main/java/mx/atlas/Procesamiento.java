package mx.atlas;

import static org.biblioframe.core.Db.p;

import java.util.Map;
import java.util.Set;
import org.biblioframe.core.Db;
import org.biblioframe.core.Problem;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/procesamiento")
@PreAuthorize("hasRole('ADMIN')")
public class Procesamiento {
  private static final Set<String> MODOS = Set.of("auto", "base", "cpu", "amd", "nvidia");
  private final Db db;
  private final Ollama ollama;
  private final String activo, solicitado, url;

  Procesamiento(Db db, Ollama ollama, @Value("${MODO_EN_USO:base}") String activo,
                @Value("${MODO_SOLICITADO:base}") String solicitado,
                @Value("${lumina.ollama}") String url) {
    this.db = db;
    this.ollama = ollama;
    this.activo = activo;
    this.solicitado = solicitado;
    this.url = url;
  }

  public record Preferencia(String modo) {}

  @GetMapping
  public Map<String, Object> consultar() {
    var modo = db.one("SELECT preferred FROM library_compute WHERE singleton", p()).get("preferred");
    return p("preferido", modo, "activo", activo, "solicitado", solicitado, "habilitado", !url.isBlank(),
             "modelo", ollama.modelo, "estado", ollama.estado());
  }

  @PutMapping
  @Transactional
  public Map<String, Object> guardar(@RequestBody Preferencia eleccion) {
    if (eleccion.modo() == null || !MODOS.contains(eleccion.modo()))
      throw new Problem(400, "Selecciona un modo de procesamiento válido.");
    db.update("UPDATE library_compute SET preferred=:m WHERE singleton", p("m",eleccion.modo()));
    db.audit("COMPUTE_MODE_CHANGED", eleccion.modo());
    return consultar();
  }

  @PostMapping("/probar")
  public PruebaMotor.Resultado probar() {
    if (url.isBlank()) throw new Problem(409,"El modo básico no tiene un modelo conectado.");
    try {
      return new PruebaMotor(url, ollama.modelo).verificar(activo);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new Problem(503, "Se interrumpió la prueba del motor.");
    } catch (PruebaMotor.SinDispositivo e) {
      throw new Problem(409, e.getMessage());
    } catch (Exception e) {
      throw new Problem(503, "Ollama no pudo procesar la prueba. Revisa el modelo y su conexión.");
    }
  }
}
