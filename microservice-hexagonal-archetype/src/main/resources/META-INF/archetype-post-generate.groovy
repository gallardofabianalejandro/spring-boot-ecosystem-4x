import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.StandardCopyOption

def dir = Paths.get(request.outputDirectory, request.artifactId)

// El empaquetado de archetypes descarta .gitignore: viaja como _gitignore y se renombra acá.
Files.move(dir.resolve("_gitignore"), dir.resolve(".gitignore"), StandardCopyOption.REPLACE_EXISTING)

// File.deleteDir() de Groovy solo borra directorios: los archivos sueltos se borran con delete().
def removePath = { File f -> f.isDirectory() ? f.deleteDir() : f.delete() }

// Un paquete que solo conserva su package-info.java (@NullMarked) ya no tiene clases: se trata como vacio.
def isEmptyPackage = { File d -> d.exists() && d.list().every { it == "package-info.java" } }

def caps = ("," + request.properties.get("capabilities") + ",").replace(",rabbitmq,", ",jms,")
def pkg = request.properties.get("package").replace('.', '/')

// includeSample=false omite el CRUD de ejemplo (SampleItem) y lo que lo referencia en tests, front y docs.
def includeSample = String.valueOf(request.properties.get("includeSample") ?: "true")
if (!(includeSample in ["true", "false"])) {
    throw new IllegalStateException("includeSample debe ser true o false y vino '${includeSample}'")
}
def withSample = includeSample == "true"

def webUsers = caps.contains(",web-ui-users,")
def webHybrid = caps.contains(",web-ui-hybrid,")
def webDb = webUsers || webHybrid
if (webUsers && webHybrid) {
    throw new IllegalStateException("web-ui-users y web-ui-hybrid son excluyentes: son dos modos distintos de autenticar la web")
}
def jwtResource = caps.contains(",jwt-resource,")
if (jwtResource) {
    ["jwt-auth", "oidc-auth", "web-ui", "spa", "jwt", "oidc"].each { other ->
        if (caps.contains(",${other},")) {
            throw new IllegalStateException("jwt-resource (solo valida tokens de otro servicio) no se combina con ${other}")
        }
    }
    if (withSample) {
        throw new IllegalStateException("jwt-resource requiere includeSample=false: el ejemplo no trae tokens de prueba")
    }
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

// GraphQL y gRPC son adaptadores de entrada nuevos (REST siempre esta). Con web-ui sin el modo hibrido no hay cadena con Bearer.
def graphql = caps.contains(",graphql,")
def grpc = caps.contains(",grpc,")
if (graphql && caps.contains(",web-ui,") && !webHybrid) {
    throw new IllegalStateException("graphql no se combina con web-ui sin web-ui-hybrid: la cadena web usa sesion y CSRF y /graphql necesita Bearer")
}
if (grpc && caps.contains(",web-ui,") && !webHybrid) {
    throw new IllegalStateException("grpc no se combina con web-ui sin web-ui-hybrid: sin jwt-auth no hay validador de tokens y el puerto gRPC quedaria sin autenticacion")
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
        "maquetas",
        "tools/NewEntityUi.java",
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
        "src/test/java/${pkg}/api/web/WebRegisterControllerTest.java",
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
        "src/test/java/${pkg}/domain/AppUserTest.java",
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
if (isEmptyPackage(secDir)) { secDir.deleteDir() }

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

// Con ejemplo, Paged lo cubren los tests del CRUD; PagedTest solo hace falta cuando ese CRUD no esta.
if (withSample) {
    removePath(dir.resolve("src/test/java/${pkg}/domain/PagedTest.java").toFile())
}

// Sin ejemplo: todo lo que existe solo para el CRUD SampleItem.
if (!withSample) {
    [
        "src/main/java/${pkg}/domain/model/SampleItem.java",
        "src/main/java/${pkg}/domain/model/SampleItemData.java",
        "src/main/java/${pkg}/domain/exception/SampleItemNotFoundException.java",
        "src/main/java/${pkg}/domain/exception/SampleItemAlreadyExistsException.java",
        "src/main/java/${pkg}/domain/port/in/CreateSampleItemUseCase.java",
        "src/main/java/${pkg}/domain/port/in/GetSampleItemUseCase.java",
        "src/main/java/${pkg}/domain/port/in/ListSampleItemsUseCase.java",
        "src/main/java/${pkg}/domain/port/in/UpdateSampleItemUseCase.java",
        "src/main/java/${pkg}/domain/port/in/DeleteSampleItemUseCase.java",
        "src/main/java/${pkg}/domain/port/out/SampleItemRepository.java",
        "src/main/java/${pkg}/application/usecase/SampleItemUseCaseImpl.java",
        "src/main/java/${pkg}/application/dto/SampleItemDto.java",
        "src/main/java/${pkg}/api/rest/SampleItemController.java",
        "src/main/java/${pkg}/api/rest/SampleItemExceptionHandler.java",
        "src/main/java/${pkg}/api/request/SampleItemRequest.java",
        "src/main/java/${pkg}/api/response/SampleItemResponse.java",
        "src/main/java/${pkg}/infrastructure/persistence/InMemorySampleItemRepository.java",
        "src/main/java/${pkg}/infrastructure/persistence/SampleItemEntity.java",
        "src/main/java/${pkg}/infrastructure/persistence/SampleItemJpaRepository.java",
        "src/main/java/${pkg}/infrastructure/persistence/JpaSampleItemRepositoryAdapter.java",
        "src/main/resources/db/migration/V2__create_sample_item.sql",
        "src/main/resources/db/seed/R__seed_sample_item.sql",
        "src/test/resources/cleanup-sample-item.sql",
        "src/test/java/${pkg}/domain/SampleItemTest.java",
        "src/test/java/${pkg}/domain/SampleItemUseCaseImplTest.java",
        "src/test/java/${pkg}/api/SampleItemControllerTest.java",
        "src/test/java/${pkg}/InMemorySampleItemRepositoryTest.java",
        "src/test/java/${pkg}/SampleItemRepositoryIntegrationTest.java",
        "src/test/java/${pkg}/infrastructure/persistence/SampleItemJpaRepositoryTest.java",
        "src/test/java/${pkg}/SampleItemApiEndToEndTest.java",
        "src/test/java/${pkg}/LocalSeedIntegrationTest.java",
        "src/main/java/${pkg}/api/graphql/SampleItemGraphQlController.java",
        "src/main/java/${pkg}/api/grpc/SampleItemGrpcService.java",
        "src/main/java/${pkg}/api/grpc/SampleItemGrpcErrorMapping.java",
        "src/test/java/${pkg}/api/graphql/SampleItemGraphQlControllerTest.java",
        "src/test/java/${pkg}/api/graphql/SampleItemGraphQlSecurityTest.java",
        "src/test/java/${pkg}/api/grpc/SampleItemGrpcServiceTest.java",
        "src/main/proto/sample_item.proto",
        "frontend/src/app/pages/items",
        "frontend/src/app/services/item.service.ts",
        "frontend/src/app/services/item.service.spec.ts",
        "frontend/src/app/models/item.model.ts",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
    // Carpetas que quedaron vacias (por ejemplo db/seed): no se generan vacias.
    ["src/main/resources/db/seed", "src/main/resources/db/migration", "src/main/resources/db"].each { rel ->
        def d = dir.resolve(rel).toFile()
        if (d.isDirectory() && d.list().length == 0) { d.delete() }
    }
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

// jwt-resource usa el modo resource del starter security (ADR-016): el archetype ya no genera cadena ni decoder.
[
        "src/main/java/${pkg}/infrastructure/config/JwtResourceSecurityConfig.java",
        "src/main/java/${pkg}/infrastructure/config/JwtResourceProperties.java",
        "src/test/java/${pkg}/infrastructure/config/JwtResourceSecurityConfigTest.java",
].each { rel -> removePath(dir.resolve(rel).toFile()) }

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

// GraphQL y gRPC: se generan siempre y se borran si no se eligieron. El ejemplo de cada uno y sus errores solo van con includeSample.
if (!graphql) {
    [
        "src/main/java/${pkg}/api/graphql",
        "src/test/java/${pkg}/api/graphql",
        "src/main/resources/graphql",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
} else if (withSample) {
    removePath(dir.resolve("src/test/java/${pkg}/api/graphql/GraphQlSchemaTest.java").toFile())
}
if (!(graphql && (caps.contains(",jwt-auth,") || caps.contains(",oidc-auth,")))) {
    removePath(dir.resolve("src/test/java/${pkg}/api/graphql/SampleItemGraphQlSecurityTest.java").toFile())
}
if (!grpc) {
    [
        "src/main/java/${pkg}/api/grpc",
        "src/test/java/${pkg}/api/grpc",
        "src/main/proto",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
} else if (withSample) {
    removePath(dir.resolve("src/main/proto/ping.proto").toFile())
}
if (!(graphql || grpc) || !withSample) {
    removePath(dir.resolve("src/main/java/${pkg}/api/error").toFile())
}
// El JwtDecoder del access token propio solo lo necesita el interceptor gRPC cuando el login es jwt-auth.
if (!(grpc && caps.contains(",jwt-auth,"))) {
    [
        "src/main/java/${pkg}/infrastructure/config/GrpcJwtDecoderConfig.java",
        "src/test/java/${pkg}/infrastructure/config/GrpcJwtDecoderConfigTest.java",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}

// Cache sobre Redis: solo con la capacidad redis.
if (!caps.contains(",redis,")) {
    [
        "src/main/java/${pkg}/infrastructure/config/CacheConfig.java",
        "src/test/java/${pkg}/RedisCacheIntegrationTest.java",
        "src/test/java/${pkg}/CacheIsolationIntegrationTest.java",
        "src/test/java/${pkg}/infrastructure/config/CacheConfigTest.java",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}

// infrastructure/config queda vacio si no se eligio ninguna de las dos.
def cfg = dir.resolve("src/main/java/${pkg}/infrastructure/config").toFile()
if (isEmptyPackage(cfg)) { cfg.deleteDir() }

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

// Pruebas e2e (Playwright) del front Angular: solo con spa + jwt-auth; con OIDC el login lo hace un proveedor externo.
// Sin ejemplo tampoco: todos sus specs dependen de la pantalla Items, un servicio real escribe los suyos.
if (!(caps.contains(",spa,") && caps.contains(",jwt-auth,")) || !withSample) {
    [
        "e2e",
        ".github/workflows/e2e.yml",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}

// web-ui trae su propia suite (e2e-web -> e2e): acceso siempre, y el CRUD de ejemplo si esta.
if (caps.contains(",web-ui,")) {
    if (!withSample) {
        removePath(dir.resolve("e2e-web/tests/ejemplo.spec.ts").toFile())
    }
    Files.move(dir.resolve("e2e-web"), dir.resolve("e2e"))
} else {
    removePath(dir.resolve("e2e-web").toFile())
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

// Archivos que mezclan ejemplo y plataforma: bloques entre sample:begin y sample:end. Con ejemplo se quitan solo las lineas
// marcadoras; sin ejemplo, tambien el bloque. Un archivo presente sin marcadores aborta: el flag no puede quedar roto en silencio.
def stripSampleBlocks = { String rel, String replacement ->
    def f = dir.resolve(rel).toFile()
    if (!f.exists()) { return }
    def text = f.getText("UTF-8")
    def eol = text.contains("\r\n") ? "\r" : ""
    def out = []
    def inBlock = false
    def found = false
    text.split("\n", -1).each { String line ->
        if (line.contains("sample:begin")) {
            if (inBlock) { throw new IllegalStateException("includeSample: ${rel} tiene un sample:begin anidado") }
            inBlock = true
            found = true
            if (!withSample && replacement != null) { out << (replacement + eol) }
            return
        }
        if (line.contains("sample:end")) {
            if (!inBlock) { throw new IllegalStateException("includeSample: ${rel} tiene un sample:end sin sample:begin") }
            inBlock = false
            return
        }
        if (!inBlock || withSample) { out << line }
    }
    if (inBlock || !found) {
        throw new IllegalStateException("includeSample: ${rel} no tiene los marcadores sample:begin/sample:end")
    }
    f.setText(out.join("\n"), "UTF-8")
}
[
    "http/api.http",
    "src/main/resources/templates/dashboard.html",
    "frontend/src/app/app.routes.ts",
    "frontend/src/app/components/navbar/navbar.html",
    "frontend/src/app/pages/home/home.html",
    "frontend/src/app/pages/dashboard/dashboard.html",
    "frontend/src/app/pages/dashboard/dashboard.spec.ts",
].each { rel ->
    stripSampleBlocks(rel, rel.endsWith("templates/dashboard.html") ? '    <p>Sin ejemplo: cre\u00e1 tu primera entidad con <code>task new_entity</code>.</p>' : null)
}

// Specs del front que usan la ruta o la API del ejemplo solo como dato de prueba: se cambia el dato.
if (!withSample) {
    [
        "frontend/src/app/page-title.strategy.spec.ts": [["path: 'items', title: 'Items'", "path: 'panel', title: 'Panel'"], ["visit('/items')", "visit('/panel')"], ["'Items \u00b7 ", "'Panel \u00b7 "]],
        "frontend/src/app/pages/server-error/server-error.spec.ts": [["'/items'", "'/dashboard'"]],
        "frontend/src/app/interceptors/error-page.interceptor.spec.ts": [["/api/v1/sample-items", "/api/v1/recursos"]],
        "frontend/src/app/pages/dashboard/dashboard.ts": [["import { RouterLink } from '@angular/router';"+"\n", ""], ["  imports: [RouterLink],"+"\n", ""]],
    ].each { rel, pairs ->
        def f = dir.resolve(rel).toFile()
        if (!f.exists()) { return }
        def text = f.getText("UTF-8")
        def crlf = text.contains("\r\n")
        pairs.each { pair ->
            def from = crlf ? pair[0].replace("\n", "\r\n") : pair[0]
            if (!text.contains(from)) { throw new IllegalStateException("includeSample: ${rel} no contiene '${pair[0]}'") }
            text = text.replace(from, pair[1])
        }
        f.setText(text, "UTF-8")
    }
}

// La superposicion OIDC se borra siempre: ya se aplico o no corresponde.
removePath(dir.resolve("frontend-oidc").toFile())

// El registro de publicaciones de eventos solo va con modulos y base de datos.
if (!caps.contains(",modules,") || !caps.contains(",persistence,")) {
    removePath(dir.resolve("src/main/resources/db/migration/V3__create_event_publication.sql").toFile())
}

// El outbox exige base de datos y un broker; la migracion y el test de humo solo van con la capacidad.
if (caps.contains(",outbox,")) {
    if (!caps.contains(",persistence,")) {
        throw new IllegalStateException("outbox requiere persistence: la tabla vive en la base del servicio")
    }
    if (!caps.contains(",kafka,") && !caps.contains(",jms,") && !caps.contains(",pubsub,")) {
        throw new IllegalStateException("outbox requiere un broker: kafka, rabbitmq o pubsub")
    }
    if (caps.contains(",module-schemas,")) {
        throw new IllegalStateException("outbox todavia no admite module-schemas")
    }
}
if (!caps.contains(",outbox,")) {
    removePath(dir.resolve("src/main/resources/db/migration/V4__create_outbox_events.sql").toFile())
}
if (!caps.contains(",outbox,") || !caps.contains(",kafka,")) {
    removePath(dir.resolve("src/test/java/${pkg}/OutboxKafkaIntegrationTest.java").toFile())
}

// La saga guarda su estado en la base del servicio; la migracion y el ejemplo solo van con la capacidad.
if (caps.contains(",saga,")) {
    if (!caps.contains(",persistence,")) {
        throw new IllegalStateException("saga requiere persistence: el estado de la saga vive en la base del servicio")
    }
    if (caps.contains(",module-schemas,")) {
        throw new IllegalStateException("saga no se combina con module-schemas: las tablas saga_* viven en un solo esquema")
    }
}
if (!caps.contains(",saga,")) {
    removePath(dir.resolve("src/main/resources/db/migration/V5__create_saga_tables.sql").toFile())
}
if (!caps.contains(",saga,") || !withSample) {
    [
        "src/main/java/${pkg}/infrastructure/config/SampleItemSagaConfig.java",
        "src/test/java/${pkg}/SampleItemSagaIntegrationTest.java",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}

// jobs, webhook y eventsourcing guardan su estado en la base del servicio (tablas sin esquema propio), como la saga.
["jobs", "webhook", "eventsourcing"].each { cap ->
    if (caps.contains(",${cap},")) {
        if (!caps.contains(",persistence,")) {
            throw new IllegalStateException("${cap} requiere persistence: su estado vive en la base del servicio")
        }
        if (caps.contains(",module-schemas,")) {
            throw new IllegalStateException("${cap} no se combina con module-schemas: sus tablas viven en un solo esquema")
        }
    }
}
if (!caps.contains(",jobs,")) {
    removePath(dir.resolve("src/main/resources/db/migration/V6__create_jobs_table.sql").toFile())
}
if (!caps.contains(",eventsourcing,")) {
    removePath(dir.resolve("src/main/resources/db/migration/V8__create_event_store.sql").toFile())
}
if (!caps.contains(",webhook,")) {
    removePath(dir.resolve("src/main/resources/db/migration/V7__create_webhook_tables.sql").toFile())
}

// Base en Neon (SDD-019): solo cambia a donde se conecta el servicio desplegado.
if (caps.contains(",db-neon,") && !caps.contains(",persistence,")) {
    throw new IllegalStateException("db-neon requiere persistence")
}
if (!caps.contains(",db-neon,")) {
    [
        "tools/neon_env.py",
        "tools/test_neon_env.py",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}

// Escalado en local (SDD-014): varias instancias exigen estado fuera del proceso.
if (caps.contains(",scale-local,")) {
    if (!caps.contains(",persistence,")) {
        throw new IllegalStateException("scale-local requiere persistence: sin base cada instancia tendria sus propios datos")
    }
    if (caps.contains(",kafka,") || caps.contains(",oidc-auth,")) {
        throw new IllegalStateException("scale-local todavia no admite kafka ni oidc-auth: anuncian direcciones localhost")
    }
} else {
    removePath(dir.resolve("compose.scale.yml").toFile())
    removePath(dir.resolve("scale").toFile())
}

// Organizacion por modulos (capacidad modules): <paquete>/<modulo>/<capa>. Sin ella queda por capas.
if (!caps.contains(",module-schemas,")) {
    removePath(dir.resolve("src/test/java/${pkg}/ModuleSchemasTest.java").toFile())
} else if (!caps.contains(",modules,") || !caps.contains(",persistence,")) {
    throw new IllegalStateException("module-schemas requiere modules y persistence")
}

if (!caps.contains(",modules,")) {
    ["ModularityTest.java", "ModuleTablesTest.java", "ModuleBoundariesTest.java"].each { removePath(dir.resolve("src/test/java/${pkg}/${it}").toFile()) }
    removePath(dir.resolve("tools/Scaffold.java").toFile())
    return
}

def basePackage = request.properties.get("package")
def moduleOf = { String name ->
    if (name.contains("SampleItem") || (withSample && name.startsWith("WebController"))) { return "sampleitem" }
    if (name ==~ /.*(Auth|User|Role|Jwt|Oidc|Login|Register|Registration|Token|Password|Credentials|Security|Bcrypt|MeController|MeResponse|WebProperties|ErrorPages|WebHybrid).*/) {
        return "identity"
    }
    return "shared"
}

def javaRoots = ["src/main/java", "src/test/java"].collect { dir.resolve("${it}/${pkg}") }
def moved = [] // [source, target, oldPackage, newPackage, simpleName]
javaRoots.each { root ->
    def files = []
    root.toFile().eachFileRecurse { f -> if (f.name.endsWith(".java") && f.name != "package-info.java" && f.parentFile != root.toFile()) { files << f.toPath() } }
    files.each { source ->
        def relative = root.relativize(source)
        def simple = relative.fileName.toString() - ".java"
        def module = moduleOf(simple)
        def layer = relative.parent.toString().replace('\\', '.').replace('/', '.')
        moved << [source, root.resolve(module).resolve(relative), basePackage + "." + layer, basePackage + "." + module + "." + layer, simple]
    }
}

moved.each { source, target, oldPackage, newPackage, simple ->
    Files.createDirectories(target.parent)
    def info = source.parent.resolve("package-info.java")
    if (Files.exists(info) && !Files.exists(target.parent.resolve("package-info.java"))) {
        target.parent.resolve("package-info.java").toFile().setText(info.toFile().getText("UTF-8").replace(oldPackage + ";", newPackage + ";"), "UTF-8")
    }
    Files.move(source, target)
}

// Referencias: nombres completos, y los imports que antes no hacian falta por estar en el mismo paquete.
def sortImports = { String text ->
    def lines = text.readLines()
    def imports = lines.findAll { it.startsWith("import ") }.unique()
    if (!imports) { return text }
    def first = lines.findIndexOf { it.startsWith("import ") }
    def last = lines.findLastIndexOf { it.startsWith("import ") }
    def statics = imports.findAll { it.startsWith("import static ") }.sort { it - ";" }
    def regular = imports.findAll { !it.startsWith("import static ") }.sort { it - ";" }
    def block = statics + (statics && regular ? [""] : []) + regular
    return (lines.subList(0, first) + block + lines.subList(last + 1, lines.size())).join("\n") + "\n"
}

def allJava = []
javaRoots.each { root -> root.toFile().eachFileRecurse { f -> if (f.name.endsWith(".java") && f.name != "package-info.java") { allJava << f } } }
def targets = moved.collectEntries { [(it[1].toFile()): it] }
allJava.each { f ->
    def text = f.getText("UTF-8").replace("\r\n", "\n")
    def own = targets[f]
    def oldPackage = own ? own[2] : basePackage
    def newPackage = own ? own[3] : basePackage
    if (own) { text = text.replaceFirst("(?m)^package .*;", "package ${newPackage};") }
    moved.each { m -> text = text.replaceAll(java.util.regex.Pattern.quote("${m[2]}.${m[4]}") + "\\b", "${m[3]}.${m[4]}") }
    def code = text.replaceAll(/(?s)\/\*.*?\*\//, "").replaceAll(/(?m)\/\/.*$/, "").replaceAll(/(?m)^import .*$/, "")
    def missing = moved.findAll { m ->
        m[2] == oldPackage && m[3] != newPackage && code =~ /\b${m[4]}\b/
    }.collect { "import ${it[3]}.${it[4]};" }
    if (missing) { text = text.replaceFirst("(?m)^package .*;\n", { it + "\n" + missing.join("\n") + "\n" }) }
    f.setText(sortImports(text), "UTF-8")
}

// Los paquetes por capa que quedaron sin clases se borran.
javaRoots.each { root ->
    ["api", "application", "domain", "infrastructure"].each { layer ->
        def old = root.resolve(layer).toFile()
        if (!old.exists()) { return }
        def hasClasses = false
        old.eachFileRecurse { f -> if (f.name.endsWith(".java") && f.name != "package-info.java") { hasClasses = true } }
        if (!hasClasses) { old.deleteDir() }
    }
}

// shared es un modulo abierto: lo puede usar cualquiera, pero no debe depender de los demas.
def shared = dir.resolve("src/main/java/${pkg}/shared")
Files.createDirectories(shared)
shared.resolve("package-info.java").toFile().setText("""@ApplicationModule(type = ApplicationModule.Type.OPEN)
package ${basePackage}.shared;

import org.springframework.modulith.ApplicationModule;
""".toString(), "UTF-8")

// Un schema por modulo: SQL y @Table calificados, y cada migracion en db/migration/<modulo>.
if (caps.contains(",module-schemas,")) {
    def owners = [app_user: "identity", sample_item: "sampleitem"]
    def sources = []
    dir.resolve("src").toFile().eachFileRecurse { f -> if (f.file && (f.name.endsWith(".java") || f.name.endsWith(".sql"))) { sources << f } }
    sources.each { f ->
        def original = f.getText("UTF-8")
        def text = original
        owners.each { table, module ->
            text = text.replace('@Table(name = "' + table + '")', '@Table(schema = "' + module + '", name = "' + table + '")')
            text = text.replaceAll("(?i)\\b(from|into|update|join|table if not exists)(\\s+)" + table + "\\b", { all, verb, space -> "${verb}${space}${module}.${table}" })
        }
        if (text != original) { f.setText(text, "UTF-8") }
    }
    def migrations = dir.resolve("src/main/resources/db/migration")
    owners.each { table, module ->
        def found = migrations.toFile().listFiles()?.find { it.name ==~ ("V\\d+__create_" + table + "\\.sql") }
        if (found) {
            def target = migrations.resolve(module)
            Files.createDirectories(target)
            target.resolve(found.name).toFile().setText("CREATE SCHEMA IF NOT EXISTS ${module};\n\n" + found.getText("UTF-8"), "UTF-8")
            found.delete()
        }
    }
}
