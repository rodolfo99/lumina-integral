-- Una imagen editorial es independiente de las cubiertas generadas por Lúmina.
CREATE TABLE edition_cover (
  instance_id uuid PRIMARY KEY REFERENCES bf_instance(id) ON DELETE CASCADE,
  revision uuid NOT NULL UNIQUE DEFAULT gen_random_uuid(),
  jpeg bytea NOT NULL, thumbnail bytea NOT NULL, updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE lumina_demo (
  work_id uuid PRIMARY KEY REFERENCES bf_work ON DELETE CASCADE,
  numero integer NOT NULL UNIQUE CHECK(numero BETWEEN 1 AND 32),
  titulo text NOT NULL, genero text NOT NULL
);
-- Una sola ficha por obra. Priorizar la edición con portada de mayor año y luego la última carga.
CREATE VIEW lumina_portada AS
 SELECT DISTINCT ON (i.work_id) i.work_id, i.id AS edicion, c.revision,
 '/api/public/portadas/'||i.id||'/'||c.revision AS url
 FROM bf_instance i JOIN edition_cover c ON c.instance_id=i.id
 ORDER BY i.work_id, i.publication_year DESC NULLS LAST, c.updated_at DESC, i.id;

CREATE VIEW lumina_fichas AS
 SELECT l.*,w.id AS obra,
 coalesce(c.url,p.archivo,CASE WHEN demo.numero IS NOT NULL THEN 'arte/'||demo.numero||'.webp' END) AS portada,
 (SELECT count(*) FROM bf_item e JOIN bf_instance i ON i.id=e.instance_id
   WHERE i.work_id=w.id AND e.status='AVAILABLE') AS disponibles
 FROM libros l JOIN bf_work w ON w.lumina_id=l.id AND w.status='PUBLISHED'
 LEFT JOIN lumina_portada c ON c.work_id=w.id
 LEFT JOIN portadas p ON p.libro=l.id
 LEFT JOIN lumina_demo demo ON demo.work_id=w.id AND demo.titulo=w.title;

-- Las transacciones de catálogo reconstruyen sólo el documento afectado.
CREATE FUNCTION lumina_actualizar(obra uuid) RETURNS void LANGUAGE plpgsql AS $$
DECLARE
 w bf_work%ROWTYPE;
 titulo_largo text; autores text; materia text; temas_obra text; year_edition int;
 pages int; extra text; codigos text;
BEGIN
 SELECT * INTO w FROM bf_work WHERE id=obra FOR UPDATE;
 IF NOT FOUND THEN RETURN; END IF;
 IF w.status <> 'PUBLISHED' THEN
   IF EXISTS(SELECT FROM libros WHERE id=w.lumina_id) THEN
     DELETE FROM libros WHERE id=w.lumina_id;
     UPDATE revisiones SET valor=valor+1 WHERE clave IN ('prestamos','busquedas');
   END IF;
   RETURN;
 END IF;
 titulo_largo := concat_ws(' : ',w.title,nullif(w.subtitle,''));
 SELECT string_agg(a.label,', ' ORDER BY c.role<>'aut',a.label)
 INTO autores FROM bf_contribution c JOIN bf_authority a ON a.id=c.authority_id WHERE c.work_id=w.id;
 SELECT string_agg(a.label,', ' ORDER BY a.label), min(a.label) INTO temas_obra,materia
 FROM bf_subject s JOIN bf_authority a ON a.id=s.authority_id WHERE s.work_id=w.id;
 SELECT i.publication_year,substring(i.extent from '([0-9]{1,6})[[:space:]]*(?:p[áa]?g?|p\.)')::integer
 INTO year_edition,pages FROM bf_instance i WHERE i.work_id=w.id
 ORDER BY i.publication_year DESC NULLS LAST,i.id LIMIT 1;
 SELECT string_agg(concat_ws(' ',i.title,i.publisher,i.isbn,regexp_replace(i.isbn,'[^0-9Xx]','','g')),' ' ORDER BY i.id)
 INTO codigos FROM bf_instance i WHERE i.work_id=w.id;
 SELECT concat_ws(' ',w.classification,codigos,e.series,e.issn) INTO extra
 FROM (SELECT 1) x LEFT JOIN catalog_extension e ON e.work_id=w.id;
 SELECT coalesce((SELECT d.genero FROM lumina_demo d WHERE d.work_id=w.id AND d.titulo=w.title
    AND EXISTS (SELECT FROM bf_subject s JOIN bf_authority a ON a.id=s.authority_id
     WHERE s.work_id=w.id AND a.label=d.genero)),materia,'General') INTO materia;
 -- Evitar reconstruir índices cuando se guarda una ficha sin cambios.
 IF NOT EXISTS (SELECT 1 FROM libros WHERE id=w.lumina_id) THEN
   UPDATE revisiones SET valor=valor+1 WHERE clave IN ('prestamos','busquedas');
 END IF;
 INSERT INTO libros(id,titulo,autor,genero,anio,paginas,temas,resumen)
 VALUES(w.lumina_id,titulo_largo,coalesce(autores,'Sin autor registrado'),materia,
        coalesce(year_edition,0),coalesce(pages,0),coalesce(temas_obra,''),w.summary)
 ON CONFLICT(id) DO UPDATE SET titulo=excluded.titulo,autor=excluded.autor,genero=excluded.genero,
   anio=excluded.anio,paginas=excluded.paginas,temas=excluded.temas,resumen=excluded.resumen
 WHERE (libros.titulo,libros.autor,libros.genero,libros.anio,libros.paginas,libros.temas,libros.resumen)
 IS DISTINCT FROM (excluded.titulo,excluded.autor,excluded.genero,excluded.anio,excluded.paginas,excluded.temas,excluded.resumen);
 UPDATE texto_catalogo SET contenido=lumina_limpio(concat_ws(' ',titulo_largo,materia,temas_obra,w.summary,autores,extra))
 WHERE id=w.lumina_id;
END $$;
CREATE FUNCTION lumina_modificacion() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE wid uuid;
BEGIN
 IF TG_TABLE_NAME='bf_work' THEN
   PERFORM lumina_actualizar(NEW.id);
 ELSIF TG_TABLE_NAME='bf_authority' THEN
   FOR wid IN (SELECT work_id FROM bf_contribution WHERE authority_id=NEW.id
               UNION SELECT work_id FROM bf_subject WHERE authority_id=NEW.id ORDER BY 1)
   LOOP PERFORM lumina_actualizar(wid); END LOOP;
 ELSE
   IF TG_OP='DELETE' OR (TG_OP='UPDATE' AND OLD.work_id<>NEW.work_id) THEN
     PERFORM lumina_actualizar(OLD.work_id);
   END IF;
   IF TG_OP<>'DELETE' THEN PERFORM lumina_actualizar(NEW.work_id); END IF;
 END IF;
 RETURN NULL;
END $$;
CREATE TRIGGER lumina_obra AFTER INSERT OR UPDATE OF title,subtitle,summary,classification,status
 ON bf_work FOR EACH ROW EXECUTE FUNCTION lumina_modificacion();
CREATE TRIGGER lumina_autoridad AFTER UPDATE OF label ON bf_authority FOR EACH ROW EXECUTE FUNCTION lumina_modificacion();
CREATE TRIGGER lumina_contribucion AFTER INSERT OR UPDATE OR DELETE ON bf_contribution FOR EACH ROW EXECUTE FUNCTION lumina_modificacion();
CREATE TRIGGER lumina_materia AFTER INSERT OR UPDATE OR DELETE ON bf_subject FOR EACH ROW EXECUTE FUNCTION lumina_modificacion();
CREATE TRIGGER lumina_edicion AFTER INSERT OR UPDATE OR DELETE ON bf_instance FOR EACH ROW EXECUTE FUNCTION lumina_modificacion();
CREATE TRIGGER lumina_serie AFTER INSERT OR UPDATE OR DELETE ON catalog_extension FOR EACH ROW EXECUTE FUNCTION lumina_modificacion();
SELECT lumina_actualizar(id) FROM bf_work WHERE status='PUBLISHED';
