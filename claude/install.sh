#!/usr/bin/env bash
# Instala el agente platform-architect y el comando /new-service en ~/.claude (global).
# Fuente de verdad: este directorio. Re-ejecutar tras cada pull para actualizar.
set -euo pipefail
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SKILLS_SRC="$DIR/../microservice-hexagonal-archetype/src/main/resources/archetype-resources/.claude/skills"
mkdir -p "$HOME/.claude/agents" "$HOME/.claude/commands" "$HOME/.claude/skills"
cp "$DIR/agents/platform-architect.md" "$HOME/.claude/agents/"
cp "$DIR/commands/new-service.md" "$HOME/.claude/commands/"
for skill in "$SKILLS_SRC"/*/; do
  name="$(basename "$skill")"
  rm -rf "$HOME/.claude/skills/$name"
  cp -r "$skill" "$HOME/.claude/skills/$name"
done
echo "Instalado en $HOME/.claude (agents/platform-architect.md, commands/new-service.md, skills/*)"
