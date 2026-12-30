"""Escribe .env.neon con las variables de base de datos de un proyecto Neon, sin mostrar los valores.

Uso: python tools/neon_env.py ID_DE_PROYECTO [--branch RAMA]   (requiere el CLI de Neon con sesion iniciada)
"""
import argparse
import pathlib
import shutil
import subprocess
import sys
from urllib.parse import parse_qs, unquote, urlsplit

TARGET = pathlib.Path(".env.neon")


def _split(url):
    parts = urlsplit(url.strip())
    if parts.scheme not in ("postgres", "postgresql") or not parts.hostname:
        raise ValueError("el CLI de Neon no devolvio una URL de PostgreSQL")
    return parts


def _jdbc(parts):
    query = {k: v[0] for k, v in parse_qs(parts.query).items()}
    params = [f"sslmode={query.get('sslmode', 'require')}"]
    if "channel_binding" in query:
        params.append(f"channelBinding={query['channel_binding']}")
    port = f":{parts.port}" if parts.port else ""
    return f"jdbc:postgresql://{parts.hostname}{port}{parts.path}?{'&'.join(params)}"


def variables(pooled_url, direct_url):
    """La app usa la conexion con pool; Flyway la directa."""
    pooled, direct = _split(pooled_url), _split(direct_url)
    return {
        "DB_URL": _jdbc(pooled),
        "DB_MIGRATION_URL": _jdbc(direct),
        "DB_USERNAME": unquote(pooled.username or ""),
        "DB_PASSWORD": unquote(pooled.password or ""),
    }


def _connection_string(neon, project, branch, pooled):
    cmd = [neon, "connection-string"] + ([branch] if branch else []) + ["--project-id", project]
    result = subprocess.run(cmd + (["--pooled"] if pooled else []), capture_output=True, text=True, timeout=60)
    if result.returncode != 0:
        raise ValueError("fallo 'neon connection-string': revisar 'neon me' y el id del proyecto")
    return result.stdout


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("project")
    parser.add_argument("--branch")
    args = parser.parse_args()
    neon = shutil.which("neon")
    if not neon:
        print("ERROR: falta el CLI de Neon (npm i -g neon)", file=sys.stderr)
        return 1
    try:
        env = variables(_connection_string(neon, args.project, args.branch, True),
                        _connection_string(neon, args.project, args.branch, False))
    except ValueError as error:
        print(f"ERROR: {error}", file=sys.stderr)
        return 1
    TARGET.write_text("".join(f"{k}={v}\n" for k, v in env.items()), encoding="utf-8")
    print(f"{TARGET} escrito con {', '.join(env)}. No lo subas al repositorio.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
