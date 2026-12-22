package mx.atlas;

import static org.biblioframe.core.Db.p;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.biblioframe.core.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** El contenido y la miniatura forman parte del respaldo transaccional de PostgreSQL. */
@RestController
public class Cubiertas {
  private final Db db;
  public Cubiertas(Db db) { this.db = db; }

  private static BufferedImage leer(MultipartFile file) {
    if (file.isEmpty() || file.getSize()>8*1024*1024)
      throw new Problem(400, "Elige un archivo de hasta 8 MiB.");
    try (var stream=new MemoryCacheImageInputStream(file.getInputStream())) {
      var readers=ImageIO.getImageReaders(stream);
      if (!readers.hasNext()) throw new Problem(400,"El archivo no se reconoce como imagen.");
      var reader=readers.next();
      try {
        String type=reader.getFormatName().toLowerCase(Locale.ROOT);
        if (!Set.of("jpeg","png").contains(type)) throw new Problem(400,"Usa una imagen JPEG o PNG.");
        reader.setInput(stream,true,true);
        int w=reader.getWidth(0), h=reader.getHeight(0);
        if (w<1 || h<1 || w>10000 || h>10000 || (long)w*h>24000000)
          throw new Problem(400,"La portada debe tener como máximo 24 megapíxeles y 10 000 px por lado.");
        var params=reader.getDefaultReadParam();
        int sample=Math.max(1,Math.max(w,h)/2000);
        params.setSourceSubsampling(sample,sample,0,0);
        return reader.read(0,params);
      } finally { reader.dispose(); }
    } catch (IOException | IllegalArgumentException ex) {
      throw new Problem(400,"No se pudo leer la portada. Revisa el archivo JPEG o PNG.");
    }
  }

  private static byte[] jpeg(BufferedImage src,int limit) throws IOException {
    double f=Math.min(1,limit/(double)Math.max(src.getWidth(),src.getHeight()));
    int w=Math.max(1,(int)Math.round(f*src.getWidth())), h=Math.max(1,(int)Math.round(f*src.getHeight()));
    var dst=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
    var g=dst.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.drawImage(src,0,0,w,h,Color.WHITE,null);
    } finally { g.dispose(); }
    var out=new ByteArrayOutputStream();
    if(!ImageIO.write(dst,"jpeg",out)) throw new IOException("Falta el codificador JPEG");
    return out.toByteArray();
  }

  private void comprobar(UUID id,UUID revision) {
    db.one("SELECT id FROM bf_instance WHERE id=:id FOR UPDATE",p("id",id));
    var rows=db.list("SELECT revision FROM edition_cover WHERE instance_id=:id",p("id",id));
    UUID current=rows.isEmpty()?null:Db.uuid(rows.getFirst().get("revision"));
    Problem.require(Objects.equals(current,revision),"La portada cambió en otra sesión. Vuelve a abrir la ficha.");
  }

  @PostMapping("/api/catalog/instances/{id}/cover")
  @PreAuthorize("hasAnyRole('ADMIN','ANALYSIS')")
  @Transactional
  public Map<String,Object> guardar(@PathVariable UUID id, @RequestParam MultipartFile file,
      @RequestParam(required=false) UUID revision) throws IOException {
    var image=leer(file);
    byte[] full=jpeg(image,1600), small=jpeg(image,400);
    comprobar(id,revision);
    var nueva=UUID.randomUUID();
    db.update("""
      INSERT INTO edition_cover(instance_id,revision,jpeg,thumbnail) VALUES(:id,:rev,:big,:small)
      ON CONFLICT(instance_id) DO UPDATE SET revision=excluded.revision,jpeg=excluded.jpeg,
        thumbnail=excluded.thumbnail,updated_at=now()
      """,p("id",id,"rev",nueva,"big",full,"small",small));
    db.audit(revision==null?"COVER_CREATED":"COVER_CHANGED",id);
    return p("coverRevision",nueva);
  }

  @DeleteMapping("/api/catalog/instances/{id}/cover")
  @PreAuthorize("hasAnyRole('ADMIN','ANALYSIS')")
  @Transactional
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void quitar(@PathVariable UUID id,@RequestParam UUID revision) {
    comprobar(id,revision);
    db.update("DELETE FROM edition_cover WHERE instance_id=:id",p("id",id));
    db.audit("COVER_DELETED",id);
  }

  private ResponseEntity<byte[]> imagen(Map<String,Object> row) {
    return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noStore())
        .header("X-Content-Type-Options","nosniff").body((byte[])row.get("data"));
  }

  @GetMapping("/api/catalog/instances/{id}/cover")
  @PreAuthorize("hasAnyRole('ADMIN','ANALYSIS')")
  public ResponseEntity<byte[]> borrador(@PathVariable UUID id,@RequestParam UUID revision) {
    return imagen(db.one("SELECT jpeg AS data FROM edition_cover WHERE instance_id=:id AND revision=:rev",
        p("id",id,"rev",revision)));
  }

  @GetMapping("/api/public/portadas/{id}/{revision}")
  public ResponseEntity<byte[]> ver(@PathVariable UUID id,@PathVariable UUID revision,
      @RequestParam(defaultValue="false") boolean mini) {
    return imagen(db.one("""
      SELECT CASE WHEN :mini THEN c.thumbnail ELSE c.jpeg END AS data FROM edition_cover c
      JOIN bf_instance i ON i.id=c.instance_id JOIN bf_work w ON w.id=i.work_id
      WHERE c.instance_id=:id AND w.status='PUBLISHED' AND c.revision=:rev
      """,p("id",id,"rev",revision,"mini",mini)));
  }

  @GetMapping("/api/public/generadas/{id}")
  public ResponseEntity<byte[]> generada(@PathVariable int id) {
    return imagen(db.one("""
      SELECT p.imagen AS data FROM portadas p JOIN bf_work w ON w.lumina_id=p.libro
       WHERE p.libro=:id AND w.status='PUBLISHED'
      """,p("id",id)));
  }
}
