-- Diez orígenes distribuidos por ID. Se compara con los doce vecinos exactos
-- del vector original, sin incluir la propia ficha ni las reglas de préstamo.
\set ON_ERROR_STOP on
BEGIN READ ONLY;
DO $$ BEGIN
  IF NOT EXISTS (SELECT FROM pg_index WHERE indexrelid=to_regclass('lumina_semantico_1024') AND indisvalid) THEN
    RAISE EXCEPTION 'Se necesita el índice HNSW listo. Consulta la opción estado. La demo de 32 libros usa búsqueda exacta.';
  END IF;
  IF EXISTS (SELECT FROM libros WHERE vector_dims(embedding) IS DISTINCT FROM 1024) THEN
    RAISE EXCEPTION 'Se requieren los vectores de 1024 dimensiones en todas las fichas.';
  END IF;
END $$;
SET LOCAL hnsw.ef_search=160;
WITH seleccion AS MATERIALIZED (
  SELECT DISTINCT ON(grupo) id FROM (
    SELECT id,ntile(10) OVER (ORDER BY id) AS grupo FROM libros
    WHERE vector_dims(embedding)=1024
  ) s ORDER BY grupo,mod(id,101),id
), resultados AS MATERIALIZED (
  SELECT o.id, e.ids AS exactos, a.ids AS aproximados
  FROM seleccion s JOIN libros o USING(id)
  CROSS JOIN LATERAL (
    SELECT ARRAY(
      SELECT id FROM libros WHERE id<>o.id AND vector_dims(embedding)=1024
      ORDER BY embedding <=> o.embedding,id LIMIT 12
    ) ids
  ) e
  CROSS JOIN LATERAL (
    SELECT ARRAY(
      SELECT id FROM (
        SELECT id,embedding FROM libros WHERE id<>o.id AND vector_dims(embedding)=1024
        ORDER BY embedding::halfvec(1024) <=> o.embedding::halfvec(1024) LIMIT 144
      ) vecinos ORDER BY embedding <=> o.embedding,id LIMIT 12
    ) ids
  ) a
), calidad AS MATERIALIZED (
  SELECT id,cardinality(exactos) AS esperados,
    (SELECT count(*) FROM unnest(aproximados) AS x WHERE x=ANY(exactos)) AS recuperados
  FROM resultados
)
SELECT id AS ficha,recuperados,esperados,
  round(100.0*sum(recuperados) OVER () / nullif(sum(esperados) OVER (),0),2) AS recall_global_porcentaje
FROM calidad ORDER BY id;
COMMIT;
