"""Reglas del selector de capacidades. Sin ventana, sin dependencias: se prueba aparte.

El catalogo (catalog.json) es la unica fuente de reglas; aca solo se interpretan.
"""
import json
from pathlib import Path

CATALOG = Path(__file__).resolve().parent.parent / "catalog.json"


def load(path=CATALOG):
    data = json.loads(Path(path).read_text(encoding="utf-8"))
    items = [c for c in data["capabilities"] + data["archetypeOptions"] if c.get("status") == "available"]
    return {c["id"]: c for c in items}


def alternatives(req):
    return [a.strip() for a in req.split("|")]


def conflicts_of(cat, selected):
    """{id_bloqueado: motivo} para todo lo que choca con lo ya tildado (en cualquier sentido)."""
    blocked = {}
    for sid in selected:
        for other in cat[sid].get("conflictsWith", []):
            if other in cat:
                blocked.setdefault(other, f"incompatible con '{sid}'")
        for cid, c in cat.items():
            if sid in c.get("conflictsWith", []):
                blocked.setdefault(cid, f"incompatible con '{sid}'")
        for other, marker in cat[sid].get("conflictsUnless", {}).items():
            if other in cat and marker not in selected:
                blocked.setdefault(other, f"incompatible con '{sid}' (salvo con '{marker}')")
        for cid, c in cat.items():
            marker = c.get("conflictsUnless", {}).get(sid)
            if marker and marker not in selected:
                blocked.setdefault(cid, f"incompatible con '{sid}' (salvo con '{marker}')")
    return {k: v for k, v in blocked.items() if k not in selected}


def _clashes(cat, sel):
    """Pares (a, b) tildados a la vez que no pueden convivir, segun conflictsUnless sin su marcador."""
    return [(sid, other) for sid in sorted(sel)
            for other, marker in cat[sid].get("conflictsUnless", {}).items()
            if other in sel and marker not in sel]


def select(cat, selected, cap_id, choose=None):
    """Tilda cap_id y marca sus dependencias. Devuelve (nuevo_set, agregados).

    Para un requisito 'a | b' sin ninguna alternativa tildada llama choose(opciones) -> id;
    sin choose (o si devuelve None) se cancela y se lanza ValueError.
    """
    sel = set(selected)
    blocked = conflicts_of(cat, sel)
    if cap_id in blocked:
        raise ValueError(f"'{cap_id}' {blocked[cap_id]}")
    added = []

    def add(cid):
        if cid in sel:
            return
        if cid in conflicts_of(cat, sel):
            raise ValueError(f"'{cid}' {conflicts_of(cat, sel)[cid]}")
        sel.add(cid)
        added.append(cid)
        for req in cat[cid].get("requires", []):
            alts = [a for a in alternatives(req) if a in cat]
            if any(a in sel for a in alts):
                continue
            if len(alts) == 1:
                add(alts[0])
            else:
                pick = choose(alts) if choose else None
                if pick not in alts:
                    raise ValueError(f"'{cid}' necesita una de: {', '.join(alts)}")
                add(pick)

    add(cap_id)
    return sel, added


def satisfied(cat, sel, cid):
    return all(any(a in sel for a in alternatives(r)) for r in cat[cid].get("requires", []))


def deselect(cat, selected, cap_id):
    """Destilda cap_id y en cascada todo lo que deja de tener sus requisitos. Devuelve (set, quitados)."""
    sel = set(selected) - {cap_id}
    removed = [cap_id]
    changed = True
    while changed:
        changed = False
        for cid in sorted(sel):
            if not satisfied(cat, sel, cid):
                sel.discard(cid)
                removed.append(cid)
                changed = True
        # Sin su marcador (p. ej. el modo hibrido) dos capacidades ya no conviven: se conserva la primera del par.
        for _keep, drop in _clashes(cat, sel):
            sel.discard(drop)
            removed.append(drop)
            changed = True
    return sel, removed


def order(cat, selected):
    return sorted(selected, key=lambda c: (list(cat).index(c)))


def build_command(selected, cat, *, group_id, artifact_id, package, version="0.0.1-SNAPSHOT",
                  archetype_version="2.25.0", settings=None, image_name=None):
    caps = ",".join(order(cat, selected))
    cmd = ["mvn"]
    if settings:
        cmd += ["-s", str(settings)]
    cmd += ["archetype:generate",
            "-DarchetypeGroupId=com.nacionservicios.emv",
            "-DarchetypeArtifactId=microservice-hexagonal-archetype",
            f"-DarchetypeVersion={archetype_version}",
            f"-DgroupId={group_id}", f"-DartifactId={artifact_id}",
            f"-Dversion={version}", f"-Dpackage={package}",
            f"-Dcapabilities={caps}"]
    if image_name:
        cmd.append(f"-DimageName={image_name}")
    cmd.append("-DinteractiveMode=false")
    return cmd


def describe(cat, cap_id, max_advisories=2):
    """Texto corto para mostrar al pasar el mouse sobre una casilla. Vacio si el id no existe."""
    c = cat.get(cap_id)
    if not c:
        return ""
    lines = [f"{cap_id}: " + ", ".join(c.get("provides", []))]
    if c.get("requires"):
        lines.append("Requiere: " + ", ".join(c["requires"]))
    lines += [f"- {a}" for a in c.get("advisories", [])[:max_advisories]]
    return "\n".join(lines)


MODE_SECTIONS = ("genera", "configurar", "ofrece", "limitaciones", "cuando")
_SECTION_TITLES = {"genera": "Que se genera", "configurar": "Que hay que configurar", "ofrece": "Que ofrece",
                   "limitaciones": "Limitaciones", "cuando": "Cuando elegirlo"}


def auth_modes(cat, cap_id):
    """Modos de autenticacion que ofrece una capacidad (SDD-006). Lista vacia si no tiene."""
    return list(cat.get(cap_id, {}).get("authModes", []))


def describe_mode(mode):
    """Texto explicativo del modo para el dialogo del selector."""
    lines = [mode["title"], ""]
    if mode.get("status") != "available":
        lines += ["(En desarrollo: todavia no se puede generar)", ""]
    for key in MODE_SECTIONS:
        lines += [f"{_SECTION_TITLES[key]}:", f"  {mode[key]}", ""]
    return "\n".join(lines).rstrip()


SECURITY_CAPS = ("security", "jwt-auth", "oidc-auth", "web-ui", "jwt-resource")


def security_warning(selected):
    """Aviso cuando hay capacidades tildadas pero ninguna protege el servicio."""
    if not selected or any(c in selected for c in SECURITY_CAPS):
        return ""
    return ("Ninguna capacidad de seguridad tildada: el servicio queda ABIERTO, sin autenticacion. "
            "Para protegerlo: security (API key), jwt-auth, jwt-resource, oidc-auth o web-ui.")


GRPC_AUTH_CAPS = ("jwt-auth", "jwt-resource", "oidc-auth")


def grpc_warning(selected):
    """Aviso cuando grpc no tiene con que validar tokens: el puerto gRPC queda abierto."""
    if "grpc" not in selected or any(c in selected for c in GRPC_AUTH_CAPS):
        return ""
    return ("grpc sin jwt-auth, jwt-resource ni oidc-auth: el puerto gRPC queda sin autenticacion "
            "(la API key de security solo protege HTTP).")


def derive_package(group_id, artifact_id):
    artifact = (artifact_id or "").strip().lower().replace("-", "")
    return ".".join(p for p in ((group_id or "").strip(), artifact) if p)


def validate_names(group_id, artifact_id, package):
    import re
    errs = []
    if not re.fullmatch(r"[a-z][a-z0-9]*(\.[a-z][a-z0-9]*)*", group_id or ""):
        errs.append("groupId: minusculas separadas por puntos (ej. com.miempresa)")
    if not re.fullmatch(r"[a-z][a-z0-9-]*", artifact_id or ""):
        errs.append("artifactId: minusculas y guiones (ej. mi-servicio)")
    if not re.fullmatch(r"[a-z][a-z0-9]*(\.[a-z][a-z0-9]*)*", package or ""):
        errs.append("package: minusculas separadas por puntos, sin guiones")
    return errs
