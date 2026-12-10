import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Pantallas Thymeleaf de una entidad ({@code NewEntity ... --ui=thymeleaf}). Valida las maquetas de
 * {@code maquetas/thymeleaf} y devuelve los archivos a escribir; no escribe nada por si mismo.
 */
final class NewEntityUi {

    private static final List<String> MAQUETAS = List.of("list.html", "form.html", "detail.html");
    private static final Set<String> NEEDS_FIELDS = Set.of("list.html", "form.html");
    private static final Set<String> GLOBALS = Set.of("Entity", "entity", "entities", "path");
    private static final Set<String> FIELD_TOKENS = Set.of("field.name", "field.label", "field.input", "field.required");
    /** Rutas que ya usa el molde. */
    private static final Set<String> RESERVED_PATHS =
            Set.of("actuator", "api", "dashboard", "error", "login", "logout", "register", "webjars");

    private static final String BLOCK_START = "<!--@fields-->";
    private static final String BLOCK_END = "<!--@/fields-->";
    private static final Pattern BLOCK =
            Pattern.compile("(?s)[ \\t]*<!--@fields-->[ \\t]*\\r?\\n?(.*?)[ \\t]*<!--@/fields-->[ \\t]*\\r?\\n?");
    private static final Pattern MARKER = Pattern.compile("<!--@(/?)([^>]*?)-->");
    // Se excluye ${{...}} y *{{...}}: es la sintaxis de conversion propia de Thymeleaf.
    private static final Pattern PLACEHOLDER = Pattern.compile("(?<![$*#@~])\\{\\{([^{}]*)\\}\\}");

    private static final String REQUIRED = "message = \"El campo es obligatorio\"";

    private final NewEntity.Spec spec;
    private final NewEntity.Project project;
    private final String e;
    private final String v;

    private NewEntityUi(NewEntity.Spec spec, NewEntity.Project project) {
        this.spec = spec;
        this.project = project;
        this.e = spec.entity();
        this.v = NewEntity.lowerFirst(spec.entity());
    }

    static Map<Path, String> generate(NewEntity.Spec spec, NewEntity.Project project) throws IOException {
        var ui = new NewEntityUi(spec, project);
        ui.checkService();
        var maquetas = ui.readMaquetas();
        var out = new LinkedHashMap<Path, String>();
        ui.templates(maquetas, out);
        ui.java(out);
        ui.test(out);
        if (!project.has("persistence")) {
            ui.inMemoryTest(out);
        }
        ui.e2e(out);
        return out;
    }

    // ---------------------------------------------------------------- validacion

    private void checkService() {
        if (RESERVED_PATHS.contains(spec.path())) {
            throw new IllegalStateException("la ruta /" + spec.path() + " ya la usa el molde: elegir otra con --path=");
        }
        if (v.equals("error")) {
            throw new IllegalStateException("la entidad Error chocaria con templates/error: elegir otro nombre");
        }
        var navEntry = project.modules() ? project.java("shared/api/web", "NavEntry.java") : project.java("api/web", "NavEntry.java");
        if (!Files.exists(navEntry)) {
            throw new IllegalStateException("falta " + navEntry + " (menu de pantallas, del molde 2.7.0 en adelante)");
        }
    }

    private Map<String, String> readMaquetas() throws IOException {
        var dir = project.root().resolve("maquetas").resolve("thymeleaf");
        if (!Files.isDirectory(dir)) {
            throw new IllegalStateException("no existe maquetas/thymeleaf: restaurarla desde git o copiarla de un servicio"
                    + " nuevo con web-ui (debe tener " + String.join(", ", MAQUETAS) + ")");
        }
        var problems = new ArrayList<String>();
        var content = new LinkedHashMap<String, String>();
        for (var name : MAQUETAS) {
            var file = dir.resolve(name);
            if (!Files.isRegularFile(file)) {
                problems.add(name + ": falta la maqueta");
                continue;
            }
            var text = Files.readString(file, StandardCharsets.UTF_8);
            validate(name, text, problems);
            content.put(name, text);
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("maquetas/thymeleaf no es valida (ver maquetas/thymeleaf/README.md):\n  "
                    + String.join("\n  ", problems));
        }
        return content;
    }

    private static void validate(String name, String text, List<String> problems) {
        var open = false;
        var markers = MARKER.matcher(text);
        while (markers.find()) {
            var closing = !markers.group(1).isEmpty();
            if (!markers.group(2).equals("fields")) {
                problems.add(name + ": bloque desconocido " + markers.group());
            } else if (closing != open) {
                problems.add(name + ": " + BLOCK_START + " y " + BLOCK_END + " no estan balanceados");
                return;
            } else {
                open = !open;
            }
        }
        if (open) {
            problems.add(name + ": falta " + BLOCK_END);
            return;
        }
        if (!text.contains("{{Entity}}")) {
            problems.add(name + ": falta el marcador {{Entity}}");
        }
        if (NEEDS_FIELDS.contains(name) && !BLOCK.matcher(text).find()) {
            problems.add(name + ": falta el bloque de campos " + BLOCK_START + " ... " + BLOCK_END);
        }
        var inside = BLOCK.matcher(text).results().map(r -> r.group(1)).collect(Collectors.joining());
        var outside = BLOCK.matcher(text).replaceAll("");
        unknown(name, inside, true, problems);
        unknown(name, outside, false, problems);
    }

    private static void unknown(String name, String text, boolean inBlock, List<String> problems) {
        var found = PLACEHOLDER.matcher(text);
        while (found.find()) {
            var token = found.group(1);
            if (!GLOBALS.contains(token) && !(inBlock && FIELD_TOKENS.contains(token))) {
                problems.add(name + ": marcador desconocido " + found.group()
                        + (FIELD_TOKENS.contains(token) ? " fuera del bloque de campos" : ""));
            }
        }
    }

    // ---------------------------------------------------------------- plantillas

    private void templates(Map<String, String> maquetas, Map<Path, String> out) {
        var dir = project.root().resolve("src/main/resources/templates").resolve(v);
        maquetas.forEach((name, text) -> out.put(dir.resolve(name), screen(text)));
    }

    private String screen(String maqueta) {
        var expanded = BLOCK.matcher(maqueta).replaceAll(block -> java.util.regex.Matcher.quoteReplacement(
                spec.fields().stream().map(f -> block.group(1)
                        .replace("{{field.name}}", f.name())
                        .replace("{{field.label}}", label(f))
                        .replace("{{field.input}}", input(f))
                        .replace("{{field.required}}", String.valueOf(!f.optional()))).collect(Collectors.joining())));
        return expanded
                .replace("{{Entity}}", e)
                .replace("{{entity}}", v)
                .replace("{{entities}}", NewEntity.plural(v))
                .replace("{{path}}", spec.path());
    }

    private static String label(NewEntity.Field field) {
        var words = NewEntity.upperFirst(NewEntity.snake(field.name()).replace('_', ' '));
        return field.type().equals("Instant") ? words + " (UTC)" : words;
    }

    private static String input(NewEntity.Field field) {
        var attributes = switch (field.type()) {
            case "Integer", "Long" -> "type=\"number\" step=\"1\"";
            case "BigDecimal" -> "type=\"number\" step=\"0.01\"";
            case "Boolean" -> "type=\"checkbox\"";
            case "LocalDate" -> "type=\"date\"";
            case "Instant" -> "type=\"datetime-local\" step=\"1\"";
            case "UUID" -> "type=\"text\" maxlength=\"36\"";
            default -> "type=\"text\" maxlength=\"255\"";
        };
        // Un checkbox con required obligaria a marcarlo: false es un valor valido.
        var required = field.optional() || field.type().equals("Boolean") ? "" : " required";
        return "<input " + attributes + " th:field=\"*{" + field.name() + "}\"" + required + "/>";
    }

    // ---------------------------------------------------------------- codigo

    /** Paquete de una clase del molde: con modulos vive en su modulo (shared o identity), no en el de la entidad. */
    private String platform(String module, String name) {
        return project.basePackage() + (project.modules() ? "." + module : "") + "." + name;
    }

    private String render(String template) {
        return template
                .replace("@@PKG@@", project.basePackage())
                .replace("@@E@@", e)
                .replace("@@v@@", v)
                .replace("@@PATH@@", spec.path());
    }

    private Set<String> typeImports() {
        return spec.fields().stream().map(NewEntity.Field::importName).filter(n -> n != null)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static String imports(Set<String> names) {
        return names.stream().map(n -> "import " + n + ";").collect(Collectors.joining("\n"));
    }

    private void java(Map<Path, String> out) {
        out.put(project.java("application/dto", e + "PageDto.java"), render("""
                package @@PKG@@.application.dto;

                import @@PKG@@.domain.model.@@E@@;
                import @@PKG@@.domain.model.Paged;
                import java.util.List;

                /** Pagina de @@E@@ para las pantallas: asi api.web no toca el modelo de dominio. */
                public record @@E@@PageDto(List<@@E@@Dto> content, int page, int size, long totalElements) {

                    public static @@E@@PageDto from(Paged<@@E@@> result) {
                        return new @@E@@PageDto(result.content().stream().map(@@E@@Dto::from).toList(), result.page(), result.size(),
                                result.totalElements());
                    }

                    public int totalPages() {
                        return (int) ((totalElements + size - 1) / size);
                    }
                }
                """));

        var viewImports = typeImports();
        viewImports.add("java.util.UUID");
        viewImports.add(render("@@PKG@@.application.dto.@@E@@Dto"));
        out.put(project.java("api/web", e + "View.java"), render("""
                package @@PKG@@.api.web;

                %s

                /** Lo que muestran las pantallas de @@E@@. */
                public record @@E@@View(UUID id, %s) {

                    public static @@E@@View from(@@E@@Dto dto) {
                        return new @@E@@View(dto.id(), %s);
                    }
                }
                """).formatted(imports(viewImports),
                spec.fields().stream().map(f -> f.type() + " " + f.name()).collect(Collectors.joining(", ")),
                spec.fields().stream().map(f -> "dto." + f.name() + "()").collect(Collectors.joining(", "))));

        form(out);
        controller(out);

        var navImport = project.modules() ? "import " + platform("shared", "api.web.NavEntry") + ";\n" : "";
        out.put(project.java("api/web", e + "NavEntry.java"), render("""
                package @@PKG@@.api.web;

                %simport org.springframework.stereotype.Component;

                /** Enlace de @@E@@ en el menu. */
                @Component
                public class @@E@@NavEntry implements NavEntry {

                    @Override
                    public String label() {
                        return "@@E@@";
                    }

                    @Override
                    public String path() {
                        return "/@@PATH@@";
                    }
                }
                """).formatted(navImport));
    }

    private static String formType(NewEntity.Field field) {
        return switch (field.type()) {
            case "Instant" -> "LocalDateTime";
            case "UUID" -> "String";
            default -> field.type();
        };
    }

    private static List<String> constraints(NewEntity.Field field) {
        var annotations = new ArrayList<String>();
        var textual = field.type().equals("String") || field.type().equals("UUID");
        if (!field.optional() && !field.type().equals("Boolean")) {
            annotations.add((textual ? "@NotBlank(" : "@NotNull(") + REQUIRED + ")");
        }
        switch (field.type()) {
            case "String" -> annotations.add("@Size(max = 255, message = \"Hasta 255 caracteres\")");
            case "BigDecimal" -> annotations.add("@Digits(integer = 10, fraction = 2, message = \"Hasta 10 enteros y 2 decimales\")");
            case "UUID" -> annotations.add("@Pattern(regexp = UUID_OR_EMPTY, message = \"No es un UUID valido\")");
            case "LocalDate" -> annotations.add("@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)");
            case "Instant" -> annotations.add("@DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)");
            default -> {
            }
        }
        return annotations;
    }

    private void form(Map<Path, String> out) {
        var names = new TreeSet<String>();
        names.add(render("@@PKG@@.api.request.@@E@@Request"));
        names.add(render("@@PKG@@.application.dto.@@E@@Dto"));
        names.add("org.jspecify.annotations.NullUnmarked");
        var declarations = new StringBuilder();
        var from = new StringBuilder();
        var arguments = new ArrayList<String>();
        var accessors = new StringBuilder();
        var hasUuid = false;
        for (var f : spec.fields()) {
            var type = formType(f);
            var annotations = constraints(f);
            for (var annotation : annotations) {
                var simple = annotation.substring(1, annotation.indexOf('('));
                names.add(simple.equals("DateTimeFormat")
                        ? "org.springframework.format.annotation.DateTimeFormat"
                        : "jakarta.validation.constraints." + simple);
            }
            if (f.importName() != null && !f.type().equals("Instant") && !f.type().equals("UUID")) {
                names.add(f.importName());
            }
            annotations.forEach(a -> declarations.append("    ").append(a).append('\n'));
            declarations.append("    private ").append(type).append(' ').append(f.name())
                    .append(f.type().equals("Boolean") ? " = Boolean.FALSE" : "").append(";\n\n");

            var get = "dto." + f.name() + "()";
            var value = switch (f.type()) {
                case "Instant" -> {
                    names.add("java.time.LocalDateTime");
                    names.add("java.time.ZoneOffset");
                    names.add("java.time.temporal.ChronoUnit");
                    yield get + " == null ? null : LocalDateTime.ofInstant(" + get + ", ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS)";
                }
                case "UUID" -> {
                    hasUuid = true;
                    names.add("java.util.UUID");
                    yield get + " == null ? null : " + get + ".toString()";
                }
                default -> get;
            };
            from.append("        form.").append(f.name()).append(" = ").append(value).append(";\n");
            arguments.add(switch (f.type()) {
                case "Instant" -> f.name() + " == null ? null : " + f.name() + ".toInstant(ZoneOffset.UTC)";
                case "UUID" -> f.name() + " == null || " + f.name() + ".isEmpty() ? null : UUID.fromString(" + f.name() + ")";
                default -> f.name();
            });

            // Convencion JavaBean: con la segunda letra mayuscula (xCoord) el nombre no se capitaliza.
            var suffix = f.name().length() > 1 && Character.isUpperCase(f.name().charAt(1))
                    ? f.name() : NewEntity.upperFirst(f.name());
            accessors.append("""

                    public %1$s get%2$s() {
                        return %3$s;
                    }

                    public void set%2$s(%1$s %3$s) {
                        this.%3$s = %3$s;
                    }
                """.formatted(type, suffix, f.name()));
        }
        var constant = hasUuid ? """
                    private static final String UUID_OR_EMPTY =
                            "|[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

                """ : "";
        out.put(project.java("api/web", e + "Form.java"), render("""
                package @@PKG@@.api.web;

                %s

                /** Datos del formulario de @@E@@. Mutable porque Spring enlaza por setters; las fechas con hora van en UTC. */
                @NullUnmarked
                public class @@E@@Form {

                %s%s    public static @@E@@Form from(@@E@@Dto dto) {
                        var form = new @@E@@Form();
                %s        return form;
                    }

                    public @@E@@Request toRequest() {
                        return new @@E@@Request(%s);
                    }
                %s}
                """).formatted(imports(names), constant, declarations, from,
                String.join(",\n                ", arguments), accessors));
    }

    private void controller(Map<Path, String> out) {
        out.put(project.java("api/web", e + "WebController.java"), render("""
                package @@PKG@@.api.web;

                import @@PKG@@.application.dto.@@E@@Dto;
                import @@PKG@@.application.dto.@@E@@PageDto;
                import @@PKG@@.domain.exception.@@E@@NotFoundException;
                import @@PKG@@.domain.port.in.Create@@E@@UseCase;
                import @@PKG@@.domain.port.in.Delete@@E@@UseCase;
                import @@PKG@@.domain.port.in.Get@@E@@UseCase;
                import @@PKG@@.domain.port.in.List@@E@@UseCase;
                import @@PKG@@.domain.port.in.Update@@E@@UseCase;
                import jakarta.validation.Valid;
                import java.util.UUID;
                import org.springframework.http.HttpStatus;
                import org.springframework.stereotype.Controller;
                import org.springframework.ui.Model;
                import org.springframework.validation.BindingResult;
                import org.springframework.web.bind.annotation.ExceptionHandler;
                import org.springframework.web.bind.annotation.GetMapping;
                import org.springframework.web.bind.annotation.ModelAttribute;
                import org.springframework.web.bind.annotation.PathVariable;
                import org.springframework.web.bind.annotation.PostMapping;
                import org.springframework.web.bind.annotation.RequestMapping;
                import org.springframework.web.bind.annotation.RequestParam;
                import org.springframework.web.bind.annotation.ResponseStatus;

                /** Pantallas de @@E@@. Sin logica de negocio: delega en los puertos de entrada, igual que el controller REST. */
                @Controller
                @RequestMapping("/@@PATH@@")
                public class @@E@@WebController {

                    private static final int PAGE_SIZE = 20;

                    private final Create@@E@@UseCase createUseCase;
                    private final Get@@E@@UseCase getUseCase;
                    private final List@@E@@UseCase listUseCase;
                    private final Update@@E@@UseCase updateUseCase;
                    private final Delete@@E@@UseCase deleteUseCase;

                    public @@E@@WebController(Create@@E@@UseCase createUseCase, Get@@E@@UseCase getUseCase,
                            List@@E@@UseCase listUseCase, Update@@E@@UseCase updateUseCase, Delete@@E@@UseCase deleteUseCase) {
                        this.createUseCase = createUseCase;
                        this.getUseCase = getUseCase;
                        this.listUseCase = listUseCase;
                        this.updateUseCase = updateUseCase;
                        this.deleteUseCase = deleteUseCase;
                    }

                    @GetMapping
                    String list(@RequestParam(defaultValue = "0") int page, Model model) {
                        var result = @@E@@PageDto.from(listUseCase.list(Math.max(page, 0), PAGE_SIZE));
                        if (result.content().isEmpty() && result.page() > 0) {
                            return "redirect:/@@PATH@@";
                        }
                        model.addAttribute("items", result.content().stream().map(@@E@@View::from).toList());
                        model.addAttribute("page", result.page());
                        model.addAttribute("totalPages", result.totalPages());
                        return "@@v@@/list";
                    }

                    @GetMapping("/new")
                    String createForm(Model model) {
                        model.addAttribute("form", new @@E@@Form());
                        return "@@v@@/form";
                    }

                    @PostMapping
                    String create(@Valid @ModelAttribute("form") @@E@@Form form, BindingResult errors) {
                        if (errors.hasErrors()) {
                            return "@@v@@/form";
                        }
                        var created = @@E@@Dto.from(createUseCase.create(form.toRequest().toData()));
                        return "redirect:/@@PATH@@/" + created.id();
                    }

                    @GetMapping("/{id}")
                    String detail(@PathVariable UUID id, Model model) {
                        model.addAttribute("item", @@E@@View.from(@@E@@Dto.from(getUseCase.getById(id))));
                        return "@@v@@/detail";
                    }

                    @GetMapping("/{id}/edit")
                    String editForm(@PathVariable UUID id, Model model) {
                        model.addAttribute("form", @@E@@Form.from(@@E@@Dto.from(getUseCase.getById(id))));
                        model.addAttribute("id", id);
                        return "@@v@@/form";
                    }

                    @PostMapping("/{id}")
                    String update(@PathVariable UUID id, @Valid @ModelAttribute("form") @@E@@Form form, BindingResult errors,
                            Model model) {
                        if (errors.hasErrors()) {
                            model.addAttribute("id", id);
                            return "@@v@@/form";
                        }
                        updateUseCase.update(id, form.toRequest().toData());
                        return "redirect:/@@PATH@@/" + id;
                    }

                    @PostMapping("/{id}/delete")
                    String delete(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page) {
                        deleteUseCase.delete(id);
                        return "redirect:/@@PATH@@?page=" + Math.max(page, 0);
                    }

                    @ExceptionHandler(@@E@@NotFoundException.class)
                    @ResponseStatus(HttpStatus.NOT_FOUND)
                    String notFound() {
                        return "error/404";
                    }
                }
                """));
    }

    // ---------------------------------------------------------------- pruebas

    /** Texto que el navegador enviaria para un valor de ejemplo del campo. */
    private static String formValue(NewEntity.Field field, boolean alt) {
        return switch (field.type()) {
            case "Instant" -> alt ? "2027-02-20T11:00:00" : "2026-01-15T10:00:00";
            default -> field.json(alt).replace("\"", "");
        };
    }

    private static String invalidValue(NewEntity.Field field) {
        return field.type().equals("String") ? "\"x\".repeat(256)" : "\"no-valido\"";
    }

    private void test(Map<Path, String> out) {
        var usersInDb = project.has("web-ui-users") || project.has("web-ui-hybrid");
        var names = typeImports();
        names.add("java.util.UUID");
        names.add("java.util.List");
        for (var simple : List.of("domain.exception.@@E@@NotFoundException", "domain.model.@@E@@", "domain.model.@@E@@Data",
                "domain.model.Paged", "domain.port.in.Create@@E@@UseCase", "domain.port.in.Delete@@E@@UseCase",
                "domain.port.in.Get@@E@@UseCase", "domain.port.in.List@@E@@UseCase", "domain.port.in.Update@@E@@UseCase")) {
            names.add(render("@@PKG@@." + simple));
        }
        names.add(platform("identity", "infrastructure.config.WebSecurityConfig"));
        if (usersInDb) {
            names.add(platform("identity", "domain.port.out.UserRepository"));
        }
        if (project.modules()) {
            names.add(platform("shared", "api.web.ModelTypeAssertions"));
        }
        var samples = spec.fields().stream().map(f -> f.sample(false)).collect(Collectors.joining(", "));
        var params = spec.fields().stream()
                .map(f -> "\n                .param(\"" + f.name() + "\", \"" + formValue(f, false) + "\")")
                .collect(Collectors.joining());

        var required = spec.fields().stream().filter(f -> !f.optional() && !f.type().equals("Boolean")).toList();
        var invalid = required.isEmpty() ? List.of(spec.fields().get(0)) : required;
        var badParam = required.isEmpty()
                ? ".param(\"" + invalid.get(0).name() + "\", " + invalidValue(invalid.get(0)) + ")" : "";
        var errorFields = invalid.stream().map(f -> "\"" + f.name() + "\"").collect(Collectors.joining(", "));
        var errorText = required.isEmpty() ? ""
                : "\n                .andExpect(content().string(containsString(\"El campo es obligatorio\")))";
        var first = spec.fields().get(0);

        var userMock = usersInDb ? """

                    @MockitoBean
                    private UserRepository users;
                """ : "";
        out.put(project.test("api/web", e + "WebControllerTest.java"), render("""
                package @@PKG@@.api.web;

                import static org.hamcrest.Matchers.containsString;
                import static org.mockito.ArgumentMatchers.any;
                import static org.mockito.ArgumentMatchers.eq;
                import static org.mockito.Mockito.doThrow;
                import static org.mockito.Mockito.verify;
                import static org.mockito.Mockito.verifyNoInteractions;
                import static org.mockito.Mockito.when;
                import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
                import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
                import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

                %s
                import org.junit.jupiter.api.Test;
                import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
                import org.springframework.context.annotation.Import;
                import org.springframework.http.MediaType;
                import org.springframework.security.test.context.support.WithMockUser;
                import org.springframework.test.context.TestConstructor;
                import org.springframework.test.context.TestPropertySource;
                import org.springframework.test.context.bean.override.mockito.MockitoBean;
                import org.springframework.test.web.servlet.MockMvc;
                import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

                @WebMvcTest(@@E@@WebController.class)
                @Import(WebSecurityConfig.class)
                @TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
                @TestPropertySource(properties = {"app.web.username=test", "app.web.password=test"})
                class @@E@@WebControllerTest {

                    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

                    private final MockMvc mockMvc;

                    @MockitoBean
                    private Create@@E@@UseCase createUseCase;

                    @MockitoBean
                    private Get@@E@@UseCase getUseCase;

                    @MockitoBean
                    private List@@E@@UseCase listUseCase;

                    @MockitoBean
                    private Update@@E@@UseCase updateUseCase;

                    @MockitoBean
                    private Delete@@E@@UseCase deleteUseCase;
                %s
                    @@E@@WebControllerTest(MockMvc mockMvc) {
                        this.mockMvc = mockMvc;
                    }

                    private static @@E@@Data data() {
                        return new @@E@@Data(%s);
                    }

                    private static @@E@@ item() {
                        return new @@E@@(ID, %s);
                    }

                    private static MockHttpServletRequestBuilder filled(String url) {
                        return post(url).with(csrf())%s;
                    }

                    @Test
                    void list_whenAnonymous_thenRedirectsToLogin() throws Exception {
                        mockMvc.perform(get("/@@PATH@@").accept(MediaType.TEXT_HTML))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/login"));
                        verifyNoInteractions(listUseCase);
                    }

                    @Test
                    @WithMockUser
                    void list_whenItems_thenShowsThemWithoutDomainObjects() throws Exception {
                        when(listUseCase.list(0, 20)).thenReturn(new Paged<>(List.of(item()), 0, 20, 1));

                        var result = mockMvc.perform(get("/@@PATH@@"))
                                .andExpect(status().isOk())
                                .andExpect(view().name("@@v@@/list"))
                                .andExpect(content().string(containsString("/@@PATH@@/" + ID)))
                                .andReturn();

                        ModelTypeAssertions.assertNoDomainTypes(result);
                    }

                    @Test
                    @WithMockUser
                    void list_whenPagePastTheEnd_thenGoesBackToFirstPage() throws Exception {
                        when(listUseCase.list(3, 20)).thenReturn(new Paged<>(List.of(), 3, 20, 1));

                        mockMvc.perform(get("/@@PATH@@").param("page", "3")).andExpect(redirectedUrl("/@@PATH@@"));
                    }

                    @Test
                    @WithMockUser
                    void createForm_whenRequested_thenShowsEmptyForm() throws Exception {
                        mockMvc.perform(get("/@@PATH@@/new"))
                                .andExpect(status().isOk())
                                .andExpect(content().string(containsString("name=\\"%s\\"")));
                    }

                    @Test
                    @WithMockUser
                    void create_whenValid_thenSavesAndRedirectsToDetail() throws Exception {
                        when(createUseCase.create(any(@@E@@Data.class))).thenReturn(item());

                        mockMvc.perform(filled("/@@PATH@@")).andExpect(redirectedUrl("/@@PATH@@/" + ID));

                        verify(createUseCase).create(data());
                    }

                    @Test
                    @WithMockUser
                    void create_whenInvalid_thenShowsErrorsPerField() throws Exception {
                        mockMvc.perform(post("/@@PATH@@").with(csrf())%s)
                                .andExpect(status().isOk())
                                .andExpect(view().name("@@v@@/form"))
                                .andExpect(model().attributeHasFieldErrors("form", %s))%s;

                        verifyNoInteractions(createUseCase);
                    }

                    @Test
                    @WithMockUser
                    void detail_whenExists_thenShowsItWithoutDomainObjects() throws Exception {
                        when(getUseCase.getById(ID)).thenReturn(item());

                        var result = mockMvc.perform(get("/@@PATH@@/" + ID))
                                .andExpect(status().isOk())
                                .andExpect(content().string(containsString("%s")))
                                .andReturn();

                        ModelTypeAssertions.assertNoDomainTypes(result);
                    }

                    @Test
                    @WithMockUser
                    void detail_whenNotFound_thenReturns404() throws Exception {
                        when(getUseCase.getById(ID)).thenThrow(new @@E@@NotFoundException(ID));

                        mockMvc.perform(get("/@@PATH@@/" + ID)).andExpect(status().isNotFound());
                    }

                    @Test
                    @WithMockUser
                    void editForm_whenExists_thenShowsItWithoutDomainObjects() throws Exception {
                        when(getUseCase.getById(ID)).thenReturn(item());

                        var result = mockMvc.perform(get("/@@PATH@@/" + ID + "/edit"))
                                .andExpect(status().isOk())
                                .andExpect(content().string(containsString("action=\\"/@@PATH@@/" + ID + "\\"")))
                                .andReturn();

                        ModelTypeAssertions.assertNoDomainTypes(result);
                    }

                    @Test
                    @WithMockUser
                    void update_whenValid_thenSavesAndRedirectsToDetail() throws Exception {
                        mockMvc.perform(filled("/@@PATH@@/" + ID)).andExpect(redirectedUrl("/@@PATH@@/" + ID));

                        verify(updateUseCase).update(eq(ID), eq(data()));
                    }

                    @Test
                    @WithMockUser
                    void update_whenInvalid_thenShowsForm() throws Exception {
                        mockMvc.perform(post("/@@PATH@@/" + ID).with(csrf())%s)
                                .andExpect(status().isOk())
                                .andExpect(view().name("@@v@@/form"));

                        verifyNoInteractions(updateUseCase);
                    }

                    @Test
                    @WithMockUser
                    void delete_whenExists_thenRedirectsToList() throws Exception {
                        mockMvc.perform(post("/@@PATH@@/" + ID + "/delete").with(csrf()))
                                .andExpect(redirectedUrl("/@@PATH@@?page=0"));

                        verify(deleteUseCase).delete(ID);
                    }

                    @Test
                    @WithMockUser
                    void delete_whenNotFound_thenReturns404() throws Exception {
                        doThrow(new @@E@@NotFoundException(ID)).when(deleteUseCase).delete(ID);

                        mockMvc.perform(post("/@@PATH@@/" + ID + "/delete").with(csrf())).andExpect(status().isNotFound());
                    }

                    @Test
                    @WithMockUser
                    void delete_whenNoCsrfToken_thenForbidden() throws Exception {
                        mockMvc.perform(post("/@@PATH@@/" + ID + "/delete")).andExpect(status().isForbidden());

                        verifyNoInteractions(deleteUseCase);
                    }
                }
                """).formatted(imports(names), userMock, samples, samples, params, first.name(), badParam, errorFields,
                errorText, formValue(first, false), badParam));
    }

    /** Sin base de datos nadie mas ejercita el adaptador en memoria: sin esta prueba no se cumple la cobertura. */
    private void inMemoryTest(Map<Path, String> out) {
        var names = typeImports();
        names.add("java.util.UUID");
        names.add(render("@@PKG@@.domain.model.@@E@@"));
        var samples = spec.fields().stream().map(f -> f.sample(false)).collect(Collectors.joining(", "));
        out.put(project.test("infrastructure/persistence", "InMemory" + e + "RepositoryTest.java"), render("""
                package @@PKG@@.infrastructure.persistence;

                import static org.assertj.core.api.Assertions.assertThat;

                %s
                import org.junit.jupiter.api.Test;

                class InMemory@@E@@RepositoryTest {

                    private final InMemory@@E@@Repository repository = new InMemory@@E@@Repository();

                    private static @@E@@ item() {
                        return new @@E@@(UUID.randomUUID(), %s);
                    }

                    @Test
                    void save_whenSameIdTwice_thenKeepsOne() {
                        var item = item();

                        repository.save(item);
                        repository.save(item);

                        assertThat(repository.findById(item.id())).contains(item);
                        assertThat(repository.findAll(0, 10).totalElements()).isEqualTo(1);
                    }

                    @Test
                    void findAll_whenSeveralItems_thenPaged() {
                        repository.save(item());
                        repository.save(item());
                        repository.save(item());

                        assertThat(repository.findAll(0, 2).content()).hasSize(2);
                        assertThat(repository.findAll(1, 2).content()).hasSize(1);
                    }

                    @Test
                    void deleteById_whenRepeated_thenOnlyTheFirstReportsIt() {
                        var saved = repository.save(item());

                        assertThat(repository.deleteById(saved.id())).isTrue();
                        assertThat(repository.deleteById(saved.id())).isFalse();
                    }
                }
                """).formatted(imports(names), samples));
    }

    // ---------------------------------------------------------------- e2e

    private static String typed(NewEntity.Field field, boolean alt) {
        return switch (field.type()) {
            case "String" -> "`" + (alt ? "otro" : "valor") + "-" + field.name() + "-${mark}`";
            default -> "'" + formValue(field, alt) + "'";
        };
    }

    private static String shown(NewEntity.Field field, boolean alt) {
        return switch (field.type()) {
            case "String" -> typed(field, alt);
            case "Instant" -> "'" + formValue(field, alt) + "Z'";
            case "BigDecimal" -> alt ? "'99.50'" : "'10.25'";
            default -> "'" + formValue(field, alt) + "'";
        };
    }

    private static String locator(NewEntity.Field field) {
        return "page.getByLabel('" + label(field) + "', { exact: true })";
    }

    private static String fill(NewEntity.Field field) {
        return "  await " + locator(field) + (field.type().equals("Boolean") ? ".check();" : ".fill(" + typed(field, false) + ");");
    }

    private void e2e(Map<Path, String> out) {
        var tests = project.root().resolve("e2e").resolve("tests");
        if (!Files.exists(tests.resolve("support.ts"))) {
            System.out.println("Aviso: no hay e2e/tests/support.ts, no se genera el spec e2e de " + e);
            return;
        }
        var fills = spec.fields().stream().map(NewEntityUi::fill).collect(Collectors.joining("\n"));
        var checks = spec.fields().stream()
                .map(f -> "  await expect(page.getByRole('main')).toContainText(" + shown(f, false) + ");")
                .collect(Collectors.joining("\n"));
        var editable = spec.fields().stream().filter(f -> !f.type().equals("Boolean")).findFirst();
        var edit = editable.map(f -> "  await " + locator(f) + ".fill(" + typed(f, true) + ");")
                .orElseGet(() -> "  await " + locator(spec.fields().get(0)) + ".uncheck();");
        var editCheck = editable.map(f -> "  await expect(page.getByRole('main')).toContainText(" + shown(f, true) + ");")
                .orElse("  await expect(page.getByRole('main')).toContainText('false');");

        var requiredText = spec.fields().stream().filter(f -> f.type().equals("String") && !f.optional()).findFirst();
        var invalid = requiredText.map(f -> """

                test('un %1$s en blanco muestra el error y no se guarda', async ({ page }) => {
                  const mark = Date.now().toString();
                  await login(page);
                  await page.goto(`${PATH}/new`);
                %2$s
                  await %3$s.fill('   ');
                  await page.getByRole('button', { name: 'Guardar' }).click();
                  await expect(page.getByText('El campo es obligatorio')).toBeVisible();
                  await expect(page).toHaveURL(new RegExp(`${PATH}$`));
                });
                """.formatted(f.name(), fills, locator(f))).orElse("");
        var mark = spec.fields().stream().anyMatch(f -> f.type().equals("String"));

        out.put(tests.resolve(v + ".spec.ts"), render("""
                import { expect, test } from '@playwright/test';
                import { findRow, login } from './support';

                // Generado por tools/NewEntity.java --ui=thymeleaf.
                const PATH = '/@@PATH@@';

                test('sin sesion, la pantalla de @@E@@ manda al login', async ({ page }) => {
                  await page.goto(PATH);
                  await expect(page).toHaveURL(/\\/login/);
                });

                test('alta, listado, edicion y borrado de @@E@@', async ({ page }) => {
                %s  await login(page);
                  await page.goto(`${PATH}/new`);
                %s
                  await page.getByRole('button', { name: 'Guardar' }).click();
                  await expect(page).toHaveURL(new RegExp(`${PATH}/[0-9a-f-]{36}$`));
                  const id = page.url().split('/').pop()!;
                %s

                  await page.getByRole('main').getByText('Editar', { exact: true }).click();
                %s
                  await page.getByRole('button', { name: 'Guardar' }).click();
                  await expect(page).toHaveURL(new RegExp(`${PATH}/${id}$`));
                %s

                  const row = await findRow(page, PATH, id);
                  page.on('dialog', (dialog) => dialog.accept());
                  await row.getByRole('button', { name: 'Borrar' }).click();
                  await expect(row).toHaveCount(0);
                  const gone = await page.goto(`${PATH}/${id}`);
                  expect(gone?.status()).toBe(404);
                });
                %s""").formatted(mark ? "  const mark = Date.now().toString();\n" : "", fills, checks, edit, editCheck, invalid));
    }
}
