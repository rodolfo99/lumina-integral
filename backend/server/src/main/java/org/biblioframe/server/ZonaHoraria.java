package org.biblioframe.server;

import static org.biblioframe.core.Db.p;
import java.time.*;
import java.util.*;
import org.biblioframe.core.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
public class ZonaHoraria {
  private final Db db;
  private final String inicial;

  public ZonaHoraria(Db db, @Value("${APP_TIMEZONE:America/Mexico_City}") String inicial) {
    this.db=db;
    this.inicial=inicial;
  }

  public void inicializar() {
    if(db.count("SELECT count(*) FROM library_clock",p())==0) {
      validar(inicial);
      db.update("INSERT INTO library_clock(zone_id) VALUES(:z) ON CONFLICT DO NOTHING",p("z",inicial));
    }
  }

  private void validar(String zona) {
    if(zona==null || !ZoneId.getAvailableZoneIds().contains(zona) ||
        db.count("SELECT count(*) FROM pg_timezone_names WHERE name=:z",p("z",zona))!=1)
      throw new Problem(400,"Selecciona una zona horaria IANA válida.");
  }

  @GetMapping("/api/public/reloj")
  public Map<String,Object> actual() {
    var zone=db.zona();
    var now=ZonedDateTime.now(zone);
    return p("zona",zone.getId(),"hora",now.toOffsetDateTime().toString(),"hoy",now.toLocalDate().toString());
  }

  @GetMapping("/api/admin/zonas")
  @PreAuthorize("hasRole('ADMIN')")
  public List<String> zonas() {
    Set<String> zonas=ZoneId.getAvailableZoneIds();
    return db.list("SELECT name FROM pg_timezone_names ORDER BY name",p()).stream()
        .map(m->m.get("name").toString()).filter(zonas::contains)
        .filter(s->s.contains("/")||s.equals("UTC")).toList();
  }

  public record Eleccion(String zona) {}
  @PutMapping("/api/admin/zona")
  @PreAuthorize("hasRole('ADMIN')")
  @Transactional
  public Map<String,Object> guardar(@RequestBody Eleccion seleccion) {
    validar(seleccion.zona());
    db.update("UPDATE library_clock SET zone_id=:z WHERE singleton",p("z",seleccion.zona()));
    db.audit("TIME_ZONE_CHANGED",seleccion.zona());
    return actual();
  }

  @GetMapping("/api/services/hora")
  @PreAuthorize("hasAnyRole('ADMIN','SERVICES')")
  public Map<String,Object> hora(@RequestParam LocalDateTime local,@RequestParam String zona) {
    var zone=db.zona();
    Problem.require(zone.getId().equals(zona),"Cambió la zona horaria. Vuelve a abrir Servicios.");
    var offsets=zone.getRules().getValidOffsets(local);
    Problem.require(offsets.size()==1,
        "La hora seleccionada no existe o es ambigua por el cambio de horario. Elige otra hora.");
    return p("instante",local.atOffset(offsets.getFirst()).toString());
  }
}
