#!/usr/bin/env python3
"""Smoke del archetype: instala el reactor (SNAPSHOT), genera un servicio real y le corre `mvn verify`.

Detecta lo que el reactor solo no ve: desfases de versiones que recien aparecen al arrancar el contexto
de un servicio generado (por ejemplo, opentelemetry-api fijado por un BOM distinto del SDK de Boot).

Uso:
  python tools/smoke_archetype.py                       # usa el repositorio Maven por defecto
  python tools/smoke_archetype.py --repo-local DIR      # repositorio aislado: no toca el ~/.m2
  python tools/smoke_archetype.py --capabilities core,errors
  python tools/smoke_archetype.py --include-sample false --then-new-entity   # sin el CRUD de ejemplo, y luego una entidad real
  python tools/smoke_archetype.py --matrix                                   # combinaciones de SDD-009, con y sin ejemplo
  python tools/smoke_archetype.py --check-negative                           # includeSample invalido y marcadores ausentes deben fallar
  python tools/smoke_archetype.py --check-ui                                 # SDD-010: maquetas, new_entity --ui=thymeleaf y e2e de web-ui
  python tools/smoke_archetype.py --check-ui --run-e2e                       # ademas corre la suite Playwright generada (Node + Chromium)
"""
import argparse
import hashlib
import os
import pathlib
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
# Mismo conjunto que el servicio de referencia (student).
DEFAULT_CAPABILITIES = (
    "core,observability,errors,openapi,http-audit,security,jwt,config,persistence,httpclient,"
    "testing,jwt-auth,spa,bootui,new-entity-tool"
)


# Combinaciones minimas de SDD-009: (nombre, capacidades, valores de includeSample a probar).
MATRIX = [
    ("defecto", DEFAULT_CAPABILITIES, ("true", "false")),
    ("core-errors", "core,errors", ("true", "false")),
    ("web-ui-persistence", "core,errors,security,persistence,web-ui", ("false",)),
    ("web-ui-users-persistence", "core,errors,security,persistence,web-ui,web-ui-users", ("false",)),
    ("oidc-spa", "core,errors,security,oidc,oidc-auth,spa", ("false",)),
    ("modules-persistence-jwt", "core,errors,security,jwt,persistence,jwt-auth,modules,new-entity-tool", ("false",)),
    ("module-schemas-redis", "core,errors,security,jwt,persistence,jwt-auth,redis,modules,module-schemas,new-entity-tool",
     ("true",)),
    ("scale-local", "core,errors,security,jwt,persistence,jwt-auth,redis,mail,scale-local", ("true",)),
    ("scale-local-web", "core,errors,security,persistence,web-ui,mongo,jms,scale-local", ("false",)),
    ("db-neon", "core,errors,observability,openapi,testing,persistence,db-neon", ("true",)),
    ("jwt-resource", "core,errors,observability,openapi,persistence,testing,jwt-resource", ("false",)),
    ("outbox-kafka", "core,errors,observability,openapi,persistence,testing,kafka,outbox", ("false",)),
    # Estilos de API (ADR-019): REST siempre, mas GraphQL y/o gRPC; con ejemplo cada uno llama a los mismos casos de uso.
    ("graphql-persistence", "core,errors,observability,openapi,testing,persistence,graphql", ("true",)),
    ("grpc-persistence", "core,errors,observability,openapi,testing,persistence,grpc", ("true",)),
    ("jwt-resource-api-styles", "core,errors,observability,openapi,testing,jwt-resource,graphql,grpc", ("false",)),
    ("graphql-grpc-persistence", "core,errors,observability,openapi,testing,persistence,graphql,grpc", ("true",)),
    # Saga (ADR-018): con ejemplo trae la saga de 2 pasos con su test; sin ejemplo, dependencia, migracion y propiedades.
    ("saga-persistence", "core,errors,observability,openapi,testing,persistence,saga", ("true",)),
    ("saga-outbox-kafka", "core,errors,observability,openapi,testing,persistence,outbox,kafka,saga", ("false",)),
    # jobs y webhook: dependencia, migracion y propiedades (sin ejemplo).
    ("jobs-webhook-persistence", "core,errors,observability,openapi,testing,persistence,jobs,webhook", ("false",)),
    # Event sourcing: dependencia, migracion y propiedades (sin ejemplo), solo y con outbox para CQRS.
    ("eventsourcing-outbox-kafka", "core,errors,observability,openapi,testing,persistence,outbox,kafka,eventsourcing",
     ("false",)),
    # La combinacion del lab eShop: todo junto.
    ("lab-eshop", "core,errors,observability,openapi,security,jwt,persistence,testing,jwt-auth,spa,redis,modules,"
     "module-schemas,new-entity-tool,scale-local", ("true", "false")),
]
# Capacidades que el groovy rechaza con un mensaje claro: (capacidades, texto esperado).
API_STYLE_NEGATIVES = [
    ("core,errors,security,persistence,web-ui,graphql", "graphql no se combina con web-ui"),
    ("core,errors,security,persistence,web-ui,grpc", "grpc no se combina con web-ui"),
]
SAGA_NEGATIVES = [
    ("core,errors,saga", "saga requiere persistence"),
    ("core,errors,persistence,modules,module-schemas,saga", "saga no se combina con module-schemas"),
]
EVENTSOURCING_NEGATIVES = [
    ("core,errors,eventsourcing", "eventsourcing requiere persistence"),
    ("core,errors,persistence,modules,module-schemas,eventsourcing", "eventsourcing no se combina con module-schemas"),
]
JOBS_WEBHOOK_NEGATIVES = [
    ("core,errors,jobs", "jobs requiere persistence"),
    ("core,errors,webhook", "webhook requiere persistence"),
    ("core,errors,persistence,modules,module-schemas,jobs", "jobs no se combina con module-schemas"),
    ("core,errors,persistence,modules,module-schemas,webhook", "webhook no se combina con module-schemas"),
]
NEW_ENTITY_FIELDS = ["Alumno", "nombre:String", "edad:Integer"]
# Lo que no puede quedar en un servicio generado sin ejemplo. `/items` solo cuenta como ruta (no `/api/items`).
SAMPLE_PATTERNS = [re.compile(p) for p in (r"SampleItem", r"sample[-_]items?", r"ItemService", r"(?<![\w])/items\b")]
SKIP_DIRS = {"target", "node_modules", ".git", ".angular", "dist"}
SKIP_FILES = {"package-lock.json"}
MARKER_FILE = "archetype-resources/frontend/src/app/app.routes.ts"

# SDD-010: sin persistence para no depender de Docker. La entidad cubre los 8 tipos y opcionales.
UI_CAPABILITIES = "core,errors,security,web-ui,new-entity-tool"
UI_ENTITY_FIELDS = [
    "Ficha", "nombre:String", "edad:Integer", "visitas:Long", "precio:BigDecimal", "activo:Boolean",
    "fechaAlta:LocalDate", "creadoEn:Instant", "codigo:UUID", "nota:String?", "peso:BigDecimal?", "ref:UUID?",
]
MAQUETAS = tuple(f"maquetas/thymeleaf/{name}.html" for name in ("list", "form", "detail"))
UI_SERVICE_FILES = MAQUETAS + (
    "tools/NewEntityUi.java", "e2e/package.json", "e2e/package-lock.json", "e2e/playwright.config.ts",
    "e2e/tests/support.ts", "e2e/tests/acceso.spec.ts",
)
MARKER_TEXT = "marca-de-maqueta-editada"


def _repo_flag(repo_local):
    return [f"-Dmaven.repo.local={repo_local}"] if repo_local else []


def install_cmd(mvn, repo_local):
    return [mvn, "-B", "-ntp", *_repo_flag(repo_local), "-DskipTests", "install"]


def generate_cmd(mvn, repo_local, artifact_id, capabilities, include_sample="true"):
    return [
        mvn, "-B", "-ntp", *_repo_flag(repo_local), "archetype:generate",
        "-DarchetypeGroupId=com.nacionservicios.emv",
        "-DarchetypeArtifactId=microservice-hexagonal-archetype",
        "-DarchetypeVersion=2.0.0-SNAPSHOT",
        "-DgroupId=dev.smoke", f"-DartifactId={artifact_id}", "-Dversion=0.0.1-SNAPSHOT",
        f"-Dpackage=dev.smoke.{artifact_id.replace('-', '')}", f"-Dcapabilities={capabilities}", f"-DincludeSample={include_sample}",
        "-DinteractiveMode=false",
    ]


def verify_cmd(mvn, repo_local):
    return [mvn, "-B", "-ntp", *_repo_flag(repo_local), "verify"]


def new_entity_cmd(fields=NEW_ENTITY_FIELDS, ui=None):
    return ["java", "tools/NewEntity.java", *fields, *([f"--ui={ui}"] if ui else [])]


def tree_snapshot(root):
    """Ruta -> hash de cada archivo propio del servicio: sirve para probar que un aborto no escribio nada."""
    root = pathlib.Path(root)
    return {
        path.relative_to(root).as_posix(): hashlib.sha256(path.read_bytes()).hexdigest()
        for path in root.rglob("*")
        if path.is_file() and not SKIP_DIRS & set(path.relative_to(root).parts)
    }


def find_sample_residues(root):
    """Lista `ruta:linea: texto` de cada referencia al ejemplo que sobrevive en el arbol generado."""
    root = pathlib.Path(root)
    hits = []
    for path in sorted(root.rglob("*")):
        rel = path.relative_to(root)
        if not path.is_file() or SKIP_DIRS & set(rel.parts) or path.name in SKIP_FILES:
            continue
        try:
            lines = path.read_text(encoding="utf-8").splitlines()
        except (UnicodeDecodeError, OSError):
            continue
        for number, line in enumerate(lines, 1):
            if any(pattern.search(line) for pattern in SAMPLE_PATTERNS):
                hits.append(f"{rel.as_posix()}:{number}: {line.strip()[:120]}")
    return hits


def _run(cmd, cwd):
    print("+", " ".join(cmd), flush=True)
    return subprocess.run(cmd, cwd=cwd, check=False).returncode


def _capture(cmd, cwd):
    print("+", " ".join(cmd), flush=True)
    done = subprocess.run(cmd, cwd=cwd, check=False, capture_output=True, text=True, encoding="utf-8", errors="replace")
    return done.returncode, done.stdout + done.stderr


def scale_images(compose_text):
    """Imagenes de nginx y k6 que entrega el compose generado (Renovate las actualiza ahi)."""
    return tuple(re.search(rf"image:\s*({name}:\S+)", compose_text).group(1) for name in ("nginx", "grafana/k6"))


def check_scale(service, capabilities):
    """SDD-014: compose valido, nginx acepta cada reparto y k6 carga el escenario. Sin Docker se omite."""
    compose = service / "compose.scale.yml"
    wanted = "scale-local" in capabilities.split(",")
    if compose.exists() != wanted or (service / "scale").exists() != wanted:
        print(f"ERROR: los archivos de scale-local no corresponden a la capacidad (pedida: {wanted})", file=sys.stderr)
        return False
    if not wanted or shutil.which("docker") is None:
        return True
    if _run(["docker", "compose", "-f", "compose.scale.yml", "--profile", "load", "config", "-q"], service):
        return False
    nginx_image, k6_image = scale_images(compose.read_text(encoding="utf-8"))
    scale = (service / "scale").resolve()
    nginx = scale / "nginx"
    for upstream in sorted(nginx.glob("upstream-*.conf")):
        if _run(["docker", "run", "--rm", "--add-host", "api-1:127.0.0.1", "--add-host", "api-2:127.0.0.1",
                 "-v", f"{nginx / 'server.conf'}:/etc/nginx/conf.d/default.conf:ro",
                 "-v", f"{upstream}:/etc/nginx/conf.d/upstream.conf:ro", nginx_image, "nginx", "-t"], service):
            return False
    return _run(["docker", "run", "--rm", "-v", f"{scale}:/scale:ro", k6_image, "inspect", "/scale/smoke.js"], service) == 0


def check_db_neon(service, capabilities):
    """SDD-019: con db-neon el render.yaml no declara base y vienen la tarea y el script de Neon."""
    wanted = "db-neon" in capabilities.split(",")
    render = (service / "render.yaml").read_text(encoding="utf-8")
    if (service / "tools" / "neon_env.py").exists() != wanted or ("DB_MIGRATION_URL" in render) != wanted:
        return False
    if not wanted:
        return True
    return "databases:" not in render and _run([sys.executable, "-B", "-m", "unittest", "test_neon_env"], service / "tools") == 0


def run_case(mvn, repo_local, name, capabilities, include_sample, then_new_entity, workdir):
    """Genera un servicio, busca residuos si no lleva ejemplo y corre `mvn verify` (y una entidad nueva si se pide)."""
    artifact = f"probe-{name}-{include_sample}".replace("_", "-")
    if _run(generate_cmd(mvn, repo_local, artifact, capabilities, include_sample), workdir):
        print(f"ERROR [{name}/{include_sample}]: fallo la generacion del servicio", file=sys.stderr)
        return False
    service = pathlib.Path(workdir) / artifact
    if not check_scale(service, capabilities):
        print(f"ERROR [{name}/{include_sample}]: el entorno de escalado no es valido", file=sys.stderr)
        return False
    if not check_db_neon(service, capabilities):
        print(f"ERROR [{name}/{include_sample}]: los archivos de db-neon no corresponden a la capacidad", file=sys.stderr)
        return False
    if include_sample == "false":
        residues = find_sample_residues(service)
        if residues:
            print(f"ERROR [{name}/false]: quedan referencias al ejemplo:", *residues, sep="\n  ", file=sys.stderr)
            return False
    if _run(verify_cmd(mvn, repo_local), service):
        print(f"ERROR [{name}/{include_sample}]: el servicio generado no pasa `mvn verify`", file=sys.stderr)
        return False
    if then_new_entity:
        if _run(new_entity_cmd(), service) or _run(verify_cmd(mvn, repo_local), service):
            print(f"ERROR [{name}/{include_sample}]: la entidad nueva no compila o no pasa `mvn verify`", file=sys.stderr)
            return False
    print(f"OK [{name}/{include_sample}]")
    return True


def _archetype_jar():
    jar = ROOT / "microservice-hexagonal-archetype" / "target" / "microservice-hexagonal-archetype-2.0.0-SNAPSHOT.jar"
    return jar if jar.exists() else None


def _strip_markers(jar, target):
    """Copia el jar del archetype sin los marcadores sample:* de un archivo del molde (A7)."""
    with zipfile.ZipFile(jar) as source, zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as out:
        for item in source.infolist():
            data = source.read(item.filename)
            if item.filename == MARKER_FILE:
                text = data.decode("utf-8")
                data = "".join(line for line in text.splitlines(keepends=True) if "sample:" not in line).encode("utf-8")
            out.writestr(item, data)


def check_negative(mvn, repo_local, workdir):
    """A8: includeSample invalido falla con mensaje claro. A7: un molde sin marcadores falla nombrando el archivo."""
    ok = True
    code, out = _capture(generate_cmd(mvn, repo_local, "neg-flag", "core,errors", "quizas"), workdir)
    if code == 0 or "includeSample debe ser true o false" not in out:
        print("ERROR: includeSample=quizas deberia fallar con un mensaje claro", file=sys.stderr)
        ok = False
    jar = _archetype_jar()
    if jar is None:
        print("ERROR: falta el jar del archetype (corre sin --skip-install)", file=sys.stderr)
        return False
    # El molde sin marcadores se instala en un repositorio Maven aparte: el del usuario no se toca.
    isolated = str(pathlib.Path(workdir) / "neg-m2")
    source = pathlib.Path(workdir) / "neg-src"
    source.mkdir(exist_ok=True)
    _strip_markers(jar, source / "mutado.jar")
    (source / "pom.xml").write_text(
        '<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion>'
        "<groupId>com.nacionservicios.emv</groupId><artifactId>microservice-hexagonal-archetype</artifactId>"
        "<version>2.0.0-SNAPSHOT</version><packaging>jar</packaging></project>", encoding="utf-8")
    code, out = _capture([mvn, "-B", "-ntp", f"-Dmaven.repo.local={isolated}", "install:install-file",
                          f"-Dfile={source / 'mutado.jar'}", f"-DpomFile={source / 'pom.xml'}"], workdir)
    if code:
        print("ERROR: no se pudo instalar el molde sin marcadores:", out[-500:], file=sys.stderr)
        return False
    spa_caps = "core,errors,security,jwt,persistence,jwt-auth,spa"
    for flag in ("true", "false"):
        code, out = _capture(generate_cmd(mvn, isolated, f"neg-markers-{flag}", spa_caps, flag), workdir)
        if code == 0 or "app.routes.ts no tiene los marcadores" not in out:
            print(f"ERROR: un molde sin marcadores deberia fallar nombrando el archivo (includeSample={flag})", file=sys.stderr)
            ok = False
    code, out = _capture(generate_cmd(mvn, repo_local, "neg-scale", "core,errors,scale-local"), workdir)
    if code == 0 or "scale-local requiere persistence" not in out:
        print("ERROR: scale-local sin persistence deberia fallar con un mensaje claro", file=sys.stderr)
        ok = False
    code, out = _capture(generate_cmd(mvn, repo_local, "neg-neon", "core,errors,db-neon"), workdir)
    if code == 0 or "db-neon requiere persistence" not in out:
        print("ERROR: db-neon sin persistence deberia fallar con un mensaje claro", file=sys.stderr)
        ok = False
    for index, (caps, expected) in enumerate(API_STYLE_NEGATIVES):
        code, out = _capture(generate_cmd(mvn, repo_local, f"neg-api-{index}", caps), workdir)
        if code == 0 or expected not in out:
            print(f"ERROR: {caps} deberia fallar con '{expected}'", file=sys.stderr)
            ok = False
    for index, (caps, expected) in enumerate(SAGA_NEGATIVES):
        code, out = _capture(generate_cmd(mvn, repo_local, f"neg-saga-{index}", caps), workdir)
        if code == 0 or expected not in out:
            print(f"ERROR: {caps} deberia fallar con '{expected}'", file=sys.stderr)
            ok = False
    for index, (caps, expected) in enumerate(EVENTSOURCING_NEGATIVES):
        code, out = _capture(generate_cmd(mvn, repo_local, f"neg-es-{index}", caps), workdir)
        if code == 0 or expected not in out:
            print(f"ERROR: {caps} deberia fallar con '{expected}'", file=sys.stderr)
            ok = False
    for index, (caps, expected) in enumerate(JOBS_WEBHOOK_NEGATIVES):
        code, out = _capture(generate_cmd(mvn, repo_local, f"neg-jw-{index}", caps), workdir)
        if code == 0 or expected not in out:
            print(f"ERROR: {caps} deberia fallar con '{expected}'", file=sys.stderr)
            ok = False
    print("OK [negativos]" if ok else "ERROR [negativos]")
    return ok


def _fail(message, detail=""):
    print(f"ERROR [ui]: {message}", detail[-3000:], file=sys.stderr)
    return False


def _expect_abort(service, label, expected, fields=NEW_ENTITY_FIELDS, ui="thymeleaf"):
    """`new_entity --ui` debe salir con error, decir por que y no escribir nada."""
    before = tree_snapshot(service)
    code, out = _capture(new_entity_cmd(fields, ui), service)
    if code == 0:
        return _fail(f"{label}: deberia abortar", out)
    missing = [text for text in expected if text not in out]
    if missing:
        return _fail(f"{label}: el mensaje no menciona {missing}", out)
    if tree_snapshot(service) != before:
        return _fail(f"{label}: aborto pero escribio archivos")
    print(f"OK [ui/{label}]")
    return True


def _generate(mvn, repo_local, artifact, capabilities, include_sample, workdir):
    code, out = _capture(generate_cmd(mvn, repo_local, artifact, capabilities, include_sample), workdir)
    if code:
        _fail(f"fallo la generacion de {artifact}", out)
        return None
    return pathlib.Path(workdir) / artifact


def _check_ui_aborts(service, plain):
    maqueta = service / "maquetas" / "thymeleaf" / "list.html"
    original = maqueta.read_text(encoding="utf-8")
    results = [
        _expect_abort(plain, "sin web-ui", ["web-ui"]),
        _expect_abort(service, "react", ["react", "no esta disponible"], ui="react"),
        _expect_abort(service, "angular sin spa", ["spa"], ui="angular"),
        _expect_abort(service, "front desconocido", ["vue"], ui="vue"),
        _expect_abort(service, "path reservado", ["dashboard"], fields=[*NEW_ENTITY_FIELDS, "--path=dashboard"]),
    ]
    maqueta.write_text(original + "\n<p>{{inventado}}</p>\n", encoding="utf-8")
    results.append(_expect_abort(service, "placeholder desconocido", ["{{inventado}}", "list.html"]))
    maqueta.write_text(original.replace("{{Entity}}", "X"), encoding="utf-8")
    results.append(_expect_abort(service, "sin Entity", ["{{Entity}}", "list.html"]))
    maqueta.write_text(original.replace("<!--@fields-->", "").replace("<!--@/fields-->", ""), encoding="utf-8")
    results.append(_expect_abort(service, "sin bloque de campos", ["@fields", "list.html"]))
    maqueta.unlink()
    results.append(_expect_abort(service, "maqueta faltante", ["list.html"]))
    moved = service / "maquetas-fuera"
    (service / "maquetas").rename(moved)
    results.append(_expect_abort(service, "sin carpeta", ["maquetas/thymeleaf"]))
    moved.rename(service / "maquetas")
    maqueta.write_text(original, encoding="utf-8")
    existing = service / "src" / "main" / "resources" / "templates" / "alumno" / "list.html"
    existing.parent.mkdir(parents=True)
    existing.write_text("propio", encoding="utf-8")
    results.append(_expect_abort(service, "destino existente", ["list.html", "no se pisa"]))
    shutil.rmtree(existing.parent)
    return all(results)


def _check_arch_rule(mvn, repo_local, service, package_dir, package):
    """Prueba negativa: una clase de api.web que usa domain.model hace fallar ArchitectureTest."""
    intruder = service / "src" / "main" / "java" / package_dir / "api" / "web" / "Intruso.java"
    intruder.write_text(
        f"package {package}.api.web;\n\nimport {package}.domain.model.Paged;\n\n"
        "final class Intruso {\n    private Intruso() {}\n\n    static int total(Paged<String> page) {\n"
        "        return page.content().size();\n    }\n}\n", encoding="utf-8")
    code, out = _capture([mvn, "-B", "-ntp", *_repo_flag(repo_local), "test", "-Dtest=ArchitectureTest",
                          "-Dsurefire.failIfNoSpecifiedTests=false", "-Dspotless.check.skip=true"], service)
    intruder.unlink()
    if code == 0 or "Intruso" not in out or "api.web" not in out:
        return _fail("ArchitectureTest deberia fallar si api.web depende de domain.model", out)
    print("OK [ui/regla ArchUnit]")
    return True


def run_e2e(service):
    npm = shutil.which("npm")
    if not npm:
        return _fail("falta npm en el PATH")
    e2e = service / "e2e"
    for cmd in ([npm, "ci"], [npm, "run", "install-browsers"], [npm, "test"]):
        if _run(cmd, e2e):
            return _fail(f"fallo `{' '.join(cmd[1:])}` en la suite e2e generada")
    return True


def check_ui(mvn, repo_local, workdir, with_e2e):
    """SDD-010 fase 1 y suite e2e de web-ui, sin persistence (no necesita Docker)."""
    service = _generate(mvn, repo_local, "ui-probe", UI_CAPABILITIES, "true", workdir)
    plain = _generate(mvn, repo_local, "ui-plain", "core,errors,new-entity-tool", "true", workdir)
    bare = _generate(mvn, repo_local, "ui-bare", UI_CAPABILITIES, "false", workdir)
    if not (service and plain and bare):
        return False
    ok = True
    missing = [rel for rel in (*UI_SERVICE_FILES, "e2e/tests/ejemplo.spec.ts") if not (service / rel).is_file()]
    if missing:
        return _fail(f"el servicio con web-ui no trae {missing}")
    extra = [rel for rel in ("maquetas", "e2e", "tools/NewEntityUi.java") if (plain / rel).exists()]
    if extra:
        ok = _fail(f"sin web-ui no deberian existir {extra}")
    if (bare / "e2e/tests/ejemplo.spec.ts").exists() or not (bare / "e2e/tests/acceso.spec.ts").is_file():
        ok = _fail("sin ejemplo la suite e2e debe traer solo acceso")
    ok = _check_ui_aborts(service, plain) and ok

    maqueta = service / "maquetas" / "thymeleaf" / "list.html"
    maqueta.write_text(maqueta.read_text(encoding="utf-8").replace("</main>", f"<p>{MARKER_TEXT}</p>\n</main>"), encoding="utf-8")
    if _run(verify_cmd(mvn, repo_local), service):
        return _fail("el servicio con web-ui no pasa `mvn verify`")
    code, out = _capture(new_entity_cmd(UI_ENTITY_FIELDS, "thymeleaf"), service)
    if code:
        return _fail("new_entity --ui=thymeleaf fallo", out)
    screen = service / "src" / "main" / "resources" / "templates" / "ficha" / "list.html"
    if MARKER_TEXT not in screen.read_text(encoding="utf-8"):
        ok = _fail("la pantalla generada no sale de la maqueta del servicio")
    if not (service / "e2e" / "tests" / "ficha.spec.ts").is_file():
        ok = _fail("falta e2e/tests/ficha.spec.ts")
    code, out = _capture(new_entity_cmd(NEW_ENTITY_FIELDS, "thymeleaf"), service)
    if code:
        return _fail("la segunda entidad con pantalla fallo", out)
    if _run(verify_cmd(mvn, repo_local), service):
        return _fail("las pantallas generadas no pasan `mvn verify`")
    ok = _check_arch_rule(mvn, repo_local, service, "dev/smoke/uiprobe", "dev.smoke.uiprobe") and ok
    if with_e2e:
        # La prueba de la regla dejo clases compiladas del intruso: se limpia antes de levantar la app.
        ok = not _run([mvn, "-B", "-ntp", "-q", *_repo_flag(repo_local), "clean"], service) and run_e2e(service) and ok
    print("OK [ui]" if ok else "ERROR [ui]")
    return ok


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--repo-local", help="repositorio Maven aislado (no toca el ~/.m2)")
    parser.add_argument("--capabilities", default=DEFAULT_CAPABILITIES)
    parser.add_argument("--include-sample", choices=("true", "false"), default="true",
                        help="genera con o sin el CRUD de ejemplo (por defecto true)")
    parser.add_argument("--then-new-entity", action="store_true", help="tras el verify, genera una entidad y repite el verify")
    parser.add_argument("--matrix", action="store_true", help="corre las combinaciones minimas de SDD-009 (ignora --capabilities)")
    parser.add_argument("--only", help="con --matrix, solo las filas con estos nombres (separados por coma)")
    parser.add_argument("--check-negative", action="store_true", help="solo verifica los fallos esperados del groovy (A7, A8)")
    parser.add_argument("--check-ui", action="store_true", help="solo SDD-010: maquetas, new_entity --ui y e2e de web-ui")
    parser.add_argument("--run-e2e", action="store_true", help="con --check-ui, corre la suite Playwright generada")
    parser.add_argument("--skip-install", action="store_true", help="no reinstala el reactor (ya instalado con los cambios actuales)")
    parser.add_argument("--workdir", help="carpeta donde generar (se conserva); por defecto una temporal")
    args = parser.parse_args()

    mvn = shutil.which("mvn")
    if not mvn:
        print("ERROR: falta mvn en el PATH", file=sys.stderr)
        return 1
    # El settings del servicio generado lee estas variables; para el smoke alcanza con valores de relleno.
    os.environ.setdefault("GH_PACKAGES_USER", "local")
    os.environ.setdefault("GH_PACKAGES_TOKEN", "local")

    if not args.skip_install and _run(install_cmd(mvn, args.repo_local), ROOT):
        print("ERROR: fallo la instalacion del reactor", file=sys.stderr)
        return 1
    if args.matrix:
        cases = [(name, caps, flag, name == "defecto" and flag == "false") for name, caps, flags in MATRIX for flag in flags
                 if not args.only or name in args.only.split(",")]
    else:
        cases = [("probe", args.capabilities, args.include_sample, args.then_new_entity)]
    holder = tempfile.TemporaryDirectory(prefix="smoke-archetype-") if not args.workdir else None
    workdir = args.workdir or holder.name
    pathlib.Path(workdir).mkdir(parents=True, exist_ok=True)
    try:
        if args.check_negative:
            return 0 if check_negative(mvn, args.repo_local, workdir) else 1
        if args.check_ui:
            return 0 if check_ui(mvn, args.repo_local, workdir, args.run_e2e) else 1
        failed = [f"{name}/{flag}" for name, caps, flag, entity in cases
                  if not run_case(mvn, args.repo_local, name, caps, flag, entity, workdir)]
    finally:
        if holder:
            holder.cleanup()
    if failed:
        print("ERROR: fallaron:", ", ".join(failed), file=sys.stderr)
        return 1
    print("OK: el servicio generado compila y pasa sus tests")
    return 0


if __name__ == "__main__":
    sys.exit(main())
