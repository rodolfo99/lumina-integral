package mx.atlas;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record Libro(
    int id,
    String titulo,
    String autor,
    String genero,
    int anio,
    int paginas,
    String temas,
    String resumen,
    String portada, java.util.UUID obra, int disponibles) {
  String contenido() {
    return titulo + ". " + genero + ". " + temas + ". " + resumen;
  }
}
