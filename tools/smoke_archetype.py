#!/usr/bin/env python3
"""Smoke del archetype: instala el reactor (SNAPSHOT), genera un servicio real y le corre `mvn verify`.

Detecta lo que el reactor solo no ve: desfases de versiones que recien aparecen al arrancar el contexto
de un servicio generado (por ejemplo, opentelemetry-api fijado por un BOM distinto del SDK de Boot).

Uso:
  python tools/smoke_archetype.py                       # usa el repositorio Maven por defecto
  python tools/smoke_archetype.py --repo-local DIR      # repositorio aislado: no toca el ~/.m2
  python tools/smoke_archetype.py --capabilities core,errors
"""
import argparse
import os
import pathlib
import shutil
import subprocess
import sys
import tempfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
# Mismo conjunto que el servicio de referencia (student).
DEFAULT_CAPABILITIES = (
    "core,observability,errors,openapi,http-audit,security,jwt,config,persistence,httpclient,"
    "testing,jwt-auth,spa,bootui,new-entity-tool"
)


def _repo_flag(repo_local):
    return [f"-Dmaven.repo.local={repo_local}"] if repo_local else []


def install_cmd(mvn, repo_local):
    return [mvn, "-B", "-ntp", *_repo_flag(repo_local), "-DskipTests", "install"]


def generate_cmd(mvn, repo_local, artifact_id, capabilities):
    return [
        mvn, "-B", "-ntp", *_repo_flag(repo_local), "archetype:generate",
        "-DarchetypeGroupId=com.nacionservicios.emv",
        "-DarchetypeArtifactId=microservice-hexagonal-archetype",
        "-DarchetypeVersion=2.0.0-SNAPSHOT",
        "-DgroupId=dev.smoke", f"-DartifactId={artifact_id}", "-Dversion=0.0.1-SNAPSHOT",
        f"-Dpackage=dev.smoke.{artifact_id}", f"-Dcapabilities={capabilities}",
        "-DinteractiveMode=false",
    ]


def verify_cmd(mvn, repo_local):
    return [mvn, "-B", "-ntp", *_repo_flag(repo_local), "verify"]


def _run(cmd, cwd):
    print("+", " ".join(cmd), flush=True)
    return subprocess.run(cmd, cwd=cwd, check=False).returncode


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--repo-local", help="repositorio Maven aislado (no toca el ~/.m2)")
    parser.add_argument("--capabilities", default=DEFAULT_CAPABILITIES)
    args = parser.parse_args()

    mvn = shutil.which("mvn")
    if not mvn:
        print("ERROR: falta mvn en el PATH", file=sys.stderr)
        return 1
    # El settings del servicio generado lee estas variables; para el smoke alcanza con valores de relleno.
    os.environ.setdefault("GH_PACKAGES_USER", "local")
    os.environ.setdefault("GH_PACKAGES_TOKEN", "local")

    if _run(install_cmd(mvn, args.repo_local), ROOT):
        print("ERROR: fallo la instalacion del reactor", file=sys.stderr)
        return 1
    with tempfile.TemporaryDirectory(prefix="smoke-archetype-") as tmp:
        if _run(generate_cmd(mvn, args.repo_local, "probe", args.capabilities), tmp):
            print("ERROR: fallo la generacion del servicio", file=sys.stderr)
            return 1
        if _run(verify_cmd(mvn, args.repo_local), pathlib.Path(tmp) / "probe"):
            print("ERROR: el servicio generado no pasa `mvn verify`", file=sys.stderr)
            return 1
    print("OK: el servicio generado compila y pasa sus tests")
    return 0


if __name__ == "__main__":
    sys.exit(main())
