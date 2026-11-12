#!/usr/bin/env python3
"""Fija la version del ecosistema en todos los archivos que la repiten a mano.

`mvn versions:set` no alcanza: la version tambien esta escrita en la plantilla del servicio (parent y BOM),
en `.platform.json`, en `catalog.json` y en la documentacion del agente. El workflow de publicacion lo usa al
crear un tag `vX.Y.Z`; no hace commit, solo prepara el arbol de trabajo para publicar esa version.

Uso: python tools/set_version.py 2.1.0
"""
import re
import sys
from pathlib import Path

VERSION_RE = re.compile(r"^\d+\.\d+\.\d+(-SNAPSHOT)?$")
ROOT_ARTIFACT = "spring-boot-ecosystem-4x"
SKIP_DIRS = {"target", "node_modules", ".git"}
# Ademas de todos los pom.xml (fuera de target/node_modules).
EXTRA_FILES = [
    "catalog.json",
    "microservice-hexagonal-archetype/src/main/resources/archetype-resources/.platform.json",
    "claude/agents/platform-architect.md",
]


def current_version(root: Path) -> str:
    pom = (root / "pom.xml").read_text(encoding="utf-8")
    match = re.search(rf"<artifactId>{ROOT_ARTIFACT}</artifactId>\s*<version>([^<]+)</version>", pom)
    if not match:
        raise ValueError("no se encontro la version en el pom raiz")
    return match.group(1)


def _targets(root: Path):
    for pom in root.rglob("pom.xml"):
        if not (SKIP_DIRS & set(pom.relative_to(root).parts)):
            yield pom
    for rel in EXTRA_FILES:
        path = root / rel
        if path.exists():
            yield path


def apply(root: Path, new_version: str) -> list[Path]:
    """Reemplaza la version actual por `new_version`. Devuelve los archivos modificados."""
    if not VERSION_RE.match(new_version):
        raise ValueError(f"version invalida: {new_version!r} (esperado X.Y.Z o X.Y.Z-SNAPSHOT)")
    old = current_version(root)
    if old == new_version:
        return []
    pattern = re.compile(rf"(?<![\w.-]){re.escape(old)}(?![\w.-])")
    changed = []
    for path in _targets(root):
        text = path.read_text(encoding="utf-8")
        updated = pattern.sub(new_version, text)
        if updated != text:
            path.write_text(updated, encoding="utf-8", newline="")
            changed.append(path)
    return changed


def main(argv: list[str]) -> int:
    if len(argv) != 2:
        print(__doc__)
        return 2
    root = Path(__file__).resolve().parent.parent
    try:
        old = current_version(root)
        changed = apply(root, argv[1])
    except ValueError as error:
        print(f"error: {error}", file=sys.stderr)
        return 1
    print(f"{old} -> {argv[1]}: {len(changed)} archivos")
    for path in changed:
        print("  ", path.relative_to(root))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
