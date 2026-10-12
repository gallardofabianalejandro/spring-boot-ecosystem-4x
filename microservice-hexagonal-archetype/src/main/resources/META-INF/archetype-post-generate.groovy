import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.StandardCopyOption

// El empaquetado de archetypes descarta .gitignore: viaja como _gitignore y se renombra acá.
def dir = Paths.get(request.outputDirectory, request.artifactId)
Files.move(dir.resolve("_gitignore"), dir.resolve(".gitignore"), StandardCopyOption.REPLACE_EXISTING)
