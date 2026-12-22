-- Fuentes ficticias originales de Lúmina 1.5.0. Ejecutar en la transacción del primer arranque.
CREATE TEMP TABLE demo_libro (id int PRIMARY KEY, titulo text, autor text, genero text, anio int,
 paginas int, temas text, resumen text, obra uuid DEFAULT gen_random_uuid(), edicion uuid DEFAULT gen_random_uuid(),
 ejemplar uuid DEFAULT gen_random_uuid()) ON COMMIT DROP;
CREATE TEMP TABLE demo_lector (id int PRIMARY KEY, nombre text,visible boolean DEFAULT false, lector uuid DEFAULT gen_random_uuid()) ON COMMIT DROP;
-- Catálogo ficticio, con una cubierta local para cada id.
INSERT INTO demo_libro (id,titulo,autor,genero,anio,paginas,temas,resumen) VALUES
(1,'Atlas de la noche','Vera Montes','Ciencia ficción',2025,328,'astronomía, misterio, observatorio, espacio, estrellas','En un observatorio aislado, una astrónoma descubre un mapa estelar que cambia cada noche y señala un lugar que no debería existir.'),
(2,'La última órbita','Nicolás Ferrer','Ciencia ficción',2024,292,'espacio, planetas, supervivencia, astronautas','Un astronauta tiene una sola órbita para decidir entre volver a casa o seguir la señal de una colonia perdida.'),
(3,'El jardín de cobre','Amalia Ríos','Fantasía',2025,356,'botánica, misterio, autómatas, naturaleza','Un invernadero cerrado durante cien años vuelve a florecer. Entre las hojas, una mariposa mecánica custodia el secreto de una familia.'),
(4,'La memoria del agua','Inés Vidal','Novela',2023,268,'mar, memoria, viaje, familia','Tras la muerte de su abuela, una nadadora regresa al puerto donde las mujeres de su familia aprendieron a leer las corrientes.'),
(5,'Geometría del silencio','Mateo Soler','Filosofía',2024,198,'arte, arquitectura, pensamiento, contemplación','Una caminata por bibliotecas, casas y jardines para entender por qué algunos espacios nos ayudan a pensar.'),
(6,'Ecos del mañana','Lucía Vega','Ciencia ficción',2026,304,'futuro, inteligencia artificial, ciudad, memoria','En una ciudad que almacena los recuerdos, una ingeniera escucha la voz de su yo futuro entre los archivos borrados.'),
(7,'Los días del sol','Elena Mora','Novela',2022,236,'familia, verano, viajes, Mediterráneo','Tres hermanos se reúnen en una vieja casa frente al mar para la última cosecha del verano.'),
(8,'El archivo de las sombras','Tomás Arce','Misterio',2025,406,'libros, bibliotecas, secretos, archivos, historia','Un bibliotecario encuentra una ficha de préstamo a su nombre fechada dos siglos antes de su nacimiento.'),
(9,'Inteligencia artificial','Irene Campos','Tecnología',2025,382,'IA, algoritmos, redes neuronales, machine learning, Python','Una guía para explorar el aprendizaje automático, las redes neuronales y la creación de sistemas de recomendación.'),
(10,'Python para todos','Samuel Cruz','Tecnología',2024,310,'programación, Python, algoritmos, datos','Ejercicios de programación para automatizar tareas, procesar tablas y construir una aplicación de búsqueda.'),
(11,'La biblioteca infinita','Marina Solís','Fantasía',2023,368,'libros, biblioteca, magia, misterio, tiempo','Cada escalera conduce a otra biblioteca. Una aprendiz de encuadernación busca la única puerta que regresa al mundo real.'),
(12,'El arte de pensar','Gabriel Luna','Filosofía',2020,226,'filosofía, pensamiento, lógica, ética','Preguntas de la vida cotidiana para practicar el razonamiento y conversar con los filósofos clásicos.'),
(13,'Cosmos en miniatura','Clara Astrada','Ciencia',2026,215,'universo, galaxias, planetas, astronomía, espacio','Del polvo estelar al nacimiento de las galaxias, un recorrido por el universo a través de experimentos en casa.'),
(14,'Océanos de hielo','Leo Salas','Naturaleza',2025,248,'viaje, expedición, océano, clima, mar','A bordo de un rompehielos, un equipo de investigación sigue las corrientes que unen el Ártico con los trópicos.'),
(15,'La ciudad de papel','Nora Lara','Fantasía',2022,322,'libros, magia, mapas, ciudad','Una cartógrafa puede alterar las calles con cada doblez del mapa, hasta que su propio barrio desaparece.'),
(16,'Bosque adentro','Valeria Nieto','Naturaleza',2023,284,'árboles, senderismo, ecología, botánica','Un diario de caminatas por las montañas que revela los vínculos entre hongos, árboles y comunidades rurales.'),
(17,'El umbral del tiempo','Nicolás Ferrer','Ciencia ficción',2021,340,'viajes en el tiempo, universo, misterio, física','Una puerta que se abre al atardecer comunica dos épocas de un mismo planeta. El paso de vuelta tiene un precio.'),
(18,'Máquinas que aprenden','Irene Campos','Tecnología',2026,296,'machine learning, IA, Python, aprendizaje automático, datos','Cómo entrenar y evaluar modelos con datos de ejemplo, desde la clasificación hasta el filtrado colaborativo.'),
(19,'Los mapas del viento','Emilio Lago','Historia',2022,366,'navegación, cartografía, exploración, mar','Bitácoras de navegantes y mapas antiguos cuentan cómo el viento cambió las rutas comerciales del Pacífico.'),
(20,'Un mar de estrellas','Vera Montes','Novela',2024,244,'viaje, mar, astronomía, aurora, familia','Una fotógrafa navega hacia el norte siguiendo las constelaciones que su padre le enseñó a reconocer.'),
(21,'Historia de México','Julia Villar','Historia',2024,420,'México, arqueología, cultura, historia','Una mirada a las transformaciones sociales de México a través de objetos, testimonios y documentos de distintas épocas.'),
(22,'Café en Kioto','Elena Mora','Novela',2025,252,'Japón, memoria, viajes, familia','En una pequeña cafetería en Kioto, una traductora encuentra cartas que llevan décadas esperando respuesta.'),
(23,'Cartas desde Marte','Daniel León','Ciencia ficción',2023,312,'Marte, planetas, espacio, astronautas, cartas','Los mensajes de una colonia marciana tardan cada día un minuto más en llegar a la Tierra.'),
(24,'El color del tiempo','Iris Paz','Novela',2021,282,'arte, pintura, memoria, viaje','Una restauradora descubre un paisaje distinto bajo cada capa de pintura de un lienzo familiar.'),
(25,'Historia de la fe','Pablo Alba','Filosofía',2024,356,'teología, cristianismo, Biblia, patrística, religión','De las primeras comunidades cristianas al pensamiento contemporáneo, una introducción histórica a la fe y la teología.'),
(26,'Sombras de Roma','Julia Villar','Historia',2023,408,'Roma, historia antigua, imperio, cristianismo','La vida en la antigua Roma reconstruida con cartas de comerciantes, soldados y familias de las primeras comunidades cristianas.'),
(27,'Ética y algoritmos','Gabriel Luna','Filosofía',2026,232,'ética, inteligencia artificial, tecnología, datos','¿Quién responde por una decisión automatizada? Casos cotidianos para discutir el impacto de la tecnología en la sociedad.'),
(28,'Datos que cuentan','Samuel Cruz','Tecnología',2025,276,'ciencia de datos, Python, visualización, estadística, SQL','Un taller de análisis de datos que comienza con consultas SQL y termina con visualizaciones interactivas.'),
(29,'El eco de los volcanes','Leo Salas','Naturaleza',2024,240,'México, Colima, geología, volcanes','Historias de campo y ciencia para conocer el Volcán de Fuego de Colima y la vida en sus laderas.'),
(30,'El primer telescopio','Clara Astrada','Ciencia',2020,190,'astronomía, historia, estrellas, observatorio, ciencia','Los instrumentos y las personas que cambiaron nuestra forma de observar el cielo y entender los planetas.'),
(31,'El viaje de la luz','Lucía Vega','Ciencia',2025,208,'física, astronomía, óptica, universo','Un recorrido por la física de la luz desde las primeras estrellas hasta las fibras ópticas de nuestra ciudad.'),
(32,'La ruta del jaguar','Valeria Nieto','Naturaleza',2026,256,'México, selva, ecología, fauna, expedición','Un equipo de biólogos recorre los corredores de selva que conectan las últimas poblaciones de jaguares.')
ON CONFLICT (id) DO NOTHING;

INSERT INTO demo_lector (id,nombre,visible) VALUES
(1,'Rodolfo',true),(2,'Sofía',true),(3,'Mateo',true),(4,'Invitado',true)
ON CONFLICT DO NOTHING;
INSERT INTO demo_lector (id,nombre)
SELECT i, 'Lector ' || i FROM generate_series(5,22) g(i)
ON CONFLICT DO NOTHING;


INSERT INTO bf_work (id,lumina_id,title,summary,status,classification,classification_scheme)
 SELECT obra,id,titulo,resumen,'DRAFT','LUM-'||lpad(id::text,3,'0'),'LOCAL' FROM demo_libro;
INSERT INTO lumina_demo SELECT obra,id,titulo,genero FROM demo_libro;
INSERT INTO bf_instance(id,work_id,title,publication_year,publisher,publication_place,edition,extent)
 SELECT edicion,obra,titulo,anio,'Ediciones Lúmina','Colima','1ª edición',paginas||' páginas' FROM demo_libro;
INSERT INTO bf_authority(id,kind,label)
 SELECT gen_random_uuid(),'PERSON',autor FROM (SELECT DISTINCT autor FROM demo_libro) a;
INSERT INTO bf_contribution(work_id,authority_id)
 SELECT d.obra,a.id FROM demo_libro d JOIN bf_authority a ON a.label=d.autor AND a.kind='PERSON';
CREATE TEMP TABLE demo_tema ON COMMIT DROP AS
 SELECT DISTINCT obra,btrim(t) tema FROM demo_libro CROSS JOIN LATERAL unnest(string_to_array(genero||','||temas,',')) t;
INSERT INTO bf_authority(id,kind,label)
 SELECT gen_random_uuid(),'TOPIC',tema FROM (SELECT DISTINCT tema FROM demo_tema) t;
INSERT INTO bf_subject(work_id,authority_id)
 SELECT t.obra,a.id FROM demo_tema t JOIN bf_authority a ON a.label=t.tema AND a.kind='TOPIC';
INSERT INTO bf_item(id,instance_id,library_id,barcode,shelfmark)
 SELECT ejemplar,edicion,(SELECT id FROM library ORDER BY code LIMIT 1),'LUM-'||lpad(id::text,4,'0'),'LUM-'||lpad(id::text,3,'0') FROM demo_libro;
UPDATE bf_work SET status='PUBLISHED' WHERE id IN (SELECT obra FROM demo_libro);
SELECT refresh_work_search(obra) FROM demo_libro;
INSERT INTO rdf_outbox(work_id) SELECT obra FROM demo_libro ON CONFLICT DO NOTHING;
INSERT INTO patron(id,lumina_id,card_number,full_name,expires_on)
 SELECT lector,id,'LECTOR-'||lpad(id::text,3,'0'),nombre,lumina_hoy()+365 FROM demo_lector;
SELECT setval(pg_get_serial_sequence('patron','lumina_id'),(SELECT max(lumina_id) FROM patron));
-- La última entrada de cada arreglo es el préstamo más reciente.
WITH historias(lector, ids) AS (VALUES
(1, ARRAY[10,17,16,20]),
(2, ARRAY[25,12,26,7,22]),
(3, ARRAY[28,18,9,10]),
(5, ARRAY[17,20,4,2,8,6,23]),
(6, ARRAY[20,16,3,4,7,5,14,2]),
(7, ARRAY[17,20,6,2,11,3,13,5]),
(8, ARRAY[20,17,4,2,1,19,22,8]),
(9, ARRAY[16,20,3,4,5,14,32,29]),
(10, ARRAY[16,17,11,3,6,15,8,5]),
(11, ARRAY[10,17,6,9,18,28,27]),
(12, ARRAY[10,28,9,27,12,18]),
(13, ARRAY[17,6,2,23,1,13,31]),
(14, ARRAY[16,4,19,14,29,32]),
(15, ARRAY[20,22,7,24,4,15]),
(16, ARRAY[13,30,1,20,31,23,19]),
(17, ARRAY[12,25,26,21,5,8]),
(18, ARRAY[2,6,17,15,3,8,22,7]),
(19, ARRAY[16,20,17,2,6,3,5,4,11]),
(20, ARRAY[21,26,19,29,32,25,30]),
(21, ARRAY[8,11,3,15,22,24,4]),
(22, ARRAY[10,9,18,28,6,27,1])
), movimientos AS (
  SELECT lector, libro, cardinality(ids)-pos AS dias
  FROM historias CROSS JOIN LATERAL unnest(ids) WITH ORDINALITY AS u(libro,pos)
)

INSERT INTO loan(id,patron_id,item_id,checked_out_at,due_on,returned_at,fine_per_day,staff_username)
SELECT gen_random_uuid(),d.lector,l.ejemplar,now()-(m.dias*12+5)*interval '1 day',
       lumina_hoy()-(m.dias::int*12+5)+14,
       CASE WHEN m.dias=0 AND m.lector IN(1,2,3) THEN NULL ELSE now()-(m.dias*12+1)*interval '1 day' END,2,'demo'
FROM movimientos m JOIN demo_libro l ON l.id=m.libro JOIN demo_lector d ON d.id=m.lector
ORDER BY m.dias DESC,m.lector;
UPDATE bf_item SET status='ON_LOAN' WHERE id IN (SELECT item_id FROM loan WHERE returned_at IS NULL);
-- Consultas ficticias de la demo, solo al inicializar la tabla. Los lectores
-- simulados 5 a 22 conservan sus datos aunque se borre el historial de un perfil.
WITH ejemplos(lector, libro) AS (VALUES
 (1,30),(1,9),(2,19),(2,8),(3,31),(3,27),
 (5,9),(6,30),(7,8),(8,9),(9,9),(10,1),(11,18),(12,18),
 (13,27),(14,30),(15,18),(16,30),(17,3),(18,1),(19,4),(20,1),(21,6),(22,9),
 (5,1),(6,9),(7,18),(8,3),(9,18),(10,8),(11,4),(12,10),(13,9),(14,8)
)
INSERT INTO busquedas(lector, texto, semantica, fecha, resultados, libro)
SELECT e.lector, l.titulo, false,
       now() - (33 - e.libro) * interval '1 hour', ARRAY[l.id], l.id
FROM ejemplos e JOIN libros l ON l.id=e.libro
WHERE NOT EXISTS (SELECT 1 FROM busquedas)
ORDER BY e.libro, e.lector;
