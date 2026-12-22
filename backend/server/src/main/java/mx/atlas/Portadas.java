package mx.atlas;

import java.io.IOException;


import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/** Comando de mantenimiento. No expone una ruta de escritura en la web. */
public final class Portadas {
  record Ficha(int id, String titulo, String autor, String genero, String archivo) {
    String ruta() {
      return "%02x/%d.jpg".formatted(Math.floorMod(id, 256), id);
    }

    long semilla() {
      return ((long) id << 32) ^ Integer.toUnsignedLong(Objects.hash(titulo, autor, genero));
    }

    String url() {
      return "/api/public/generadas/" + id + "?v=" + Long.toUnsignedString(semilla(), 36);
    }
  }

  private final JdbcClient sql;


  private Portadas(JdbcClient sql) {
    this.sql = sql;

  }

  public static void ejecutar(String[] args) throws IOException {
    String accion = args.length == 1 ? "todas" : args[1];
    boolean ficha = accion.equals("ficha");
    if (args.length > (ficha ? 3 : 2) || (ficha && args.length != 3))
      throw new IllegalArgumentException("Indica un ID de ficha");
    try (var fuente =
        new SingleConnectionDataSource(
            System.getenv("DB_URL"),
            System.getenv("DB_USER"),
            System.getenv("DB_PASSWORD"),
            true)) {
      var sql = JdbcClient.create(fuente);
      var tarea = new Portadas(sql);
      switch (accion) {
        case "estado" -> tarea.estado();
        case "pausar" -> {
          sql.sql("UPDATE indexacion SET pausa_portadas=true").update();
          System.out.println("Pausa solicitada. Se terminará el lote de portadas actual.");
        }
        case "ficha" -> tarea.generar(Integer.parseInt(args[2]), 1);
        case "todas" -> tarea.generar(null, Integer.MAX_VALUE);
        default -> tarea.generar(null, Integer.parseInt(accion));
      }
    }
  }

  private void estado() {
    System.out.printf(
        "Portadas generadas: %d. Fichas adicionales pendientes: %d.%n",
        sql.sql("SELECT count(*) FROM portadas").query(Long.class).single(),
        sql.sql(
                "SELECT count(*) FROM libros WHERE id NOT BETWEEN 1 AND 32 AND NOT EXISTS(SELECT"
                    + " FROM portadas WHERE libro=id)")
            .query(Long.class)
            .single());
  }

  private void generar(Integer id, int limite) throws IOException {
    if (limite < 1) throw new IllegalArgumentException("La cantidad debe ser positiva.");
    if (!sql.sql("SELECT pg_try_advisory_lock(150,2)").query(Boolean.class).single())
      throw new IllegalStateException("Ya hay un generador de portadas en ejecución.");
    // El bloqueo se libera al cerrar la conexión, también si se interrumpe el proceso.

    var ilustrador = new Ilustrador();
    sql.sql("UPDATE indexacion SET pausa_portadas=false").update();
    int nuevas = 0;
    long cursor = (long) Integer.MIN_VALUE - 1;
    ImageIO.setUseCache(false);
    while (nuevas < limite
        && !sql.sql("SELECT pausa_portadas FROM indexacion").query(Boolean.class).single()) {
      var lote =
          sql.sql(
                  """
                  SELECT id,titulo,autor,genero,archivo FROM libros LEFT JOIN portadas ON libro=id WHERE
                  """
                      + (id == null ? "id>? AND id NOT BETWEEN 1 AND 32" : "id=?")
                      + " ORDER BY id LIMIT 64")
              .param(id == null ? cursor : id.longValue())
              .query(Ficha.class)
              .list();
      if (lote.isEmpty()) {
        if (id != null) throw new IllegalArgumentException("No existe la ficha " + id);
        break;
      }
      for (var libro : lote) {
        cursor = libro.id();

        if (libro.url().equals(libro.archivo())) continue;
        if (guardar(ilustrador, libro)) {
          nuevas++;
          if (nuevas % 100 == 0)
            System.out.printf("Guardadas %d. Última ficha %d%n", nuevas, libro.id());
          if (nuevas == limite) break;
        }
      }
      if (id != null) break;
    }
    System.out.printf("Nuevas portadas guardadas: %d%n", nuevas);
    estado();
  }

  private boolean guardar(Ilustrador ilustrador, Ficha libro) throws IOException {
    var bytes = new java.io.ByteArrayOutputStream();
    if (!ImageIO.write(ilustrador.dibujar(libro), "jpeg", bytes))
      throw new IOException("JPEG no disponible");
    return sql.sql("""
           WITH actual AS (SELECT id FROM libros WHERE id=? AND titulo=? AND autor=? AND genero=? FOR SHARE)
           INSERT INTO portadas(libro,archivo,imagen) SELECT id,?,? FROM actual
           ON CONFLICT(libro) DO UPDATE SET archivo=excluded.archivo,imagen=excluded.imagen
           """)
        .params(libro.id(), libro.titulo(), libro.autor(), libro.genero(), libro.url(), bytes.toByteArray())
        .update() == 1;
  }
}
