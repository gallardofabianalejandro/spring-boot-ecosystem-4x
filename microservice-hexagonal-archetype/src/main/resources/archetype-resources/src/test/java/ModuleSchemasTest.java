package ${package};

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Cada modulo guarda sus tablas en su propio schema: en las entidades y en las migraciones. */
class ModuleSchemasTest {

    private static final Path ROOT = Path.of("src/main/java", "${package}".split("[.]"));
    private static final Path MIGRATIONS = Path.of("src/main/resources/db/migration");
    private static final Pattern TABLE = Pattern.compile("@Table[(]([^)]*)[)]");
    private static final Pattern CREATE = Pattern.compile("(?i)create\\s+table\\s+(?:if\\s+not\\s+exists\\s+)?([a-z0-9_.]+)");

    @Test
    void entities_whenMapped_thenUseTheSchemaOfTheirModule() throws IOException {
        try (var files = Files.walk(ROOT)) {
            var violations = files.filter(f -> f.toString().endsWith(".java"))
                    .flatMap(f -> TABLE.matcher(read(f))
                            .results()
                            .map(m -> m.group(1))
                            .filter(args -> !args.contains("schema = \"" + ROOT.relativize(f).getName(0) + "\""))
                            .map(args -> ROOT.relativize(f) + ": " + args))
                    .toList();
            assertThat(violations).isEmpty();
        }
    }

    @Test
    void migrations_whenInsideAModuleFolder_thenCreateTablesInThatSchema() throws IOException {
        try (var files = Files.walk(MIGRATIONS)) {
            var violations = files.filter(f -> f.toString().endsWith(".sql") && !f.getParent().equals(MIGRATIONS))
                    .flatMap(f -> CREATE.matcher(read(f))
                            .results()
                            .map(m -> m.group(1))
                            .filter(table -> !table.startsWith(f.getParent().getFileName() + "."))
                            .map(table -> f + ": " + table))
                    .toList();
            assertThat(violations).isEmpty();
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
