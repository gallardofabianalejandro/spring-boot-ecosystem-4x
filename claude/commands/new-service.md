---
description: Arranca un microservicio nuevo del ecosistema spring-boot-ecosystem-4x — entrevista con platform-architect y genera el proyecto vía archetype
---

Invocá al agente `platform-architect` (Agent tool, `subagent_type: "platform-architect"`)
pasándole textualmente lo que el usuario escribió después de `/new-service` como
contexto inicial del pedido, para que la entrevista no repita preguntas ya
respondidas ahí. Si el usuario no escribió nada después del comando, arrancá
la entrevista desde cero.

Pedido del usuario: $ARGUMENTS
