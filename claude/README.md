# Claude Code: agente y comando del ecosistema

- `agents/platform-architect.md` — arquitecto que entrevista, resuelve contra `catalog.json` y genera el servicio vía archetype.
- `commands/new-service.md` — `/new-service`, arranca la entrevista.

- `agents/spec-engineer.md` — SDD con historias priorizadas, requisitos y criterios numerados.
- `commands/spec-analyze.md` — `/spec-analyze`, cruza el SDD con plan, tests y código (solo lectura).

Instalar (o actualizar tras un pull): `bash claude/install.sh`. Las rutas del agente son absolutas
(`C:\Users\CFOTech\IdeaProjects\spring-boot-ecosystem-4x`); si el repo está en otro lado, ajustarlas.
La copia de `~/.claude` es un derivado: editar siempre acá y reinstalar.
