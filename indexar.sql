-- Se ejecuta en el contenedor db. El trabajo continúa en Spring al salir de psql.
\set ON_ERROR_STOP on
SELECT to_regclass('public.indexacion') IS NOT NULL AS preparada \gset
\if :preparada
\else
  DO $$ BEGIN RAISE EXCEPTION 'Espera a que arranque el servidor de Lúmina Integral y vuelve a ejecutar el comando.'; END $$;
\endif
SELECT :'accion'='reanudar' AS iniciar, :'accion'='pausar' AS detener, :'accion'='exacto' AS exacto \gset
\if :iniciar
  UPDATE indexacion SET activa=true,pausada=false,actualizado=now(),
    fase=CASE WHEN activa THEN fase ELSE 'solicitada' END;
  \echo 'Indexación activada en segundo plano. Consulta el avance con la opción estado.'
\elif :detener
  UPDATE indexacion SET pausada=true,actualizado=now();
  \echo 'Pausa solicitada. Terminará el lote o la construcción del índice en curso.'
\elif :exacto
  UPDATE indexacion SET activa=false,pausada=false,fase='modo exacto',actualizado=now();
  \echo 'Búsqueda exacta activada. Se conservan los índices y continúa la generación de vectores.'
\endif

\x on
SELECT CASE WHEN i.pausada THEN 'en pausa' ELSE i.fase END AS indexacion,
  i.ollama,i.modelo,i.dimension,i.listos AS vectores_preparados,
  (SELECT count(*) FROM libros) AS fichas,
  (SELECT count(*) FROM pendientes_tfidf) AS pendientes_tfidf,
  EXISTS(SELECT FROM pg_index WHERE indexrelid=to_regclass('lumina_semantico_1024') AND indisvalid) AS hnsw_valido,
  (SELECT count(*) FROM afines WHERE catalogo=(SELECT valor FROM revisiones WHERE clave='catalogo')
    AND vectores=(SELECT valor FROM revisiones WHERE clave='vectores')) AS fichas_con_similares,
  i.actualizado
FROM indexacion i;
SELECT phase AS fase_postgresql,blocks_done AS bloques_leidos,blocks_total AS bloques
FROM pg_stat_progress_create_index WHERE relid='libros'::regclass;
