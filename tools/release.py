#!/usr/bin/env python3
"""Prepara una publicacion: CHANGELOG, version por defecto, fecha del catalogo, commit y tag.

Uso:
  python tools/release.py 2.0.13              # escribe, hace commit y crea el tag vX.Y.Z (no sube nada)
  python tools/release.py 2.0.13 --dry-run    # muestra que haria, sin tocar nada
  python tools/release.py 2.0.13 --push       # ademas hace push de la rama y del tag (dispara la publicacion)
  python tools/release.py --backfill          # reconstruye CHANGELOG.md desde los tags existentes

El CHANGELOG sale de los mensajes de commit (`tipo(scope): descripcion`) desde el ultimo tag. La version del
molde en los pom la fija el workflow de publicacion con tools/set_version.py; este script cubre lo que se
repite a mano en el repositorio: version por defecto del selector y de las guias, y `updatedAt` del catalogo.
"""
import argparse
import re
import subprocess
import sys
from collections import OrderedDict
from datetime import date
from pathlib import Path

VERSION_RE = re.compile(r"^\d+\.\d+\.\d+$")
COMMIT_RE = re.compile(r"^(?P<type>[a-z]+)(?:\((?P<scope>[^)]*)\))?!?: (?P<desc>.+)$")
TITLES = OrderedDict([("feat", "Novedades"), ("fix", "Correcciones"), ("otros", "Otros cambios")])
HEADER = (
    "# Changelog\n\n"
    "Todos los cambios relevantes del ecosistema. Se genera con `python tools/release.py X.Y.Z` a partir de los "
    "mensajes de commit (`tipo(scope): descripcion`); no se edita a mano.\n"
)
# Archivos donde la version por defecto del molde esta escrita a mano.
VERSION_FILES = [
    "tools/new_service_ui.py",
    "tools/capability_rules.py",
    "docs/NUEVA_MAQUINA.md",
    "docs/PUBLICAR_Y_CONSUMIR.md",
]
SKIP_PREFIXES = ("chore(release)", "Merge ")


def _key(version: str):
    return tuple(int(part) for part in version.split("."))


def validate_version(new: str, last: str | None) -> None:
    if not VERSION_RE.match(new):
        raise ValueError(f"version invalida: {new!r} (esperado X.Y.Z)")
    if last and _key(new) <= _key(last):
        raise ValueError(f"la version {new} no es mayor que la ultima publicada ({last})")


def group_commits(subjects: list[str]) -> OrderedDict:
    """Agrupa asuntos de commit en feat / fix / otros; omite los de publicacion y los merges."""
    found: dict[str, list[str]] = {key: [] for key in TITLES}
    for subject in subjects:
        subject = subject.strip()
        if not subject or subject.startswith(SKIP_PREFIXES):
            continue
        match = COMMIT_RE.match(subject)
        if match and match["type"] in ("feat", "fix"):
            scope = f"{match['scope']}: " if match["scope"] else ""
            found[match["type"]].append(scope + match["desc"])
        else:
            found["otros"].append(subject)
    return OrderedDict((key, items) for key, items in found.items() if items)


def render_section(version: str, day: str, groups) -> str:
    lines = [f"## [{version}] - {day}", ""]
    if not groups:
        lines += ["Sin cambios registrados.", ""]
    for key, items in groups.items():
        lines += [f"### {TITLES[key]}"] + [f"- {item}" for item in items] + [""]
    return "\n".join(lines).rstrip() + "\n"


def prepend_section(existing: str, section: str) -> str:
    version = re.match(r"## \[([^\]]+)\]", section).group(1)
    if f"## [{version}]" in existing:
        raise ValueError(f"el CHANGELOG ya tiene la version {version}")
    if not existing.strip():
        return HEADER + "\n" + section
    marker = re.search(r"^## \[", existing, re.MULTILINE)
    if not marker:
        return existing.rstrip() + "\n\n" + section
    return existing[: marker.start()] + section + "\n" + existing[marker.start():]


def extract_section(changelog: str, version: str) -> str | None:
    """La seccion de una version del CHANGELOG (para las notas de la publicacion en GitHub), o None si no esta."""
    start = re.search(rf"^## \[{re.escape(version)}\]", changelog, re.MULTILINE)
    if not start:
        return None
    following = re.search(r"^## \[", changelog[start.end():], re.MULTILINE)
    end = start.end() + following.start() if following else len(changelog)
    return changelog[start.start():end].rstrip() + "\n"


def default_version(root: Path) -> str:
    text = (root / "tools" / "new_service_ui.py").read_text(encoding="utf-8")
    match = re.search(r'DEFAULT_VERSION = "(\d+\.\d+\.\d+)"', text)
    if not match:
        raise ValueError("no se encontro DEFAULT_VERSION en tools/new_service_ui.py")
    return match.group(1)


def bump_references(root: Path, new: str) -> list[Path]:
    old = default_version(root)
    pattern = re.compile(rf"(?<![\w.-]){re.escape(old)}(?![\w.-])")
    changed = []
    for rel in VERSION_FILES:
        path = root / rel
        text = path.read_text(encoding="utf-8")
        updated = pattern.sub(new, text)
        if updated != text:
            path.write_text(updated, encoding="utf-8", newline="")
            changed.append(path)
    return changed


def update_catalog_date(root: Path, day: str) -> bool:
    path = root / "catalog.json"
    text = path.read_text(encoding="utf-8")
    updated = re.sub(r'("updatedAt":\s*")[^"]*(")', rf"\g<1>{day}\g<2>", text, count=1)
    if updated == text:
        return False
    path.write_text(updated, encoding="utf-8", newline="")
    return True


def _git(root: Path, *args: str) -> str:
    return subprocess.run(["git", *args], cwd=root, capture_output=True, text=True, check=True).stdout.strip()


def tags(root: Path) -> list[str]:
    return [t for t in _git(root, "tag", "--list", "v*", "--sort=version:refname").splitlines() if t]


def history_sections(root: Path) -> str:
    """Reconstruye el CHANGELOG completo desde los tags (el mas nuevo primero)."""
    all_tags = tags(root)
    sections = []
    for index, tag in enumerate(all_tags):
        rng = f"{all_tags[index - 1]}..{tag}" if index else tag
        subjects = _git(root, "log", rng, "--no-merges", "--pretty=%s").splitlines()
        day = _git(root, "for-each-ref", "--format=%(creatordate:short)", f"refs/tags/{tag}")
        sections.append(render_section(tag[1:], day, group_commits(subjects)))
    return HEADER + "\n" + "\n".join(reversed(sections))


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="Prepara una publicacion del ecosistema")
    parser.add_argument("version", nargs="?")
    parser.add_argument("--dry-run", action="store_true")
    parser.add_argument("--push", action="store_true")
    parser.add_argument("--backfill", action="store_true")
    parser.add_argument("--notes", metavar="VERSION", help="imprime la seccion de esa version del CHANGELOG")
    parser.add_argument("--date", default=date.today().isoformat())
    args = parser.parse_args(argv[1:])
    root = Path(__file__).resolve().parent.parent
    changelog = root / "CHANGELOG.md"

    if args.notes:
        section = extract_section(changelog.read_text(encoding="utf-8"), args.notes) if changelog.exists() else None
        if section is None:
            print(f"error: el CHANGELOG no tiene la version {args.notes}", file=sys.stderr)
            return 3
        print(section)
        return 0

    if args.backfill:
        changelog.write_text(history_sections(root), encoding="utf-8", newline="")
        print(f"CHANGELOG.md reconstruido desde {len(tags(root))} tags")
        return 0
    if not args.version:
        parser.print_help()
        return 2

    last_tags = tags(root)
    last = last_tags[-1][1:] if last_tags else None
    try:
        validate_version(args.version, last)
    except ValueError as error:
        print(f"error: {error}", file=sys.stderr)
        return 1
    if not args.dry_run and _git(root, "status", "--porcelain"):
        print("error: hay cambios sin commitear; commitealos antes de publicar", file=sys.stderr)
        return 1

    subjects = _git(root, "log", f"v{last}..HEAD", "--no-merges", "--pretty=%s").splitlines() if last else []
    section = render_section(args.version, args.date, group_commits(subjects))
    print(section)
    if args.dry_run:
        print(f"(dry-run) {last} -> {args.version}: se actualizarian CHANGELOG.md, {', '.join(VERSION_FILES)} y catalog.json")
        return 0

    existing = changelog.read_text(encoding="utf-8") if changelog.exists() else ""
    changelog.write_text(prepend_section(existing, section), encoding="utf-8", newline="")
    bump_references(root, args.version)
    update_catalog_date(root, args.date)
    _git(root, "add", "-A")
    _git(root, "commit", "-m", f"chore(release): {args.version}")
    _git(root, "tag", f"v{args.version}")
    print(f"Commit y tag v{args.version} creados.")
    if args.push:
        _git(root, "push", "origin", "HEAD", f"v{args.version}")
        print("Rama y tag subidos: la publicacion corre en GitHub Actions.")
    else:
        print(f"Para publicar: git push origin HEAD v{args.version}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
