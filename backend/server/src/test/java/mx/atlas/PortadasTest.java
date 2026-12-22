package mx.atlas;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PortadasTest {
  @Test
  void cadaEjemplarTieneRutaYSemillaPropiasInclusoConTituloRepetido() {
    var una = new Portadas.Ficha(54, "Noche", "J. Pérez", "Novela", null);
    var otra = new Portadas.Ficha(310, "Noche", "J. Pérez", "Novela", null);
    assertEquals("36/54.jpg", una.ruta());
    assertNotEquals(una.ruta(), otra.ruta());
    assertNotEquals(una.semilla(), otra.semilla());
  }

  @Test
  void losDatosSoloCambianLaVersionYNoFormanParteDeLaRuta() {
    var a = new Portadas.Ficha(-2, "A/B", "Alba", "Novela", null);
    var b = new Portadas.Ficha(-2, "A/B", "Alba", "Novela", a.url());
    var c = new Portadas.Ficha(-2, "A/B", "Eva", "Novela", a.url());
    assertEquals("fe/-2.jpg", a.ruta());
    assertEquals(a.url(), b.url());
    assertEquals(a.ruta(), c.ruta());
    assertNotEquals(a.url(), c.url());
  }
}
