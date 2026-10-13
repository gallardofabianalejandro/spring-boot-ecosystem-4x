import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.StandardCopyOption

def dir = Paths.get(request.outputDirectory, request.artifactId)

// El empaquetado de archetypes descarta .gitignore: viaja como _gitignore y se renombra acá.
Files.move(dir.resolve("_gitignore"), dir.resolve(".gitignore"), StandardCopyOption.REPLACE_EXISTING)

// Archivos de la capacidad web-ui: se generan siempre y se borran si no se eligió.
def caps = ("," + request.properties.get("capabilities") + ",")
if (!caps.contains(",web-ui,")) {
    def pkg = request.properties.get("package").replace('.', '/')
    [
        "src/main/java/${pkg}/api/web",
        "src/test/java/${pkg}/api/web",
        "src/main/java/${pkg}/infrastructure/config",
        "src/main/resources/templates",
    ].each { rel -> dir.resolve(rel).toFile().deleteDir() }
}
