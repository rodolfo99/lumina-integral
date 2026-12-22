package mx.atlas;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class IndicesTest {
  @Test
  void cacheSeparaPerfilesYVersionesYRespetaCapacidad() {
    var cache = new Indices.Cache<Recomendaciones.Origen, Integer>(2);
    var consultas = new AtomicInteger();
    var rodolfo = new Recomendaciones.Origen(new Recomendaciones.Contexto(1, 1, 1, 1, false), 4);
    var sofia = new Recomendaciones.Origen(new Recomendaciones.Contexto(2, 1, 1, 1, false), 4);
    var prestamo = new Recomendaciones.Origen(new Recomendaciones.Contexto(1, 1, 1, 2, false), 4);
    assertEquals(1, cache.obtener(rodolfo, consultas::incrementAndGet));
    assertEquals(2, cache.obtener(sofia, consultas::incrementAndGet));
    assertEquals(1, cache.obtener(rodolfo, consultas::incrementAndGet));
    assertEquals(3, cache.obtener(prestamo, consultas::incrementAndGet));
    assertEquals(1, cache.obtener(rodolfo, consultas::incrementAndGet));
    assertEquals(4, cache.obtener(sofia, consultas::incrementAndGet));
  }

  @Test
  void soloAnunciaOtraPaginaCuandoExisteUnResultadoAdicional() {
    var siguiente = Catalogo.Pagina.de(List.of(1, 2, 3), 2);
    assertTrue(siguiente.hayMas());
    assertEquals(List.of(1, 2), siguiente.items());
    assertFalse(Catalogo.Pagina.de(List.of(1, 2), 2).hayMas());
    assertFalse(Catalogo.Pagina.de(List.of(), 2).hayMas());
  }
}
