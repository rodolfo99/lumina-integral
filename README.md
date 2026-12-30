# Lúmina Integral 1.0.0 · Catálogo público para lectores

Sistema bibliotecario para instalación local. Integra el catálogo y los procesos de BiblioFrame 2.1 con el buscador y el recomendador de Lúmina 1.5.0. **Consultas abre Lúmina**. Las fichas se capturan una sola vez en Análisis. Al publicarlas, sus datos y portadas aparecen en Lúmina y en el OPAC.

Es una variante independiente. Sus volúmenes, puerto web y base de datos se separan de los de Lúmina y BiblioFrame. La primera instalación incluye la demostración. No conecta con instalaciones locales previas ni copia sus cuentas o datos particulares.

## Catálogo para lectores

Comparte la ruta [`/opac/`](http://localhost:8091/opac/) con los lectores, usando la dirección de tu servidor. Muestra solo títulos publicados y abre sin iniciar sesión. La misma vista se presenta a visitantes, lectores y personal. El OPAC no incluye enlaces a módulos internos ni envía el token del personal.

- Busca por título, autor o tema. Usa **Solo disponibles** o abre **Filtros** para elegir biblioteca, idioma, material, ISBN o editorial.
- Toca una portada para ver el resumen, la biblioteca, la ubicación en estante y la disponibilidad. **Datos de la edición** y **Cómo citar esta obra** se despliegan cuando los necesitas.
- Para recomendaciones, reservas o préstamos personales, entra en [Lúmina](http://localhost:8091/consultas/) desde el portal. El personal autorizado mantiene la captura y exportación de MARC 21 y BIBFRAME en **Análisis**.

## Actualizar una instalación existente

En una copia de Git ejecuta `git pull --ff-only` y luego `bash iniciar.sh` en Ubuntu o `iniciar.bat` en Windows. Si usaste un ZIP, extrae el proyecto completo actualizado y conserva tu archivo oculto `.env` y los volúmenes de Docker. El iniciador reconoce el JAR de la distribución anterior y conserva los ejecutables compilados por tu cuenta. Si utilizas una compilación propia, vuelve a compilar antes de iniciar. La actualización mantiene el acervo y las cuentas.

## Primer arranque

Clona el repositorio o extrae todo el ZIP. Se requiere Docker con Compose v2 que admita `up --wait` y acceso a Internet para descargar las imágenes iniciales. El iniciador reúne las partes de `distribucion/` en `dist/lumina-integral.jar` y verifica su SHA-256. El ejecutable incluye el portal y los nueve módulos web. Para iniciar no hay que instalar Java, Node.js, Maven ni un modelo de IA en el equipo.

En Ubuntu puedes arrancar directamente desde GitHub con estos comandos.

```bash
git clone https://github.com/rodolfo99/lumina-integral.git
cd lumina-integral
bash iniciar.sh
```

En Windows, abre la carpeta del proyecto y ejecuta `iniciar.bat`. Si solo necesitas preparar el JAR local, usa `bash scripts/preparar-jar.sh` o ejecuta `./scripts/preparar-jar.ps1` en PowerShell. Una compilación local tiene prioridad sobre la distribución incluida.

| Acción | Ubuntu o Linux | Windows con Docker Desktop |
|---|---|---|
| Aplicar la preferencia guardada, inicialmente Automático | `bash iniciar.sh` | `iniciar.bat` |
| Probar AMD, NVIDIA y finalmente CPU | `bash iniciar.sh auto` | `iniciar.bat auto` |
| Dar prioridad a Radeon | `bash iniciar.sh amd` | `iniciar.bat amd` |
| Dar prioridad a NVIDIA | `bash iniciar.sh nvidia` | `iniciar.bat nvidia` |
| Usar Ollama con CPU | `bash iniciar.sh cpu` | `iniciar.bat cpu` |
| Iniciar sin Ollama administrado | `bash iniciar.sh base` | `iniciar.bat base` |
| Detener conservando los datos | `bash detener.sh` | `detener.bat` |

1. Ejecuta el iniciador desde esta carpeta. Si no se detecta ni se verifica una GPU compatible, el iniciador automático usa la CPU. En la primera ejecución puede descargar el modelo.
2. Abre [Lúmina Integral](http://localhost:8091/). Puedes entrar directamente a [Consultas](http://localhost:8091/consultas/) o al [OPAC](http://localhost:8091/opac/) como visitante.
3. Consulta el archivo oculto `.env` generado en la carpeta del proyecto. El administrador se llama `admin` y su contraseña inicial está en `ADMIN_PASSWORD`. Los cuatro perfiles de prueba usan la clave inicial de `DEMO_PASSWORD`. La contraseña de PostgreSQL es diferente.
4. Entra como `admin` para abrir [Análisis](http://localhost:8091/analisis/) o [Administración](http://localhost:8091/administracion/). Cierra sesión y entra como `rodolfo` para probar las recomendaciones personales.

Para entrar como lector, pulsa **Iniciar sesión**, escribe `rodolfo` en minúsculas y usa la clave inicial de `DEMO_PASSWORD`. En Ubuntu puedes consultarla en privado con `grep '^DEMO_PASSWORD=' .env` desde la carpeta de instalación. Copia solo lo que sigue al signo igual. Al entrar verás las recomendaciones en Consultas. Si cambiaste la contraseña en la aplicación, usa la nueva. Conserva tu archivo `.env` en privado.

## Tu cuenta en Lúmina

En Consultas, Explorar, los resultados de búsqueda, **Ver todo**, Mi lista, Mis préstamos y las filas de recomendaciones por préstamo cargan la siguiente página automáticamente al acercarte al final. Si una petición falla, aparece un botón para reintentar. La búsqueda por significado conserva el límite de su API.

En [Consultas](http://localhost:8091/consultas/), abre el menú de la esquina superior derecha. Al entrar con `admin` se muestra **Administrador** y, en pantallas pequeñas, **Admin**. El menú identifica la cuenta con su nombre de usuario y ofrece acceso directo a **Administración** solo si cuenta con ese permiso. El catálogo público se mantiene independiente.

Puedes entrar como administrador sin matrícula. Para utilizar reservas, historial y listas personales, registra tu propia matrícula en Préstamos y vincúlala a tu cuenta desde **Administración → Usuarios y permisos**.

## Al detener el servidor

El contenedor `servidor` aloja la web y la API. Desde la carpeta del proyecto utiliza `bash detener.sh` en Linux o `detener.bat` en Windows. Se conservan los datos. En Linux, el script comprueba si quedan servicios activos y, si dispone de `ss` y del puerto publicado, avisa cuando otro proceso sigue escuchando en él.

Una pestaña ya abierta conserva la página en memoria. Las pestañas visibles de esta versión comprueban la disponibilidad del servidor cada diez segundos. Tras dos fallos consecutivos aparece **Sin conexión con Lúmina** y se bloquea el uso de la pantalla. Al recuperar la conexión, el aviso se cierra sin recargar ni enviar formularios pendientes. Si actualizaste desde una versión anterior, recarga una vez las pestañas abiertas con el servidor encendido.

Si al recargar después de detener Docker todavía recibes una página, verifica la dirección y el puerto del navegador. En Ubuntu puedes consultar qué proceso escucha en el puerto predeterminado con `sudo ss -ltnp 'sport = :8091'`. Un servidor de desarrollo iniciado por separado con `npm start` se detiene con Ctrl+C en su propia terminal.

## Si el servidor no puede leer el JAR

Si el primer ZIP del OPAC muestra `unhealthy` y el registro contiene `Unable to access jarfile /app/app.jar`, actualiza el proyecto con esta revisión. La imagen nueva asigna al grupo del servidor permiso de lectura sobre el ejecutable y comprueba el acceso durante la construcción, incluso cuando Linux crea el archivo local con permisos `0600`.

Conserva tu carpeta y el archivo oculto `.env`. Si instalaste desde el ZIP del OPAC, puedes copiar solo el `Dockerfile` corregido en la misma carpeta y volver a ejecutar `bash iniciar.sh`. El iniciador reconstruye la imagen. En Windows ejecuta `iniciar.bat`. No hace falta borrar contenedores ni volúmenes.

Para consultar el registro o verificar que el servicio ya responde, ejecuta desde la carpeta del proyecto los siguientes comandos. Ajusta el puerto si cambiaste `PUERTO_WEB`.

```bash
docker compose logs --tail 60 servidor
curl -fsS http://localhost:8091/actuator/health/readiness
```

Cuando el servidor está listo, el campo `status` muestra `UP`. Si aparece un error distinto en el registro, conserva el `.env` y los volúmenes mientras lo diagnosticas.

## Si PostgreSQL rechaza la contraseña de lumina (28P01)

Al extraer el ZIP en otra carpeta, el iniciador genera nuevas claves si falta el archivo oculto `.env`. El volumen `acervo` conserva la contraseña original de PostgreSQL. Docker puede mostrar la base como `Healthy` aunque la aplicación tenga una contraseña incorrecta. El iniciador ahora comprueba el acceso por TCP con una consulta antes de iniciar Ollama. Si falla, se detiene sin modificar la contraseña.

1. Si conservas la carpeta original, aplica la actualización allí y ejecuta `bash iniciar.sh cpu` o `iniciar.bat cpu`. También puedes guardar una copia privada del `.env` nuevo y recuperar el original en la carpeta actual. Conserva el volumen y mantén ambos archivos en privado.
2. Si perdiste el archivo original y quieres usar la clave del `.env` actual, ejecuta **una vez** `bash iniciar.sh cpu --sincronizar-db` en Linux o `iniciar.bat cpu --sincronizar-db` en Windows. Usa la carpeta que contiene el `.env` que vas a conservar. Debe existir antes de ejecutar esta opción y `DB_PASSWORD` debe estar sin definir en la terminal.
3. Comprueba que [el servidor está listo](http://localhost:8091/actuator/health/readiness). Cuando veas `UP`, puedes ejecutar `bash iniciar.sh amd` para probar la Radeon o `bash iniciar.sh` para usar la preferencia guardada.

La sincronización solo cambia la contraseña del rol de PostgreSQL `lumina` si la base rechaza la clave configurada. Usa el acceso local del contenedor `db` y comprueba de nuevo la conexión de red. Si ese acceso local está restringido, recupera el `.env` original o consulta al administrador de PostgreSQL. Los clientes externos que utilicen ese rol necesitarán la nueva clave. Se conservan las fichas, los préstamos y las contraseñas de las cuentas web existentes. Evita `docker compose down -v`, que elimina los volúmenes.

## Acceso desde celulares y otras computadoras

Docker publica el portal, los nueve módulos y la API en el puerto **8091** de todas las interfaces de red por defecto. Cualquier equipo que pueda llegar a ese puerto puede abrir el sitio. Los usuarios y permisos siguen vigentes. PostgreSQL y Ollama en Docker se mantienen en la red interna.

1. Si instalaste con Git, ejecuta `git pull --ff-only` desde la carpeta de Lúmina Integral. Si tienes la distribución anterior en ZIP, basta con actualizar el archivo `compose.yaml` desde este repositorio para activar el acceso de red. Conserva tu `.env` y los volúmenes.
2. Ejecuta `bash iniciar.sh` en Linux o `iniciar.bat` en Windows para aplicar el cambio. Funciona también con un `.env` anterior sin `IP_WEB`.
3. El iniciador intenta mostrar los enlaces de red disponibles. Si necesitas consultar la IP local de la computadora que ejecuta Docker, usa `hostname -I` en Ubuntu o `ipconfig` en Windows. Elige la dirección de la conexión Wi-Fi o Ethernet que comparte la red con el celular.
4. Si la IP es `192.168.1.50`, abre `http://192.168.1.50:8091/` en el celular o `http://192.168.1.50:8091/consultas/` para ir a Lúmina. Sustituye la IP del ejemplo por la de tu servidor. En el celular, `localhost` apunta al propio celular.

Para comprobar la conexión abre `/actuator/health` en esa misma dirección. Si el sitio solo abre en el servidor, comprueba que el cortafuegos permita el puerto TCP elegido y que la red permita la comunicación entre los equipos. El iniciador no cambia el cortafuegos ni el router. La instalación usa HTTP. Para acceso por Internet utiliza HTTPS y cuentas individuales o una VPN.

Para volver al acceso local, establece `IP_WEB=127.0.0.1` en `.env` y ejecuta el iniciador. Para habilitar todas las interfaces nuevamente deja `IP_WEB=` vacío. Si compartes registros BIBFRAME, configura `BASE_URI` con una dirección estable de la biblioteca, por ejemplo `https://biblioteca.example.org/api/public/resources/`. Esta variable identifica los recursos RDF y es independiente de la IP de escucha.

## Puertos y direcciones

En el servidor puedes usar los enlaces de la tabla. En otro equipo sustituye `localhost` por la IP o el nombre del servidor. La última columna solo se usa al ejecutar Angular por separado durante el desarrollo.

| Módulo | Dirección con Docker | Puerto de desarrollo Angular |
|---|---|---:|
| Portal | [http://localhost:8091/](http://localhost:8091/) | — |
| Lúmina · Consultas | [http://localhost:8091/consultas/](http://localhost:8091/consultas/) | 4200 |
| Análisis | [http://localhost:8091/analisis/](http://localhost:8091/analisis/) | 4201 |
| Inventario | [http://localhost:8091/inventario/](http://localhost:8091/inventario/) | 4202 |
| Préstamos | [http://localhost:8091/prestamos/](http://localhost:8091/prestamos/) | 4203 |
| Administración | [http://localhost:8091/administracion/](http://localhost:8091/administracion/) | 4205 |
| Adquisiciones | [http://localhost:8091/adquisiciones/](http://localhost:8091/adquisiciones/) | 4206 |
| Servicios | [http://localhost:8091/servicios/](http://localhost:8091/servicios/) | 4207 |
| Repositorio digital | [http://localhost:8091/repositorio/](http://localhost:8091/repositorio/) | 4208 |
| OPAC público | [http://localhost:8091/opac/](http://localhost:8091/opac/) | 4209 |

Docker redirige el puerto web a Spring Boot en `servidor:8080`. PostgreSQL usa `db:5432` y Ollama en contenedor usa `ollama:11434`. Estos tres puertos internos no se publican por separado. La instancia nativa de Ollama para AMD en Windows usa el puerto local `11436`, configurable con `PUERTO_OLLAMA_AMD`.

Si el 8091 ya está ocupado, cambia `PUERTO_WEB` en `.env` y ajusta `BASE_URI` al mismo puerto antes de ejecutar el iniciador. Por ejemplo, para usar el 8092 elige `PUERTO_WEB=8092` y `BASE_URI=http://localhost:8092/api/public/resources/`. El enlace de estado es [http://localhost:8091/actuator/health](http://localhost:8091/actuator/health) con el puerto predeterminado.

## Qué incluye la demo

| Datos de Lúmina | Cantidad inicial |
|---|---:|
| Títulos publicados con sus portadas originales | 32 |
| Ediciones y ejemplares | 32 de cada uno |
| Lectores con historial de prueba | 22 |
| Préstamos históricos y activos | 143 en total, 3 abiertos |
| Búsquedas guardadas | 34 |

Los perfiles `rodolfo`, `sofia`, `mateo` e `invitado` se vinculan a lectores distintos. El historial de cada uno se muestra al iniciar sesión. El catálogo público se puede consultar sin cuenta. Para crear un acceso de lector, registra su matrícula en Préstamos y vincúlala a un usuario con permiso de Consulta en **Administración → Usuarios y permisos**.

Los iniciadores crean el proyecto Docker `lumina-integral`. La demostración se carga una sola vez en una base sin obras ni lectores. Para una instalación limpia sin demo, crea `.env` a partir de `.env.example` antes del primer arranque, completa las tres claves y usa `DEMO_DATA=false`. No borres los volúmenes para actualizar o reiniciar. Cambiar esta variable no elimina datos existentes.

## Probar la importación de SIABUC 9

1. En **Análisis → Importar MARC 21**, selecciona tu archivo ISO 2709 o la muestra ficticia [siabuc9-simulado.iso](pruebas/siabuc9-simulado.iso).
2. Activa **Corregir archivo MARC 21 de SIABUC 9**. Si el archivo usa `^a`, `^b` u otros marcadores de subcampo, activa también **Convertir**. Para la muestra activa las dos opciones. Si el signo forma parte del contenido, deja la segunda casilla desactivada.
3. Pulsa **Corregir y revisar**. Comprueba la codificación, el número de registros y los primeros títulos. Con la muestra se recuperan dos fichas y se convierten ocho marcadores. Hasta aquí el catálogo permanece intacto.
4. Usa **Descargar .mrc corregido** para guardar la copia o **Importar copia corregida** para crear los borradores. Puedes hacer ambas cosas. El archivo de entrada se conserva en tu equipo.
5. En **Obras y ediciones**, revisa el resultado con **Editar MARC** o con la ficha BIBFRAME. Agrega ejemplares y publica la obra cuando esté lista.

El corrector adapta el servicio del repositorio [Marc2BF](https://github.com/rodolfo99/Marc2BF). Admite UTF-8 y UTF-16LE/BE y reconstruye longitudes y posiciones en bytes, cabecera y directorio. Para MARCXML, MARC-8 o un MARC ya válido usa la importación normal. Cada lote acepta hasta 500 fichas y 5 MiB. La importación omite los ISBN iguales ya existentes. Un registro sin 245 $a impide guardar el lote completo. Conserva por separado tu exportación original para cualquier revisión posterior.

## Cubiertas y reloj

- En **Análisis → Obras y ediciones**, busca el título y pulsa **Portada**. Selecciona la edición, elige un JPG o PNG, revisa la vista previa y pulsa **Guardar portada**. Puedes reemplazarla o quitarla. Los archivos admiten hasta 8 MiB y 24 megapíxeles. El sistema genera una versión JPEG y una miniatura. En una obra con varias portadas prevalece la edición de mayor año, con la última carga como desempate. Solo las obras publicadas exponen sus imágenes al público.
- En **Administración → Configuración → Zona horaria de la biblioteca**, elige una zona y pulsa **Guardar zona horaria**. La inicial es `America/Mexico_City` para Colima. El cambio queda en PostgreSQL. Afecta a préstamos nuevos, reservas, reportes y programación de respaldos. Los vencimientos asignados mantienen su fecha. Recarga las pestañas que estaban abiertas. `APP_TIMEZONE` establece la configuración inicial.

## Recomendaciones y mantenimiento

La búsqueda de texto y el recomendador funcionan sin Ollama. Al activar el perfil de IA se solicita el modelo `qwen3-embedding:0.6b` en el volumen local de Ollama. La generación de vectores puede continuar mientras se consulta el catálogo. Con 32 libros el cálculo exacto es suficiente y no se espera un índice HNSW. Selecciona el dispositivo en **Administración → Configuración → Procesamiento de recomendaciones**. Guarda el modo y ejecuta otra vez el iniciador sin argumentos. Cuando no haya una GPU utilizable se activará la CPU. El modo básico respeta una `OLLAMA_URL` externa si la configuraste.

En Ubuntu usa `bash comprobar-amd.sh` para ver la memoria de GPU asignada al modelo y, cuando el controlador lo permita, la actividad de los procesos de Ollama. Consulta la [guía de detección y diagnóstico](docs/PROCESAMIENTO.md) para los requisitos de ROCm, Vulkan y Windows.

| Tarea | Comando en Linux |
|---|---|
| Estado del servicio y diagnóstico | `docker compose ps` y `docker compose logs --tail=100 servidor` |
| Solicitar indexación y consultar avance | `bash indexar.sh` y `bash indexar.sh estado` |
| Pausar o usar búsqueda exacta | `bash indexar.sh pausar` y `bash indexar.sh exacto` |
| Generar cubiertas para títulos adicionales | `bash portadas.sh` |
| Revisar el generador | `bash portadas.sh estado` |

En Windows utiliza los archivos `.bat` del mismo nombre. Las portadas manuales tienen prioridad sobre las generadas. El generador por lotes excluye los 32 títulos originales de la demo.

El volumen `acervo` contiene PostgreSQL, con las imágenes de ficha, los registros MARC, los préstamos y las preferencias. El volumen `archivos` conserva los objetos del repositorio, el índice RDF y los respaldos. En **Administración** puedes solicitar y descargar un respaldo con `database.dump` y los archivos del repositorio. El índice RDF es reconstruible a partir de la base. Guarda las copias también fuera del equipo. La variable `BACKUP_CRON` acepta seis campos Spring en la zona configurada, por ejemplo `0 0 2 * * *`. El valor `-` desactiva la programación.

## Código, alcance y pruebas

El servidor en Docker utiliza Eclipse Temurin 25 LTS (Java 25). El JAR de `distribucion/` se conserva de la compilación anterior con Java 21; Java 25 puede ejecutar ese bytecode. Para reconstruir con Java 25 instala JDK 25, Maven 3.9 y Node.js 24 con npm. Ejecuta `bash compilar.sh` o `compilar.bat`. El script usa las dependencias fijadas en ambos archivos de bloqueo, compila los módulos, reúne la web y crea `dist/lumina-integral.jar`. Vuelve a ejecutar el iniciador para incorporar el JAR. Las pruebas se ejecutan por separado.

- [Módulos, arquitectura y límites](docs/MODULOS.md)
- [Perfil de intercambio MARC 21 y BIBFRAME](docs/INTERCAMBIO-2.1.md)
- [Pruebas y comprobaciones reproducibles](docs/PRUEBAS.md)
- [Procedencia y licencias](NOTICE.md)

La distribución es independiente de SIABUC. El perfil bibliográfico cubre los campos documentados y conserva campos MARC adicionales. La importación se realiza mediante archivos de intercambio. No migra directamente bases nativas de SIABUC, archivos SBC, cuentas, movimientos ni ejemplares codificados en campos locales.
