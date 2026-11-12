import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.StandardCopyOption

def dir = Paths.get(request.outputDirectory, request.artifactId)

// El empaquetado de archetypes descarta .gitignore: viaja como _gitignore y se renombra acá.
Files.move(dir.resolve("_gitignore"), dir.resolve(".gitignore"), StandardCopyOption.REPLACE_EXISTING)

// File.deleteDir() de Groovy solo borra directorios: los archivos sueltos se borran con delete().
def removePath = { File f -> f.isDirectory() ? f.deleteDir() : f.delete() }

def caps = ("," + request.properties.get("capabilities") + ",")
def pkg = request.properties.get("package").replace('.', '/')

if (caps.contains(",web-ui,") && caps.contains(",jwt-auth,")) {
    throw new IllegalStateException("web-ui y jwt-auth son excluyentes: las dos definen la cadena de seguridad web")
}
if (caps.contains(",jwt-auth,") && !caps.contains(",persistence,")) {
    throw new IllegalStateException("jwt-auth requiere la capacidad persistence (usuarios en base de datos)")
}

if (caps.contains(",spa,") && !caps.contains(",jwt-auth,")) {
    throw new IllegalStateException("spa requiere la capacidad jwt-auth (el front se autentica contra /api/auth)")
}

// Archivos de la capacidad web-ui: se generan siempre y se borran si no se eligio.
if (!caps.contains(",web-ui,")) {
    [
        "src/main/java/${pkg}/api/web",
        "src/test/java/${pkg}/api/web",
        "src/main/java/${pkg}/infrastructure/config/WebProperties.java",
        "src/main/java/${pkg}/infrastructure/config/WebSecurityConfig.java",
        "src/main/resources/templates",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}

// Archivos de la capacidad jwt-auth: idem.
if (!caps.contains(",jwt-auth,")) {
    [
        "src/main/java/${pkg}/domain/model/Role.java",
        "src/main/java/${pkg}/domain/model/AppUser.java",
        "src/main/java/${pkg}/domain/model/AuthTokens.java",
        "src/main/java/${pkg}/domain/exception/UsernameAlreadyExistsException.java",
        "src/main/java/${pkg}/domain/exception/InvalidCredentialsException.java",
        "src/main/java/${pkg}/domain/port/in/RegisterUserUseCase.java",
        "src/main/java/${pkg}/domain/port/in/LoginUseCase.java",
        "src/main/java/${pkg}/domain/port/in/RefreshTokenUseCase.java",
        "src/main/java/${pkg}/domain/port/out/UserRepository.java",
        "src/main/java/${pkg}/domain/port/out/PasswordHasher.java",
        "src/main/java/${pkg}/domain/port/out/TokenIssuer.java",
        "src/main/java/${pkg}/application/usecase/AuthUseCaseImpl.java",
        "src/main/java/${pkg}/infrastructure/persistence/UserEntity.java",
        "src/main/java/${pkg}/infrastructure/persistence/UserJpaRepository.java",
        "src/main/java/${pkg}/infrastructure/persistence/JpaUserRepositoryAdapter.java",
        "src/main/java/${pkg}/infrastructure/security",
        "src/main/java/${pkg}/infrastructure/config/AuthProperties.java",
        "src/main/java/${pkg}/infrastructure/config/JwtSecurityConfig.java",
        "src/main/java/${pkg}/api/rest/AuthController.java",
        "src/main/java/${pkg}/api/rest/RegistrationController.java",
        "src/main/java/${pkg}/api/rest/AuthExceptionHandler.java",
        "src/main/java/${pkg}/api/request/LoginRequest.java",
        "src/main/java/${pkg}/api/request/RegisterRequest.java",
        "src/main/java/${pkg}/api/response/AccessTokenResponse.java",
        "src/main/java/${pkg}/api/response/MeResponse.java",
        "src/main/resources/db",
        "src/test/java/${pkg}/domain/AuthUseCaseImplTest.java",
        "src/test/java/${pkg}/api/AuthApiTest.java",
        "src/test/java/${pkg}/api/RegistrationApiTest.java",
        "src/test/java/${pkg}/AuthFlowIntegrationTest.java",
    ].each { rel -> removePath(dir.resolve(rel).toFile()) }
}

// infrastructure/config queda vacio si no se eligio ninguna de las dos.
def cfg = dir.resolve("src/main/java/${pkg}/infrastructure/config").toFile()
if (cfg.exists() && cfg.list().length == 0) { cfg.delete() }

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
    ["frontend/src/index.html", "frontend/src/app/components/navbar/navbar.html"].each { rel ->
        def f = dir.resolve(rel).toFile()
        f.text = f.text.replace("Spring Boot + Angular App", request.artifactId)
    }
}
