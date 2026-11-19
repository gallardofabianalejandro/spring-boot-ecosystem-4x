# Desplegar un servicio en Render sin costo (para pruebas)

Estado: los pasos de Render salen de su documentacion y no se probaron todavia con una cuenta real.
La prueba local con los limites del plan gratis (512 MB, 0,1 CPU) se corrio el 2026-11-19: ver seccion 4.

## 1. Que se gasta y que no
- **Render:** plan `free` para el servicio, la base y el Key Value. El `render.yaml` generado ya lo pide (`plan: free`); sin esa linea Render usa un plan de pago.
- **Docker Hub:** cuenta gratuita; el repositorio de la imagen tiene que ser **publico** para que Render la descargue sin credenciales.
- **Tu maquina:** solo se usa para construir y subir la imagen (`task push_image`). Una vez subida, el servicio corre en Render.

Limites del plan gratis (docs.render.com/docs/free): 512 MB de RAM y 0,1 CPU segun Render; el servicio **se duerme a los 15 minutos sin trafico** y tarda hasta un minuto en despertar; 750 horas gratis por mes; la **base Postgres vence a los 30 dias**; el Key Value es solo en memoria y puede reiniciarse. Sirve para probar, no para trafico real ni pruebas masivas.

## 2. Credenciales: que hace falta y que no
- **No hace falta ninguna variable con usuario o clave de Render.** El servicio se crea desde el panel de Render conectando el repositorio de GitHub; no se usa la API ni la linea de comandos de Render.
- **Si hace falta Docker Hub**, para subir la imagen:
  1. En hub.docker.com: *Account settings > Personal access tokens > Generate new token*, permisos *Read & Write*. Copiar el token (se muestra una sola vez).
  2. En una terminal: `docker login -u <tu-usuario>` y pegar el **token** como contraseña (no la contraseña de la cuenta). Docker lo guarda en su almacen de credenciales: no hay que crear variables de entorno.
- Las claves del servicio (`JWT_SECRET`, `WEB_PASSWORD`) las **genera Render** al aplicar el Blueprint y se ven en la pestaña *Environment* del servicio.

## 3. Pasos
1. **Generar el servicio** con el selector. El campo de imagen lleva `<tu-usuario-dockerhub>/<servicio>`.
2. **Probar en local** (`task run` con el perfil `local`) como siempre.
3. **Subir el codigo a GitHub** (en IntelliJ: *Git > Share Project on > GitHub*, repositorio privado). Render lee de ahi el `render.yaml`.
4. **Publicar la imagen:** en la carpeta del servicio, con Docker Hub ya logueado, `task push_image`. En Docker Hub, dejar el repositorio como *Public*.
5. **Crear el Blueprint en Render:** *New > Blueprint*, conectar el repositorio, revisar que los recursos digan *Free* y aplicar.
6. **Esperar el despliegue** y abrir `https://<servicio>.onrender.com`. La primera carga tarda porque el servicio arranca (0,1 CPU).
7. **Probar:** `/actuator/health`, y el login segun el modo elegido. Con `jwt-auth` o `web-ui-users` el Blueprint deja el registro abierto (`APP_AUTH_REGISTRATION_ENABLED=true`) para poder crear el primer usuario; quitar esa variable cuando ya no haga falta.
   Con `spa` + `jwt-auth` tambien se puede correr la prueba automatica en navegador: `task e2e_install` una vez y despues `task e2e E2E_ENV=render` (SDD-008). La URL de cada ambiente esta en `e2e/environments.json`: completar la de `render` con la del servicio. Crea un usuario `e2e-...` y un item que borra al final.
8. **Actualizar:** volver a correr `task push_image` y pedir un *Manual Deploy* en Render; con la etiqueta `latest` no se redespliega solo.

## 4. Prueba local con los limites del plan gratis (2026-11-19)
Servicio con `web-ui-users` + `persistence` + `observability` + `openapi`, imagen construida con `jib:dockerBuild` (456 MB), corrida con `docker run -m 512m --memory-swap 512m --cpus 0.1`, perfil `production`, Postgres 16 en otro contenedor y las opciones de JVM del `render.yaml`.

| Medida | Resultado |
|---|---|
| Memoria en uso | 227 a 247 MiB de 512 (44 a 48 %); sin `OOMKilled` |
| Arranque hasta `readiness` UP | 149 a 160 s (`Started Application in 159 s`) |
| Primer registro (BCrypt + calentamiento de la JVM) | 14 s |
| Login por formulario | 4,2 s |
| `GET /api/...` con Basic | 4,1 s (BCrypt en cada pedido) |
| `/dashboard` con sesion | 0,3 s |

Conclusiones:
- **La memoria alcanza**: no hace falta sacar librerias por RAM.
- **El cuello de botella es la CPU** (0,1 de nucleo): el arranque tarda 2,5 minutos y el primer pedido, mas de 10 s. Cada vez que el servicio se duerme (15 min sin trafico) y despierta, paga el arranque otra vez.
- `SPRING_MAIN_LAZY_INITIALIZATION=true` casi no mejora (149 s contra 160 s), por eso no se agrego.
- Con Basic en `/api/**` (modo B) cada pedido paga BCrypt (4 s). Para probar APIs conviene el modo C: se loguea una vez y despues usa Bearer.
- Este limite es una emulacion con cgroups; Render puede comportarse distinto. No se midio el tiempo que Render espera antes de dar el despliegue por fallido.

### Servicio con login propio y front Angular (`jwt-auth` + `spa` + `config`), mismos limites
- Arranque hasta `readiness` UP: 189 a 200 s. Memoria: 242 a 267 MiB de 512. Sin `OOMKilled`.
- Con Bearer: `GET /api/...` 0,9 s, crear item 1,6 s (el login paga BCrypt una sola vez, 11 s el primer registro).
- **La imagen no traia el front** (`/` y `/login` daban 404) porque `jib:build` solo, sin `package`, no ejecuta el build de Angular. Corregido en el `Taskfile` y el `Makefile` del molde (`package jib:build` y `package jib:dockerBuild`); con `package`, `/` y `/login` dan 200.
- Con la capacidad `config` el arranque intentaba conectarse a `localhost:8888` (Config Server). El `render.yaml` generado ahora define `SPRING_CLOUD_CONFIG_ENABLED=false`; con eso desaparece.

## 5. Que hace el `render.yaml` generado
- `plan: free` en el servicio, la base y el Key Value.
- `JAVA_TOOL_OPTIONS` con opciones de JVM para 512 MB (`MaxRAMPercentage=65`, GC serial, compilacion liviana, pilas chicas).
- Metricas OTLP apagadas (no hay colector en Render).
- `SPRING_CLOUD_CONFIG_ENABLED=false` si el servicio tiene la capacidad `config`.
- `WEB_PASSWORD` solo en el modo de usuario fijo; `JWT_SECRET` con `jwt-auth`.
- Registro abierto solo para pruebas (`jwt-auth` y `web-ui-users`).

## 6. Si algo falla
- **El servicio no pasa el health check:** mirar los logs en Render; con 0,1 CPU el arranque tarda unos 2,5 minutos (seccion 4); si Render lo da por fallido, ver los logs antes de tocar nada.
- **`OutOfMemory` o reinicios:** bajar `MaxRAMPercentage` o quitar capacidades pesadas.
- **No puedo entrar:** revisar que `APP_AUTH_REGISTRATION_ENABLED` este en `true` y registrar el usuario desde la pantalla o la API.
- **La base desaparecio:** el plan gratis la elimina a los 30 dias; se crea de nuevo y las migraciones Flyway reconstruyen el esquema.
