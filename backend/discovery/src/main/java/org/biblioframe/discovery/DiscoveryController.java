package org.biblioframe.discovery;

import static org.biblioframe.core.Db.p;

import java.util.*;
import org.biblioframe.core.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/public")
public class DiscoveryController {
  private final Db db;
  private static final String COVER = """
      coalesce((SELECT url FROM lumina_portada WHERE work_id=w.id),
               (SELECT archivo FROM portadas WHERE libro=w.lumina_id),
               (SELECT '/consultas/arte/'||numero||'.webp' FROM lumina_demo
                WHERE work_id=w.id AND titulo=w.title))
      """;

  public DiscoveryController(Db db) {
    this.db = db;
  }

  @GetMapping("/catalog")
  public Map<String, Object> search(
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "") String language,
      @RequestParam(defaultValue = "") String author,
      @RequestParam(defaultValue = "") String isbn,
      @RequestParam(defaultValue = "") String subject,
      @RequestParam(defaultValue = "") String material,
      @RequestParam(required = false) UUID libraryId,
      @RequestParam(defaultValue = "") String publisher,
      @RequestParam(defaultValue = "false") boolean available,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    if (q.length() > 300 || author.length() > 300 || isbn.length() > 30 || subject.length() > 300)
      throw new Problem(400, "Consulta demasiado larga");
    String where =
        """
 FROM bf_work w WHERE w.status='PUBLISHED'
 AND (:q='' OR w.search_vector @@ websearch_to_tsquery('spanish',:q) OR w.title ILIKE :like)
 AND (:allLibraries OR EXISTS(SELECT 1 FROM bf_instance i JOIN bf_item c ON c.instance_id=i.id WHERE i.work_id=w.id AND c.library_id=:library AND c.status<>'WITHDRAWN'))
 AND (:material='' OR coalesce((SELECT e.material FROM catalog_extension e WHERE e.work_id=w.id),'BOOK')=:material)
 AND (:publisher='' OR EXISTS(SELECT 1 FROM bf_instance i WHERE i.work_id=w.id AND i.publisher ILIKE :plike))
 AND (:language='' OR w.language=:language)
 AND (:author='' OR EXISTS(SELECT 1 FROM bf_contribution c JOIN bf_authority a ON a.id=c.authority_id WHERE c.work_id=w.id AND a.label ILIKE :alike))
 AND (:isbn='' OR EXISTS(SELECT 1 FROM bf_instance i WHERE i.work_id=w.id AND i.isbn ILIKE :ilike))
 AND (:subject='' OR EXISTS(SELECT 1 FROM bf_subject s JOIN bf_authority a ON a.id=s.authority_id WHERE s.work_id=w.id AND a.label ILIKE :slike))
 AND (NOT :available OR EXISTS(SELECT 1 FROM bf_item c JOIN bf_instance i ON i.id=c.instance_id WHERE i.work_id=w.id AND c.status='AVAILABLE' AND (:allLibraries OR c.library_id=:library)))
""";
    return db.page(
        """
SELECT w.id,w.title,w.subtitle,w.language,
 %s AS portada,
(SELECT string_agg(a.label,'; ' ORDER BY a.label) FROM bf_contribution c JOIN bf_authority a ON a.id=c.authority_id WHERE c.work_id=w.id) AS authors,
(SELECT count(*) FROM bf_item c JOIN bf_instance i ON i.id=c.instance_id WHERE i.work_id=w.id AND c.status='AVAILABLE' AND (:allLibraries OR c.library_id=:library)) AS available
""".formatted(COVER)
            + where
            + " ORDER BY ts_rank(w.search_vector,websearch_to_tsquery('spanish',:q))"
            + " DESC,w.title,w.id",
        "SELECT count(*)" + where,
        p(
            "q",
            q,
            "like",
            "%" + q + "%",
            "language",
            language,
            "author",
            author,
            "alike",
            "%" + author + "%",
            "isbn",
            isbn,
            "ilike",
            "%" + isbn + "%",
            "subject",
            subject,
            "slike",
            "%" + subject + "%",
            "available",
            available,
            "allLibraries",
            libraryId == null,
            "library",
            libraryId == null ? new UUID(0, 0) : libraryId,
            "material",
            material,
            "publisher",
            publisher,
            "plike",
            "%" + publisher + "%"),
        page,
        size);
  }

  @GetMapping("/catalog/{id}")
  public Map<String, Object> detail(@PathVariable UUID id) {
    var w =
        db.one(
            "SELECT w.id,w.title,w.subtitle,w.language,w.summary," + COVER
                + " AS portada FROM bf_work w WHERE w.id=:id AND w.status='PUBLISHED'",
            p("id", id));
    w.put(
        "contributions",
        db.list(
            "SELECT DISTINCT a.label FROM bf_contribution c JOIN bf_authority a"
                + " ON a.id=c.authority_id WHERE c.work_id=:id ORDER BY a.label",
            p("id", id)));
    w.put(
        "subjects",
        db.list(
            "SELECT DISTINCT a.label FROM bf_subject s JOIN bf_authority a ON"
                + " a.id=s.authority_id WHERE s.work_id=:id ORDER BY a.label",
            p("id", id)));
    var editions =
        db.list(
            "SELECT i.id,i.title,i.isbn,i.publisher,i.publication_place,i.publication_year,"
                + " i.edition,i.extent,c.revision AS cover_revision FROM bf_instance i"
                + " LEFT JOIN edition_cover c ON c.instance_id=i.id WHERE i.work_id=:id"
                + " ORDER BY i.publication_year DESC NULLS LAST,i.id",
            p("id", id));
    for (var edition : editions)
      edition.put(
          "items",
          db.list(
              "SELECT c.shelfmark,c.status,l.name AS library_name FROM bf_item c"
                  + " JOIN library l ON l.id=c.library_id WHERE c.instance_id=:id AND"
                  + " c.status<>'WITHDRAWN' ORDER BY l.name,c.shelfmark,c.status",
              p("id", edition.get("id"))));
    w.put("instances", editions);
    return w;
  }
}
