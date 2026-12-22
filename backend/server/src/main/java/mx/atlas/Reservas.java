package mx.atlas;

import static org.biblioframe.core.Db.p;
import java.util.*;
import org.biblioframe.core.*;
import org.biblioframe.circulation.CirculationService;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;

@RestController
@RequestMapping("/api/lumina/yo/reservas")
public class Reservas {
  private final CirculationService circulation;
  private final Db db;
  public Reservas(CirculationService circulation, Db db) {
    this.circulation = circulation;
    this.db = db;
  }

  @GetMapping
  public List<Map<String,Object>> pendientes(@RequestAttribute("lector") int lector) {
    return db.list("""
      SELECT r.id,w.lumina_id AS libro,w.title AS titulo,r.created_at AS fecha
      FROM reservation r JOIN patron p ON p.id=r.patron_id JOIN bf_work w ON w.id=r.work_id
      WHERE p.lumina_id=:l AND r.status='WAITING' AND w.status='PUBLISHED'
      ORDER BY r.created_at DESC
      """,p("l",lector));
  }

  @PostMapping("/{libro}")
  @Transactional
  public Map<String,Object> reservar(@RequestAttribute("lector") int lector, @PathVariable int libro) {
    var row = db.one("""
      SELECT p.id AS patron,w.id AS obra FROM patron p CROSS JOIN bf_work w
      WHERE p.lumina_id=:l AND w.lumina_id=:id AND w.status='PUBLISHED' FOR UPDATE OF p
      """,p("l",lector,"id",libro));
    Problem.require(db.count("SELECT count(*) FROM prestamos WHERE lector=:l AND libro=:b AND devolucion IS NULL",
        p("l",lector,"b",libro))==0,"Ya tienes esta obra en préstamo.");
    Problem.require(db.count("""
      SELECT count(*) FROM bf_item c JOIN bf_instance i ON i.id=c.instance_id
      WHERE i.work_id=:w AND c.status IN ('AVAILABLE','ON_LOAN')
      """,p("w",row.get("obra")))>0,"No hay ejemplares que se puedan reservar.");
    return circulation.reserve(Db.uuid(row.get("patron")),Db.uuid(row.get("obra")));
  }

  @DeleteMapping("/{id}")
  @Transactional
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  public void cancelar(@RequestAttribute("lector") int lector, @PathVariable UUID id) {
    db.one("""
       SELECT r.id FROM reservation r JOIN patron p ON p.id=r.patron_id
       WHERE r.id=:id AND p.lumina_id=:l
       """,p("id",id,"l",lector));
    circulation.cancel(id);
  }
}
