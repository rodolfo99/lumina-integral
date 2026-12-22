package mx.atlas;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;

/** Crea un original reproducible a partir de la ficha, sin peticiones de red. */
final class Ilustrador {
  private static final int ANCHO = 400, ALTO = 600;
  private static final Color PAPEL = new Color(255, 248, 225);
  private static final Color ORO = new Color(245, 208, 139);
  private final BufferedImage arte;

  Ilustrador() throws IOException {
    try (var archivo = Ilustrador.class.getResourceAsStream("/ilustraciones.jpg")) {
      arte = ImageIO.read(Objects.requireNonNull(archivo));
    }
  }

  private static int panel(String genero) {
    return switch (Tfidf.limpio(genero)) {
      case "ciencia ficcion" -> 0;
      case "novela", "narrativa", "literatura", "romance" -> 1;
      case "filosofia", "humanidades" -> 2;
      case "tecnologia", "informatica", "computacion" -> 3;
      case "naturaleza", "biologia", "ecologia" -> 4;
      case "fantasia" -> 5;
      case "ciencia", "ciencias", "fisica", "quimica" -> 6;
      case "historia", "arqueologia" -> 7;
      case "misterio", "suspenso", "policiaca" -> 8;
      default -> -1;
    };
  }

  BufferedImage dibujar(Portadas.Ficha libro) {
    var azar = new SplittableRandom(libro.semilla());
    var imagen = new BufferedImage(ANCHO, ALTO, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = imagen.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setRenderingHint(
          RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      float tono = azar.nextFloat();
      var fondo = Color.getHSBColor(tono, .63f, .18f);
      var luz = Color.getHSBColor(tono, .65f, .5f);
      g.setPaint(new GradientPaint(0, 0, luz, ANCHO, ALTO, fondo));
      g.fillRect(0, 0, ANCHO, ALTO);
      int panel = panel(libro.genero());
      int estilo = azar.nextInt(4);
      boolean arriba = estilo == 2;
      int inicio = arriba ? 234 : 0;
      firmamento(g, azar, inicio);
      if (panel < 0 || estilo == 3) {
        paisaje(g, azar, inicio, tono);
      } else {
        Shape ventana =
            switch (estilo) {
              case 0 -> new Ellipse2D.Double(40, 29, 320, 320);
              case 1 -> new RoundRectangle2D.Double(42, 22, 316, 340, 300, 300);
              default -> new Rectangle2D.Double(0, inicio, ANCHO, 366);
            };
        g.setClip(ventana);
        int lado = arte.getWidth() / 3;
        int margen = azar.nextInt(5, 35);
        int x = panel % 3 * lado + margen, y = panel / 3 * lado + margen;
        int d = lado - 2 * margen;
        boolean espejo = azar.nextBoolean();
        int borde = arriba ? 0 : 32;
        g.drawImage(
            arte,
            borde,
            inicio,
            ANCHO - borde,
            inicio + 376,
            espejo ? x + d : x,
            y,
            espejo ? x : x + d,
            y + d,
            null);
        g.setColor(new Color(luz.getRed(), luz.getGreen(), luz.getBlue(), azar.nextInt(12, 45)));
        g.fill(ventana);
        g.setClip(null);
        g.setColor(ORO);
        g.setStroke(new BasicStroke(2));
        g.draw(ventana);
      }
      // Líneas de relieve distintas para cada edición.
      int piso = inicio + 366;
      for (int capa = 0; capa < 3; capa++) {
        Path2D onda = new Path2D.Double();
        onda.moveTo(0, piso);
        double fase = azar.nextDouble(2 * Math.PI), paso = azar.nextDouble(.009, .024);
        for (int i = 0; i <= ANCHO; i += 2)
          onda.lineTo(
              i, piso - 22 + 6 * capa + 12 * Math.sin(i * paso + fase) + 4 * Math.sin(i * .04));
        onda.lineTo(ANCHO, piso + 15);
        onda.lineTo(0, piso + 15);
        onda.closePath();
        g.setColor(capa == 2 ? fondo : luz.darker());
        g.fill(onda);
        g.setColor(new Color(255, 219, 145, 145));
        g.setStroke(new BasicStroke(1));
        g.draw(onda);
      }
      int texto = arriba ? 0 : 366;
      g.setColor(fondo);
      g.fillRect(0, texto, ANCHO, 234);
      g.setColor(ORO);
      centrar(
          g,
          libro.genero().toUpperCase(Locale.ROOT),
          new Font("SansSerif", Font.BOLD, 15),
          texto + 35,
          310);
      g.setColor(PAPEL);
      titulo(g, libro.titulo(), texto + 110);
      g.setColor(ORO);
      g.drawLine(165, texto + 176, 235, texto + 176);
      centrar(g, libro.autor(), new Font("SansSerif", Font.PLAIN, 18), texto + 206, 336);
      g.setColor(new Color(250, 230, 183, 125));
      g.drawRect(10, 10, 379, 579);
      g.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 100), 17, 0, new Color(0, 0, 0, 0)));
      g.fillRect(0, 0, 17, ALTO);
      return imagen;
    } finally {
      g.dispose();
    }
  }

  private static void firmamento(Graphics2D g, SplittableRandom azar, int y) {
    for (int i = 0; i < 230; i++) {
      g.setColor(new Color(255, 243, 194, azar.nextInt(50, 215)));
      int tam = azar.nextInt(1, 4);
      g.fillOval(azar.nextInt(ANCHO), y + azar.nextInt(360), tam, tam);
    }
    g.setColor(new Color(255, 225, 150, 125));
    for (int i = 0; i < 6; i++) {
      int r = azar.nextInt(130, 260);
      g.drawArc(200 - r, y + 185 - r, 2 * r, 2 * r, azar.nextInt(360), azar.nextInt(60, 250));
    }
  }

  // Ilustración generativa para materias sin panel propio y para variar las series.
  private static void paisaje(Graphics2D g, SplittableRandom azar, int y, float tono) {
    int centro = azar.nextInt(110, 290), radio = azar.nextInt(62, 107);
    g.setPaint(new GradientPaint(0, y + 50, PAPEL, 0, y + 225, new Color(248, 134, 76)));
    g.fillOval(centro - radio, y + 152 - radio, 2 * radio, 2 * radio);
    for (int k = 0; k < 6; k++) {
      var cordillera = new Path2D.Double();
      cordillera.moveTo(0, y + 375);
      double f = azar.nextDouble(6), p = azar.nextDouble(.01, .023);
      double altura = 0;
      for (int x = 0; x <= ANCHO; x += 2) {
        altura = .91 * altura + azar.nextDouble(-4, 4);
        cordillera.lineTo(
            x, y + 174 + k * 30 + altura + 33 * Math.sin(p * x + f) + 12 * Math.cos(x * .04 + f));
      }
      cordillera.lineTo(ANCHO, y + 375);
      cordillera.closePath();
      g.setColor(Color.getHSBColor(tono + .015f * k, .47f + .04f * k, .8f - .113f * k));
      g.fill(cordillera);
    }
  }

  private static void titulo(Graphics2D g, String texto, int y) {
    String[] palabras = texto.strip().split("\\s+");
    for (int tam = 44; tam >= 18; tam -= 2) {
      Font fuente = new Font("Serif", Font.BOLD, tam);
      var metricas = g.getFontMetrics(fuente);
      int maximo = Math.min(4, 113 / (tam + 1));
      List<String> lineas = new ArrayList<>();
      String linea = "";
      boolean cabe = true;
      for (String palabra : palabras) {
        if (metricas.stringWidth(palabra) > 336) cabe = false;
        String prueba = linea.isEmpty() ? palabra : linea + " " + palabra;
        if (!linea.isEmpty() && metricas.stringWidth(prueba) > 336) {
          lineas.add(linea);
          linea = palabra;
        } else linea = prueba;
      }
      lineas.add(linea);
      if (tam > 18 && (!cabe || lineas.size() > maximo)) continue;
      if (lineas.size() > maximo) lineas.set(maximo - 1, lineas.get(maximo - 1) + "…");
      int n = Math.min(maximo, lineas.size());
      int base = y - (n - 1) * (tam + 1) / 2 + tam / 3;
      for (int i = 0; i < n; i++) centrar(g, lineas.get(i), fuente, base + i * (tam + 1), 336);
      return;
    }
  }

  private static void centrar(Graphics2D g, String texto, Font fuente, int y, int ancho) {
    g.setFont(fuente);
    var m = g.getFontMetrics();
    if (m.stringWidth(texto) > ancho) {
      int fin = Math.min(texto.length(), ancho);
      while (fin > 0 && m.stringWidth(texto.substring(0, fin) + "…") > ancho) fin--;
      texto = texto.substring(0, fin) + "…";
    }
    g.drawString(texto, (ANCHO - m.stringWidth(texto)) / 2, y);
  }
}
