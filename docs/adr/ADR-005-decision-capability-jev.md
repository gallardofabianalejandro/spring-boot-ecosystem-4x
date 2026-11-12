# ADR-005: Capability `decision` — modelos de decisión tipada (Jev) detrás de un puerto propio

**Estado:** PROPOSED (a evaluar tras la Fase 0 de pruebas locales)
**Fecha:** 2026-10-13
**Autores:** Usuario + Claude Code
**Contexto:** extiende ADR-004 (`ai`, `vectorstore`, `rag`). Separado porque Jev es propietario y hosteado.

## Decisión

Fuente: https://promptql.io/blog/jev-vs-llm (verificado 2026-10-13). Jev (TypeSafe AI) recibe un estado
(texto/JSON) y preguntas cerradas, y devuelve respuestas tipadas (elección de una lista, score, probabilidad
sí/no) con confianza; nunca texto libre. Sirve para clasificar, puntuar, rutear y verificar; no para redactar ni
planificar. Cifras del propio proveedor: 70–500 ms por llamada y ~25x más rápido / ~76x más barato que un LLM
frontier comparable (los multiplicadores mayores comparan contra los modelos más lentos); precisión equivalente
en sus evals de workflow (67,8% vs 67,9%), pero menor en facturas (61,8% vs 75–79%).

Decidimos agregar `decision-spring-boot-starter` (capability `decision`, requires: core, resilience):
1. Puerto propio `DecisionGateway` con tipos cerrados (`Choice<T>`, `Score`, `Probability`) y confianza; el
   código de negocio nunca ve al proveedor.
2. Adaptadores intercambiables por `app.infra.decision.provider`: `jev` (HTTP con `RestClient`; no hay SDK Java
   oficial, solo Python/JS/HTTP), `llm` (usa la capability `ai` con salida estructurada, sirve de fallback y de
   referencia) y `rules` (determinístico, para tests y modo sin red).
3. **Jev es propietario y hosteado** (sin pesos publicados): el estado enviado sale del banco. Por eso queda
   **desactivado por defecto**, exige la misma redacción de PII/PAN y una allowlist explícita de campos a enviar.
4. Las confianzas no son probabilidad calibrada (no hay calibración independiente publicada) y el proveedor
   reporta que instrucciones dentro del input pueden sesgar el veredicto. Regla: una decisión de alto impacto
   (mover dinero, cambiar estado de conciliación) nunca se ejecuta solo con la salida del modelo; requiere regla
   determinística o revisión humana. Se fija versión del modelo.
5. Casos de uso previstos para el banco: clasificar mensajes de error de conciliación, rutear tickets, detectar
   anomalías de estado como señal auxiliar. Todo uso con datos reales requiere aprobación previa de seguridad.

Alternativa descartada: usar siempre un LLM para clasificar. Más lento y caro por llamada y requiere parsear
texto libre; se mantiene como adaptador `llm` por si Jev no es aprobado.

**Fase 0 (fuera del banco).** Todo se prueba primero en local con datos sintéticos (SDD-003 §2.6); la adopción
dentro del banco requiere un ADR posterior. Referencia del contrato `jev`: repo comunitario
`danvega/jev-spring-boot-starter` (sin licencia declarada → solo referencia, no se copia código).

## Pendiente

- Confirmar con seguridad si se permite enviar estado (aunque redactado) a un servicio hosteado de terceros;
  mientras tanto `decision` funciona con `rules` y `llm`.
- Validar con datos sintéticos propios la precisión de Jev antes de confiar en las cifras del proveedor.
