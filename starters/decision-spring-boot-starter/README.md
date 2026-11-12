# decision-spring-boot-starter

Puerto `DecisionGateway` para **preguntas cerradas con respuestas tipadas** (nunca texto libre). Decision: `docs/adr/ADR-005` (PROPOSED).

```java
var result = gateway.decide(ticket, Map.of(
    "urgent",   new Question.Noul("Necesita atencion urgente?"),
    "team",     new Question.Choice("Que equipo lo atiende?", Map.of("billing", "Pagos", "support", "Otros")),
    "severity", new Question.Score("Que severidad tiene?", List.of("Cosmetico", "Con workaround", "Bloqueante"))));

result.answers().get("team");   // Answer.Choice(choice, confidence, probabilities) | Answer.Undecided(reason)
```

| Pregunta | Respuesta |
|---|---|
| `Noul` | probabilidad de "si" (0..1) |
| `Choice` | opcion elegida + confianza + probabilidades |
| `Score` | puntaje base 0 ponderado + confianza (puede caer entre niveles) |
| cualquiera | `Undecided(reason)` si no hay regla, la salida no es interpretable o la confianza no alcanza `min-confidence` |

## Proveedores (`app.infra.decision.provider`)

| Valor | Que hace | Sale del proceso |
|---|---|---|
| `rules` (default) | reglas deterministas: beans `DecisionRule` por pregunta | no |
| `llm` | un LLM via `AiGateway`, forzando JSON y validando | si |
| `jev` | TypeSafe Jev, `POST /v1/systemone` | si |

Con un proveedor externo (`llm`, `jev`): `allowed-fields` es **obligatorio** (solo esos campos del estado salen),
los strings se redactan (PAN, email, CBU, CUIT) y, si el proveedor falla o expira, se cae a `rules`.

```yaml
app.infra.decision:
  provider: jev
  allowed-fields: [message]
  min-confidence: 0.7
  jev:
    api-key: ${TYPESAFE_API_KEY}     # nunca literal: el arranque falla (ver ai-starter)
    model: jev-1.13.0                # fijar version; jev-latest cambia sin aviso
    timeout: 2s
```

## Reglas de uso (ADR-005)

- La salida **nunca** dispara sola una accion de alto impacto (mover dinero, cambiar estado de conciliacion): exige regla
  determinista o revision humana. Las confianzas no estan calibradas y el input puede sesgar el veredicto.
- Jev es propietario y hosteado: el estado sale del banco. Requiere aprobacion de seguridad antes de datos reales.
- Las cifras de velocidad y costo son del proveedor; validar con datos propios antes de confiar en ellas.

## Metricas

`decision.duration` (tags `provider`, `outcome`), `decision.answers` (tag `type`), `decision.fallback`.

## Properties (`app.infra.decision`)

| Property | Default |
|---|---|
| `enabled` | `true` |
| `provider` | `rules` |
| `min-confidence` | `0.0` (sin umbral) |
| `allowed-fields` | vacio (obligatorio si el proveedor es externo) |
| `jev.base-url` / `jev.api-key` / `jev.model` / `jev.timeout` | `https://api.typesafe.ai` / - / `jev-latest` / `2s` |

El cliente Jev se escribio desde el contrato HTTP; el repo comunitario `danvega/jev-spring-boot-starter` no declara licencia y no se copio codigo.
