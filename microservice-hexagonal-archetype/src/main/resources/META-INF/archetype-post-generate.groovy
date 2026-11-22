import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.StandardCopyOption

def dir = Paths.get(request.outputDirectory, request.artifactId)

// El empaquetado de archetypes descarta .gitignore: viaja como _gitignore y se renombra acá.
Files.move(dir.resolve("_gitignore"), dir.resolve(".gitignore"), StandardCopyOption.REPLACE_EXISTING)

// File.deleteDir() de Groovy solo borra directorios: los archivos sueltos se borran con delete().
def removePath = { File f -> f.isDirectory() ? f.deleteDir() : f.delete() }

def caps = ("," + request.properties.get("capabilities") + ",").replace(",rabbitmq,", ",jms,")
def pkg = request.properties.get("package").replace('.', '/')

def webUsers = caps.contains(",web-ui-users,")
def webHybrid = caps.contains(",web-ui-hybrid,")
def webDb = webUsers || webHybrid
if (webUsers && webHybrid) {
    throw new IllegalStateException("web-ui-users y web-ui-hybrid son excluyentes: son dos modos distintos de autenticar la web")
}
if (webDb && !caps.contains(",web-ui,")) {
    throw new IllegalStateException("web-ui-users y web-ui-hybrid son modos de web-ui: requieren la capacidad web-ui")
}
if (webUsers && !caps.contains(",persistence,")) {
    throw new IllegalStateException("web-ui-users requiere la capacidad persistence (usuarios en base de datos)")
}
if (webHybrid && !caps.contains(",jwt-auth,")) {
    throw new IllegalStateException("web-ui-hybrid requiere jwt-auth: la API usa el login JWT propio")
}
if (caps.contains(",web-ui,") && caps.contains(",jwt-auth,") && !webHybrid) {
    throw new IllegalStateException("web-ui y jwt-auth solo se combinan con web-ui-hybrid: sin ese modo las dos definen la cadena de seguridad web")
}
if (caps.contains(",spa,") && caps.contains(",web-ui,")) {
    throw new IllegalStateException("spa no se combina con web-ui: son dos formas distintas de armar la interfaz")
}
if (caps.contains(",jwt-auth,") && !caps.contains(",persistence,")) {
    throw new IllegalStateException("jwt-auth requiere la capacidad persistence (usuarios en base de datos)")
}

if (caps.contains(",spa,") && !caps.contains(",jwt-auth,") && !caps.contains(",oidc-auth,")) {
    throw new IllegalStateException("spa requiere jwt-auth (login propio) u oidc-auth (proveedor OIDC)")
}
if (caps.contains(",oidc-auth,") && (caps.contains(",jwt-auth,") || caps.contains(",web-ui,"))) {
    throw new IllegalStateException("oidc-auth es excluyente con jwt-auth y web-ui: todas definen como se autentica la web")
}

// Archivos de la capacidad web-ui: se generan siempre y se borran si no se eligio.
if (!caps.contains(",web-ui,")) {
    [
        "src/main/java/${pkg}/api/web",
        "src/test/java/${pkg}/api/web",
        "src/test/java/${pkg}/ErrorPagesIntegrationTest.java",
        "src/main/java/${pkg}/infrastructure/config/WebProperties.java",
        "src/main/java/${pkg}/infrastructure/config/WebSecurityConfig.java",
        "src/main/resources/templates",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}

// Modos de web-ui con usuarios en base: solo con web-ui-users o web-ui-hybrid. El modo A usa WebProperties (usuario fijo).
if (webDb) {
    removePath(dir.resolve("src/main/java/${pkg}/infrastructure/config/WebProperties.java").toFile())
} else {
    [
        "src/main/java/${pkg}/infrastructure/security/DatabaseUserDetailsService.java",
        "src/test/java/${pkg}/infrastructure/security",
        "src/main/java/${pkg}/api/web/WebRegisterController.java",
        "src/main/resources/templates/register.html",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}
if (!webUsers) {
    [
        "src/main/java/${pkg}/application/usecase/UserRegistrationService.java",
        "src/test/java/${pkg}/application",
        "src/test/java/${pkg}/WebUsersFlowIntegrationTest.java",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}
if (!webHybrid) {
    removePath(dir.resolve("src/test/java/${pkg}/WebHybridFlowIntegrationTest.java").toFile())
}

// Archivos de la capacidad jwt-auth: idem. Los de usuarios en base (dominio, JPA, BCrypt, migracion) los comparte web-ui-users.
if (!caps.contains(",jwt-auth,")) {
    [
        "src/main/java/${pkg}/domain/model/AuthTokens.java",
        "src/main/java/${pkg}/domain/exception/InvalidCredentialsException.java",
        "src/main/java/${pkg}/domain/port/in/LoginUseCase.java",
        "src/main/java/${pkg}/domain/port/in/RefreshTokenUseCase.java",
        "src/main/java/${pkg}/domain/port/out/TokenIssuer.java",
        "src/main/java/${pkg}/application/usecase/AuthUseCaseImpl.java",
        "src/main/java/${pkg}/infrastructure/security/JwtTokenIssuerAdapter.java",
        "src/main/java/${pkg}/infrastructure/config/JwtSecurityConfig.java",
        "src/main/java/${pkg}/api/rest/AuthController.java",
        "src/main/java/${pkg}/api/rest/RegistrationController.java",
        "src/main/java/${pkg}/api/rest/AuthExceptionHandler.java",
        "src/main/java/${pkg}/api/request/LoginRequest.java",
        "src/main/java/${pkg}/api/request/RegisterRequest.java",
        "src/main/java/${pkg}/api/response/AccessTokenResponse.java",
        "src/test/java/${pkg}/domain/AuthUseCaseImplTest.java",
        "src/test/java/${pkg}/api/AuthApiTest.java",
        "src/test/java/${pkg}/api/RegistrationApiTest.java",
        "src/test/java/${pkg}/AuthFlowIntegrationTest.java",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}
if (!caps.contains(",jwt-auth,") && !webUsers) {
    [
        "src/main/java/${pkg}/domain/model/Role.java",
        "src/main/java/${pkg}/domain/model/AppUser.java",
        "src/main/java/${pkg}/domain/exception/UsernameAlreadyExistsException.java",
        "src/main/java/${pkg}/domain/port/in/RegisterUserUseCase.java",
        "src/main/java/${pkg}/domain/port/out/UserRepository.java",
        "src/main/java/${pkg}/domain/port/out/PasswordHasher.java",
        "src/main/java/${pkg}/infrastructure/persistence/UserEntity.java",
        "src/main/java/${pkg}/infrastructure/persistence/UserJpaRepository.java",
        "src/main/java/${pkg}/infrastructure/persistence/JpaUserRepositoryAdapter.java",
        "src/main/java/${pkg}/infrastructure/security/BcryptPasswordHasher.java",
        "src/main/java/${pkg}/infrastructure/config/AuthProperties.java",
        "src/main/resources/db/migration/V1__create_app_user.sql",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}
// infrastructure/security queda vacio si no se eligio ninguna capacidad que lo use.
def secDir = dir.resolve("src/main/java/${pkg}/infrastructure/security").toFile()
if (secDir.exists() && secDir.list().length == 0) { secDir.delete() }

// El CRUD de ejemplo usa JPA + PostgreSQL con persistence; sin ella, un adaptador en memoria.
if (caps.contains(",persistence,")) {
    [
        "src/main/java/${pkg}/infrastructure/persistence/InMemorySampleItemRepository.java",
        "src/test/java/${pkg}/InMemorySampleItemRepositoryTest.java",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
} else {
    [
        "src/main/java/${pkg}/infrastructure/persistence/SampleItemEntity.java",
        "src/main/java/${pkg}/infrastructure/persistence/SampleItemJpaRepository.java",
        "src/main/java/${pkg}/infrastructure/persistence/JpaSampleItemRepositoryAdapter.java",
        "src/main/resources/db",
        "src/test/java/${pkg}/SampleItemRepositoryIntegrationTest.java",
        "src/test/java/${pkg}/infrastructure/persistence/SampleItemJpaRepositoryTest.java",
        "src/test/java/${pkg}/SampleItemApiEndToEndTest.java",
        "src/test/resources/cleanup-sample-item.sql",
        "src/test/java/${pkg}/LocalSeedIntegrationTest.java",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}

// El e2e de ejemplo llama sin credenciales: con login lo cubren los tests de cada capacidad.
if (caps.contains(",web-ui,") || caps.contains(",jwt-auth,") || caps.contains(",oidc-auth,")) {
    removePath(dir.resolve("src/test/java/${pkg}/SampleItemApiEndToEndTest.java").toFile())
}

// Observabilidad: el instalador del appender de logs y logback-spring.xml solo van con la capacidad; la opcion obs-cloud la exige.
if (caps.contains(",obs-cloud,") && !caps.contains(",observability,")) {
    throw new IllegalStateException("obs-cloud requiere la capacidad observability")
}
if (!caps.contains(",observability,")) {
    [
        "src/main/java/${pkg}/infrastructure/config/OpenTelemetryLogAppenderInstaller.java",
        "src/test/java/${pkg}/infrastructure/config/OpenTelemetryLogAppenderInstallerTest.java",
        "src/main/resources/logback-spring.xml",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}
if (!caps.contains(",obs-cloud,")) {
    [
        "src/main/resources/application-grafana-cloud.yml",
        "tools/grafana_auth.py",
        "tools/grafana_check.py",
        "tools/test_grafana_check.py",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}

// El interruptor del login (OpenSecurityConfig + guarda) solo tiene sentido si hay alguna capacidad de login.
if (!caps.contains(",web-ui,") && !caps.contains(",jwt-auth,") && !caps.contains(",oidc-auth,")) {
    [
        "src/main/java/${pkg}/infrastructure/config/OpenSecurityConfig.java",
        "src/main/java/${pkg}/infrastructure/config/AuthDisabledGuard.java",
        "src/test/java/${pkg}/infrastructure/config/AuthDisabledGuardTest.java",
        "src/test/java/${pkg}/api/AuthSwitchTest.java",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}

// MeResponse la usan jwt-auth y oidc-auth.
if (!caps.contains(",jwt-auth,") && !caps.contains(",oidc-auth,")) {
    removePath(dir.resolve("src/main/java/${pkg}/api/response/MeResponse.java").toFile())
}

// Archivos de la capacidad oidc-auth: idem.
if (!caps.contains(",oidc-auth,")) {
    [
        "src/main/java/${pkg}/infrastructure/config/OidcSecurityConfig.java",
        "src/main/java/${pkg}/infrastructure/config/OidcClientProperties.java",
        "src/main/java/${pkg}/api/rest/MeController.java",
        "src/main/java/${pkg}/api/rest/OidcConfigController.java",
        "src/main/java/${pkg}/api/response/OidcConfigResponse.java",
        "src/test/java/${pkg}/api/OidcApiTest.java",
        "local",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}

// Cache sobre Redis: solo con la capacidad redis.
if (!caps.contains(",redis,")) {
    [
        "src/main/java/${pkg}/infrastructure/config/CacheConfig.java",
        "src/test/java/${pkg}/RedisCacheIntegrationTest.java",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}

// infrastructure/config queda vacio si no se eligio ninguna de las dos.
def cfg = dir.resolve("src/main/java/${pkg}/infrastructure/config").toFile()
if (cfg.exists() && cfg.list().length == 0) { cfg.delete() }

// Pedidos .http de login: solo con el login propio (jwt-auth).
if (!caps.contains(",jwt-auth,")) {
    removePath(dir.resolve("http/auth.http").toFile())
} else {
    // Con jwt-auth, api.http abre con Registro y Login para que "Run all" funcione de arriba hacia abajo.
    def api = dir.resolve("http/api.http").toFile()
    def login = '''# Pedidos de la API. Con "Run all requests in file" corren de arriba hacia abajo: Registro, Login y luego el resto.
# Registro solo existe con el perfil local; si el usuario ya existe (409) no pasa nada. Login guarda {{token}}.

### Registro del usuario de prueba (idempotente)
POST {{baseUrl}}/api/auth/register
Content-Type: application/json

{
  "username": "{{username}}",
  "password": "{{password}}"
}

> {%
  client.test("usuario creado o ya existente", function () {
    client.assert([200, 201, 409].includes(response.status), "vino " + response.status);
  });
%}

### Login (guarda el token en {{token}})
POST {{baseUrl}}/api/auth/login
Content-Type: application/json

{
  "username": "{{username}}",
  "password": "{{password}}"
}

> {%
  client.global.set("token", response.body.accessToken);
  client.test("login devuelve token", function () {
    client.assert(response.status === 200, "esperaba 200, vino " + response.status);
  });
%}

'''
    def original = '# Pedidos de la API. Si el servicio tiene login (jwt-auth), correr antes "Login" en auth.http.\n'
    def text = api.text.replace("\r\n", "\n")
    if (text.contains(original)) {
        api.text = text.replace(original, login)
    }
}

// Pruebas e2e (Playwright): solo con el front propio (spa + jwt-auth); con OIDC el login lo hace un proveedor externo.
if (!(caps.contains(",spa,") && caps.contains(",jwt-auth,"))) {
    [
        "e2e",
        ".github/workflows/e2e.yml",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}

// Capacidad spa: el front se genera siempre y se borra si no se eligio.
if (!caps.contains(",spa,")) {
    [
        "frontend",
        "src/main/java/${pkg}/api/spa",
        "src/test/java/${pkg}/api/spa",
        "src/test/java/${pkg}/SpaServingIntegrationTest.java",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
} else {
    // El empaquetado descarta .gitignore: viaja como _gitignore. Y el titulo se reemplaza por el artifactId.
    Files.move(dir.resolve("frontend/_gitignore"), dir.resolve("frontend/.gitignore"), StandardCopyOption.REPLACE_EXISTING)
    // Variante OIDC del front: se superponen sus archivos y se borran los que ya no aplican (registro y refresh propios).
    def overlay = dir.resolve("frontend-oidc")
    if (caps.contains(",oidc-auth,") && overlay.toFile().exists()) {
        Files.walk(overlay).filter { Files.isRegularFile(it) }.each { src ->
            def target = dir.resolve("frontend").resolve(overlay.relativize(src).toString())
            Files.createDirectories(target.parent)
            Files.copy(src, target, StandardCopyOption.REPLACE_EXISTING)
        }
        [
            "frontend/src/app/pages/register",
            "frontend/src/app/interceptors/refresh-token.interceptor.ts",
        ].each { rel -> removePath(dir.resolve(rel).toFile()) }
    }
    ["frontend/src/index.html", "frontend/src/app/components/navbar/navbar.html"].each { rel ->
        def f = dir.resolve(rel).toFile()
        f.text = f.text.replace("Spring Boot + Angular App", request.artifactId)
    }
}

// Overlay de minikube (deployment/local + skaffold.yaml): se genera siempre y se borra si el servicio necesita algo que no
// levanta (su unico componente propio es Postgres): otra infraestructura, o un proveedor de login (oidc-auth) o la web con
// usuario fijo (web-ui, pide WEB_PASSWORD). Sin persistence tampoco hay Postgres ni parche de configuracion que aplicar.
def overlayBlockers = [",oidc-auth,", ",web-ui,", ",redis,", ",mongo,", ",kafka,", ",jms,", ",pubsub,", ",gcp-bigquery,",
                       ",mail,", ",ai,", ",vectorstore,", ",rag,"]
if (overlayBlockers.any { caps.contains(it) }) {
    ["deployment/local", "skaffold.yaml"].each { rel -> removePath(dir.resolve(rel).toFile()) }
} else {
    if (!caps.contains(",persistence,")) {
        removePath(dir.resolve("deployment/local/postgres.yaml").toFile())
    }
    if (!caps.contains(",persistence,") && !caps.contains(",observability,")) {
        removePath(dir.resolve("deployment/local/configmap-patch.yaml").toFile())
    }
}

// La superposicion OIDC se borra siempre: ya se aplico o no corresponde.
removePath(dir.resolve("frontend-oidc").toFile())
