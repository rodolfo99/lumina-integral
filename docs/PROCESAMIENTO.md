# CPU y GPU para las recomendaciones

Este ajuste selecciona dónde ejecuta Ollama el modelo de vectores. La web, la catalogación, las consultas SQL y las portadas generadas siguen usando el procesador. El catálogo y los vectores ya guardados permanecen en PostgreSQL al cambiar de modo.

## Elección automática

En una instalación nueva ejecuta `bash iniciar.sh`. El iniciador consulta la preferencia de **Administración → Configuración → Procesamiento de recomendaciones**. El valor inicial es **Automático**.

| Preferencia | Orden de intento | Ubuntu | Windows |
|---|---|---|---|
| Automático | AMD, NVIDIA, CPU | `bash iniciar.sh auto` | `iniciar.bat auto` |
| GPU AMD | AMD, NVIDIA, CPU | `bash iniciar.sh amd` | `iniciar.bat amd` |
| GPU NVIDIA | NVIDIA, AMD, CPU | `bash iniciar.sh nvidia` | `iniciar.bat nvidia` |
| CPU | Solo CPU con Ollama | `bash iniciar.sh cpu` | `iniciar.bat cpu` |
| Básico | Búsqueda textual y recomendaciones sin levantar Ollama local | `bash iniciar.sh base` | `iniciar.bat base` |

Un argumento selecciona el modo para esa ejecución. El siguiente inicio sin argumentos lee la preferencia guardada en la aplicación. El alias anterior `ia` sigue seleccionando CPU. Si hay una URL de Ollama externa en `.env`, usa **Básico** para respetarla. Los demás modos administran su propia instancia.

Después de pulsar **Guardar modo** ejecuta otra vez el iniciador sin argumentos. El iniciador asigna los dispositivos a Docker antes de arrancar el servidor. El panel muestra por separado el modo activo y el guardado. Si falla una GPU, se mantiene la preferencia para volver a intentar con ella en el siguiente inicio.

## Verificar que la Radeon trabaja

En Linux, con Docker local y el controlador amdgpu, ejecuta desde la carpeta del sistema los siguientes comandos.

```bash
bash iniciar.sh amd
bash comprobar-amd.sh
```

El primer comando identifica los nodos de render de AMD mediante su fabricante PCI (1002). Si existe `/dev/kfd`, intenta primero ROCm. Si no está disponible o la comprobación falla, prueba Vulkan. Ambos perfiles exponen un solo nodo Radeon, permiten las GPU integradas con `OLLAMA_IGPU_ENABLE=1` y omiten `CUDA_VISIBLE_DEVICES=-1`, que también puede ocultar dispositivos a HIP. Se mantiene `NVIDIA_VISIBLE_DEVICES=void`. Después se comprueba el dispositivo que utiliza el modelo de Lúmina. Si no se verifica AMD, se intenta NVIDIA y finalmente CPU.

El segundo comando vuelve a comprobar únicamente AMD. Si ya se inició con otro dispositivo lo indica y devuelve un código de error. No cambia el modo. El número de vectores existentes no afecta a esta comprobación.

- La salida identifica el nodo, el dispositivo PCI y el controlador. Con `lspci` instalado también muestra el nombre comercial que proporciona el sistema.
- Se solicita un vector a `/api/embed`. Se consulta `/api/ps` para verificar que ese mismo modelo tenga memoria de GPU asignada. Se rechazan una respuesta sin vector, una cifra de cero bytes en GPU y los datos de otro modelo.
- En la salida de `ollama ps`, revisa la columna `PROCESSOR`. Un porcentaje de GPU indica que se descargó trabajo a la tarjeta. Un reparto CPU/GPU significa uso mixto. La memoria asignada por sí sola no indica el porcentaje instantáneo de utilización.
- Tras la carga se ejecuta otra inferencia. Cuando el kernel publica los contadores, el diagnóstico compara el tiempo acumulado de gráficos y cómputo en los clientes DRM de Ollama para ese dispositivo PCI. Un incremento positivo se muestra en nanosegundos. Si no se obtiene un incremento, se informa la limitación y queda disponible la comprobación de memoria del modelo. Una carga simultánea sobre ese mismo proceso también puede incrementar el contador.
- En la aplicación, **Probar dispositivo actual** genera otro vector y muestra el tipo de dispositivo, el tamaño del vector y la memoria de GPU. Esta prueba no altera fichas, préstamos ni historiales.

Si hay varias Radeon, puedes escoger el nodo con `LUMINA_RENDER=/dev/dri/renderD129 bash iniciar.sh amd`. Sustituye el nodo por el que corresponda. Para probar una sola vía de AMD, usa `bash iniciar.sh rocm` o `bash iniciar.sh vulkan`. Se mantienen NVIDIA y CPU como alternativas.

## Si se inició con CPU

El modo Automático comprueba las GPU disponibles antes de iniciar. Se usa CPU cuando no hay tarjetas compatibles, cuando el contenedor no obtiene acceso o cuando falla la inferencia con GPU. La aplicación conserva el modelo y los vectores válidos del volumen del proyecto. La detección se repite al volver a ejecutar el iniciador. Un reinicio interno de Docker por sí solo no vuelve a ejecutar esa detección.

En Linux, si falla la primera prueba del modelo, el iniciador muestra hasta ocho líneas de diagnóstico de GPU cuando están disponibles. Revisa esas líneas antes del cambio de perfil. Después del cambio, `docker compose --profile ia logs --tail=80 ollama` muestra el registro del contenedor activo. Comprueba también los permisos con `ls -l /dev/dri /dev/kfd`. Para NVIDIA se requiere acceso de Docker a la GPU. Para verificar solo los archivos de configuración, sin iniciar servicios, usa `bash iniciar.sh --validar` o `iniciar.bat --validar`. Esta validación no mide el hardware.

El modo CPU utiliza Ollama sin exponer dispositivos de GPU. El modelo predeterminado es `qwen3-embedding:0.6b`. El primer arranque puede descargar las imágenes de Docker y el modelo. Si Ollama no logra descargar el modelo, la búsqueda textual sigue disponible en cuanto arranca el servidor. Consulta el avance con `bash indexar.sh estado`.

## Windows y Docker Desktop

Para AMD instala [Ollama para Windows](https://ollama.com/download/windows) y el controlador compatible. Lúmina inicia una instancia propia en el puerto local 11436, configurable mediante `PUERTO_OLLAMA_AMD`. Los modelos y el estado de esa instancia se guardan en `%LOCALAPPDATA%\LuminaIntegral`. Se comprueba el registro del controlador, el vector, la asignación de memoria y el acceso al mismo modelo desde Docker Desktop. Si falla se intenta NVIDIA y después CPU. El modo CPU o NVIDIA en Windows usa el volumen de modelos del contenedor. Al detener el sistema se comprueba la identidad del proceso nativo antes de cerrarlo.

## Referencias técnicas

- [Ollama en Docker](https://docs.ollama.com/docker) y [GPU compatibles](https://docs.ollama.com/gpu).
- [Generación de vectores](https://docs.ollama.com/api/embed) y [modelos cargados en Ollama](https://docs.ollama.com/api/ps).
- [Estadísticas de actividad por cliente DRM del kernel Linux](https://docs.kernel.org/gpu/drm-usage-stats.html).
