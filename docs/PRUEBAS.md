# Verificación de Lúmina Integral 1.0.0

Las pruebas que importan, prestan o modifican fichas requieren una base **desechable**. El archivo ZIP solo incluye los datos para inicializar el sistema. No incluye las bases de datos que se usaron para probarlo.

## Pruebas realizadas

| Área | Comprobación |
|---|---|
| Construcción | Instalación con ambos archivos de bloqueo de npm, compilación de los nueve módulos, portal, compilación limpia con Maven y arranque del JAR |
| Servicio | Java 21, PostgreSQL 17 y pgvector en Linux. Estado de disponibilidad HTTP y carga de datos verificados |
| Servidor | 26 pruebas Java de recomendaciones, cubiertas, catálogo, permisos, transacciones y circulación |
| Regresión funcional | 60 comprobaciones de los tres guiones de aceptación HTTP en `scripts/` |
| Portadas | Carga, vista previa, reemplazo, retiro, rechazo de imagen no válida, revisión en conflicto y ocultación de borradores |
| Circulación | Reservas por lector, denegación a otro lector, descuento de existencias, cálculo de vencimientos, devolución y consulta de historial |
| Zona horaria | Diferencia de fecha entre Pacific/Honolulu y Pacific/Kiritimati. Reportes, hora local de reserva y persistencia tras reinicio con America/Tijuana |
| Intercambio | Lectura con pymarc de MARC 21 binario y MARCXML, validación de campos adicionales y comparación de los tres grafos RDF con RDFLib |
| Corrección | Muestra original de Marc2BF y lote ficticio de dos fichas, con y sin BOM, UTF-16LE/BE, UTF-8, signos literales y subcampos. Se rechazaron entradas dañadas y se comprobó la reversión de un lote incompleto |
| Navegador | Chromium con huso de Tokio. Entrada a todos los módulos, descarga e importación de la copia corregida, portada desde Análisis en Consultas y OPAC, configuración, perfil de lector y reserva |
| Persistencia y respaldo | Reinicio sin duplicar la demo, inicio con la demo desactivada, respaldo desde la API y restauración de PostgreSQL en otra base con 32 obras, 22 lectores y 143 préstamos |
| Procesamiento | Cambio y persistencia de la preferencia desde Administración. Diez respuestas simuladas de Ollama para distinguir GPU, CPU, modelo equivocado, respuesta incompleta y memoria ausente |
| Distribución | Compose v2.39.4 validó los archivos para CPU, AMD con ROCm y Vulkan, AMD nativo en Windows, básico y NVIDIA. Los iniciadores Bash y PowerShell se probaron en Linux con las operaciones de arranque de Docker simuladas y la validación de configuración real |

Se ejecutaron Java y PostgreSQL directamente. Quedan sin prueba de ejecución el despliegue en contenedores, Windows, la descarga y el cálculo con Ollama o GPU y el envío real de correo SMTP. La prueba de corrección usó muestras de intercambio. No se utilizó una base institucional real.

## Verificar el OPAC y la cuenta en Consultas

En la instalación de pruebas con demo y las variables `BF_URL`, `ADMIN_PASSWORD` y `DEMO_PASSWORD` de la prueba HTTP, ejecuta los siguientes comandos.

```bash
python -m pip install playwright
python -m playwright install chromium
LUMINA_PRUEBAS=1 python pruebas/opac.py
LUMINA_PRUEBAS=1 python pruebas/consultas.py
```

La prueba navega como visitante, lector y administrador. Verifica pantallas de 320, 390, 768 y 1366 píxeles, menús, filtros, ficha, cita y retorno a resultados. Revisa que las peticiones del catálogo usen solo la API pública sin enviar la sesión de gestión y que una cuenta de lector que intente abrir Análisis vuelva al OPAC. La prueba HTTP comprueba además que el servidor deniegue el acceso a las operaciones internas.

La prueba de Consultas comprueba el nombre de la cuenta, el acceso a Administración según el rol, el cierre de sesión y los préstamos de Rodolfo. Simula una interrupción de la conexión en cuatro pantallas y comprueba que el aviso desaparezca al volver el servicio. En Consultas también verifica que pulsar Escape en el aviso conserve el texto de búsqueda.

## Verificar el desplazamiento continuo de Consultas

Con el cliente compilado (`cd cliente && npm ci && npm run build`) o servido por Lúmina, instala Playwright y Chromium como arriba. Ejecuta desde la raíz del proyecto:

```bash
LUMINA_SCROLL_URL=http://127.0.0.1:8091/consultas/ python pruebas/scroll_consultas.py
```

La prueba intercepta las peticiones de API con datos ficticios, sin modificar una base de datos. Comprueba la carga progresiva, fin de resultados, fallo y reintento sin bucle, cambio de filtro, búsqueda semántica, Mi lista, préstamos y recomendaciones en 1366×768 y 390×820. La prueba local del 30/12/2026 pasó en Chromium con el cliente recompilado; no equivale a una prueba del servidor o de Docker.

## Verificar el acceso de red

Con Python 3 y Docker Compose v2 ejecuta `python3 pruebas/red.py`. Comprueba las asignaciones de puertos en los seis perfiles de Compose sin iniciar contenedores ni modificar el `.env` de la instalación. Verifica que solo se publique el servicio web en instalaciones nuevas y anteriores, con puerto personalizado, acceso local e interfaces específicas.

Para probar una instalación en tu red, abre `http://IP_DEL_SERVIDOR:8091/actuator/health` desde un segundo dispositivo. Sustituye la IP y el puerto por los de tu instalación. Comprueba que se muestre `UP`, que puedas abrir el portal y que el usuario de demostración `rodolfo` llegue a **Consultas → Mis préstamos**. Para restringir el acceso al servidor, configura `IP_WEB=127.0.0.1` y ejecuta el iniciador de nuevo.

## Migración a Java 25 LTS

Los resultados históricos de arriba corresponden a Java 21. Se configura JDK 25 para nuevas compilaciones y Eclipse Temurin 25 para Docker, sin sustituir el JAR distribuido anteriormente. La compatibilidad de Spring Boot 3.5.16 con Java 25 está documentada por Spring; la compilación, pruebas y arranque con Java 25 deben comprobarse antes de dar la migración por validada.

## Repetir las pruebas de servidor

Desde la raíz, con JDK 25 y Maven 3.9, ejecuta `mvn -f backend/pom.xml test`. La integración crea un PostgreSQL temporal mediante Testcontainers si Docker está disponible. Para usar una base externa vacía con pgvector instalado configura `BF_TEST_DB_URL` (JDBC), `BF_TEST_DB_USER` y `BF_TEST_DB_PASSWORD` con las credenciales de esa base temporal.

## Repetir la aceptación HTTP

Usa una instalación nueva de pruebas con los datos de demostración. Ejecuta los comandos en Bash desde la carpeta descomprimida. Lee las claves solo de un archivo generado localmente y sin modificar. Las pruebas cambian datos. No las ejecutes en la instalación que deseas conservar.

```bash
python3 -m venv .venv
source .venv/bin/activate
python -m pip install -r pruebas/requirements.txt
export ADMIN_PASSWORD="$(sed -n 's/^ADMIN_PASSWORD=//p' .env)"
export DEMO_PASSWORD="$(sed -n 's/^DEMO_PASSWORD=//p' .env)"
export BF_URL=http://127.0.0.1:8091
LUMINA_PRUEBAS=1 python pruebas/integral.py
```

En una instalación de pruebas independiente puedes ejecutar, con las mismas variables de entorno, `python scripts/smoke.py`, `python scripts/smoke_marc.py` y `python scripts/smoke_v2.py`. Para repetir la prueba de los datos iniciales vuelve a usar una base limpia.

## Probar la reparación sin guardar datos

Usa la pantalla de **Análisis → Importar MARC 21**. Marca las opciones de corrección y conversión de marcadores. Pulsa **Corregir y revisar** y luego **Descargar .mrc corregido**.

| Archivo de `pruebas/` | Resultado esperado |
|---|---|
| `catalogo-utf16-caret.marc` | Muestra original de Marc2BF. Una ficha con 001 igual a 123 y 245 $a igual a Titulo |
| `siabuc9-simulado.iso` | Dos fichas, ocho sustituciones. Títulos «Colima y sus volcanes» y «La región del Pacífico». Se conserva el 999 local |

Si pulsas **Limpiar** antes de importar, el catálogo no cambia. La vista previa se descarta al salir de la pestaña de importación.


## Comprobar la selección del dispositivo

Con el JAR incluido, Java 25 y Python 3 ejecuta `python3 pruebas/dispositivo.py` desde la raíz. La prueba inicia un servicio HTTP temporal sobre la interfaz local y comprueba el diagnóstico del JAR. El comando `bash pruebas/contadores.sh` prueba la suma de tiempos de gráficos y cómputo de AMD con una muestra sintética, incluidos descriptores duplicados.

Estas pruebas verifican la lógica con datos simulados. Para medir una Radeon física, sigue la [guía de procesamiento](PROCESAMIENTO.md). La validación de Compose y los ensayos de los iniciadores no demuestran que exista aceleración en el equipo de destino.
