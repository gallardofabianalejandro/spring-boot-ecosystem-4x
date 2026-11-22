# Usar el ecosistema en otra máquina

Para generar servicios nuevos desde cero con el selector de capacidades. Pasos verificados en Windows.

## 1. Instalar (una sola vez)

| Qué | Versión | Para qué |
|---|---|---|
| Git | cualquiera | clonar este repo |
| JDK Temurin | **25** | compilar y correr los servicios |
| Maven | 3.9+ | generar y construir (`mvn -v` debe mostrar Java 25) |
| Docker Desktop | reciente | la base de datos local y las pruebas (Testcontainers) |
| Python | 3.11+ con `tkinter` | la ventana del selector (el instalador oficial de Windows ya lo trae) |

Node no hace falta: Maven descarga Node 24 solo cuando el servicio tiene `spa`.

## 2. Token de GitHub Packages

Los paquetes del ecosistema viven en GitHub Packages (repositorio privado). Se necesita un **token clásico** con el permiso
`read:packages` (GitHub Packages no admite tokens de granularidad fina para Maven):
GitHub > Settings > Developer settings > Personal access tokens > Tokens (classic).

Variables de entorno (Windows: Panel de control > Variables de entorno; quedan en el usuario o en el sistema, da igual):

| Variable | Valor |
|---|---|
| `GH_PACKAGES_USER` | tu usuario de GitHub |
| `GH_PACKAGES_TOKEN` | el token |

Los nombres son exactos. **Cerrar y reabrir** terminales e IntelliJ después de crearlas: solo ven las variables que existían al abrirse.

## 3. Traer el selector

```powershell
git clone https://github.com/gallardofabianalejandro/spring-boot-ecosystem-4x.git
cd spring-boot-ecosystem-4x
```

Doble click en **`Nuevo-Servicio.bat`** (o `python tools\new_service_ui.py`). Opcional: clic derecho > Enviar a > Escritorio (crear acceso directo).

## 4. Generar y probar un servicio

1. En la ventana: groupId (`com.miempresa`), artifactId (`mi-servicio`, con guiones), package (`com.miempresa.miservicio`, sin guiones).
2. Tildar capacidades (las dependencias se marcan solas; las incompatibles se desactivan). Para un circuito completo:
   `jwt-auth`, `spa`, `openapi`, `errors`, `observability`.
3. Versión del molde: la última publicada (ver los tags del repo, p. ej. `2.0.20`). Dejar tildado "usar settings-ecosistema.xml".
4. **Generar**. Las casillas de abajo (tildadas por defecto) hacen todo en orden: generar, `mvn verify` y abrir IntelliJ con `idea <carpeta>`.
   Si un paso falla, se detiene y muestra un mensaje con el motivo probable (Docker apagado, token, puerto ocupado, Java).
   Hacerlo a mano, con Docker encendido:
   ```powershell
   mvn verify
   mvn spring-boot:run "-Dspring-boot.run.profiles=local"
   ```
5. Probar: `http://localhost:8080/actuator/health`, `http://localhost:8080` (front con login) y los pedidos de la carpeta `http/` en IntelliJ.

## 5. Si algo falla

- `401` o dependencias que no resuelven: variables de entorno mal escritas o terminal/IntelliJ abierto antes de crearlas.
- Pruebas con "Could not find a valid Docker environment": Docker Desktop apagado.
- `-D` en PowerShell: cada `-D` va entre comillas (si no, la coma de `-Dcapabilities` rompe el comando).
- Detalle de publicación y consumo: `docs/PUBLICAR_Y_CONSUMIR.md`. Guía visual completa: `docs/guia/Guia_Ecosistema_SpringBoot.pdf`
  (generada el 13/11/2026; no incluye aún el selector con ventana ni la carpeta `http/`).
