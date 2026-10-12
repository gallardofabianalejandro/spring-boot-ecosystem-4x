#!/usr/bin/env bash
# Instala el agente platform-architect y el comando /new-service en ~/.claude (global).
# Fuente de verdad: este directorio. Re-ejecutar tras cada pull para actualizar.
set -euo pipefail
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
mkdir -p "$HOME/.claude/agents" "$HOME/.claude/commands"
cp "$DIR/agents/platform-architect.md" "$HOME/.claude/agents/"
cp "$DIR/commands/new-service.md" "$HOME/.claude/commands/"
echo "Instalado en $HOME/.claude (agents/platform-architect.md, commands/new-service.md)"
