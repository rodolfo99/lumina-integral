# Alcance de Lúmina Integral

La [Universidad de Colima](https://siabuc.ucol.mx/) documenta los procesos de SIABUC 9 y su OPAC. Esta variante implementa los ocho módulos en una aplicación web y añade un repositorio digital. La [guía rápida de SIABUC 9](https://siabuc.ucol.mx/sitio/Descargas/Documentos/S9_GuiaRapidaSIABUC9.pdf) sirve como referencia funcional.

| Módulo | Entrada | Operaciones |
|---|---|---|
| Consultas · Lúmina | `/consultas/` | Búsqueda textual y semántica opcional, recomendaciones personales y de la comunidad, populares, títulos similares, favoritos, historial de búsquedas, disponibilidad, préstamos y reservas del lector |
| Análisis | `/analisis/` | Obras, ediciones, portadas por edición, autoridades, materias, editor MARC, importación, corrección de archivos de SIABUC 9, exportación, flujo de catalogación, materiales, revistas, suscripciones y validación SHACL |
| Adquisiciones | `/adquisiciones/` | Partidas y saldos, solicitudes, cotizaciones, adjudicación, pedidos, facturas, pagos, créditos, recepción parcial o total y donaciones |
| Préstamos | `/prestamos/` | Lectores, fotografía, importación CSV, grupos, bloqueos, credenciales, préstamos, devoluciones, renovaciones, apartados, días inhábiles, multas, atención en sala e interbibliotecaria |
| Inventario | `/inventario/` | Existencias, filtros por colección y signatura, conteo físico, faltantes, traslados y bajas con historial |
| Servicios | `/servicios/` | Registro de visitas, atenciones de referencia, equipos y espacios, reservas y periodos de uso |
| Administración | `/administracion/` | Cuentas, roles, vínculo de lector, zona horaria, selección automática de CPU o GPU, políticas, instituciones, bitácora, estadísticas, reportes y respaldos |
| OPAC | `/opac/` | Catálogo independiente sin navegación de gestión. Portadas, búsqueda, filtros, resumen, ubicación, disponibilidad y citas |
| Repositorio digital | `/repositorio/` | Colecciones, depósitos, archivos versionados, revisión, embargo, publicación y vínculo a obra BIBFRAME |

Los módulos de personal se habilitan según el rol. Cada pestaña usa una sesión de navegador. Para cambiar de cuenta utiliza **Salir**. No compartas una misma sesión de personal con lectores.

El OPAC se inicia por separado y utiliza únicamente las rutas de consulta pública. El portal muestra los módulos de gestión según los permisos de cada cuenta. Al abrir un módulo interno con una cuenta que solo tiene el permiso de lector (`QUERY`), el navegador vuelve al OPAC. El servidor verifica los permisos en la API, incluidas las operaciones de Análisis.

Las respuestas de `/api/public/catalog` y sus fichas ya no incluyen la clasificación técnica, los códigos de barras, el identificador de cada ejemplar ni las versiones de edición. Para integraciones de inventario, usa la API de gestión con los permisos correspondientes. La publicación de datos enlazados y los formatos bibliográficos se conservan por separado.

## Cómo se conectan las fichas

1. Una obra BIBFRAME identifica el contenido intelectual. Cada edición es una instancia y cada ejemplar es una unidad con código de barras. La ficha MARC vinculada a una edición conserva etiquetas, indicadores, campos repetidos y subcampos. El [perfil bibliográfico](INTERCAMBIO-2.1.md) detalla qué información alimenta cada representación.
2. El modelo relacional y el documento de intercambio se conservan en PostgreSQL. El grafo se obtiene con Apache Jena y se puede exportar en Turtle, RDF/XML o JSON-LD. La proyección RDF puede reconstruirse. El código interno de cada título en Lúmina permanece estable aunque se retire y vuelva a publicar.
3. Los cambios de título, autores, materias, ediciones y publicación actualizan el catálogo de Lúmina mediante funciones y disparadores de PostgreSQL. Los borradores y las obras retiradas quedan fuera de la consulta pública. Las cubiertas manuales se almacenan con su revisión y miniatura.
4. Las vistas de lectores y préstamos usan las mismas altas y movimientos de circulación. La pantalla de recomendaciones usa el lector autenticado. El visitante no recibe los préstamos, búsquedas ni listas de otros usuarios.
5. El servidor produce términos de búsqueda TF-IDF y puede generar vectores con Ollama. Con el modo de indexación solicitado, a partir de 1 000 títulos y vectores de 1 024 dimensiones se habilita la construcción de HNSW. Los 32 títulos de la demostración admiten el cálculo exacto.

## Límites conocidos

- El alcance se verificó con pruebas funcionales y las guías públicas. Quedan fuera las bases internas de SIABUC 8 y 9, archivos SBC, Z39.50, identificación biométrica, RFID y control del sistema operativo de estaciones de autopréstamo.
- La importación cubre fichas bibliográficas. La presencia de etiquetas 9XX no da de alta ejemplares de forma automática. El corrector necesita los terminadores y etiquetas recuperables. No puede deducir campos perdidos o reconstruir un archivo truncado.
- El mapeo es un perfil de catalogación. Quedan fuera la conversión semántica exhaustiva de la Library of Congress, la validación RDA completa y la importación de grafos RDF genéricos. La imagen de portada se administra localmente y queda en el respaldo. El intercambio bibliográfico no empaqueta la imagen.
- Los reportes usan conjuntos predefinidos y exportación CSV o HTML. Las compras se tramitan por edición. La aplicación no expide comprobantes fiscales ni realiza transacciones bancarias.
- El repositorio ofrece permisos propios, versiones y revisión. La distribución no incluye antivirus, OCR, inicio de sesión federado, OAI-PMH ni asignación externa de DOI.
