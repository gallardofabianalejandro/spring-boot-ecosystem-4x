# ADR-009: Front y API en el mismo origen con rewrite (CORS como alternativa)

- Estado: aceptada (2026-12-09), validada en el lab 1 (eshop) — ver SDD-011

## Contexto
El refresh token viaja en una cookie HttpOnly SameSite=Strict. En Render `onrender.com` esta en la Public Suffix List: un front y una API en subdominios distintos son sitios distintos y la cookie no cruza. Render recomienda llamadas directas con CORS.

## Decision
El Static Site reenvia `/api/*` a la API con una regla `rewrite` (usando la URL publica de la API, antes del fallback `/* -> /index.html`). Para el navegador todo es un origen: la cookie SameSite=Strict funciona y no hace falta CORS. Estado: **PROPUESTA hasta medir** latencia y comportamiento con la API dormida en Render real; si no cumple, plan B documentado: CORS + cookie `SameSite=None; Secure` + CSRF explicito.

## Alternativas descartadas
- Llamadas directas con CORS: obliga a relajar la cookie a SameSite=None y a cuidar CSRF.
- Dominio propio compartido: cuesta dinero y no aplica al plan free.

## Consecuencias
- Menos superficie de seguridad (sin CORS). El proxy suma una salto y su latencia; el cold start de la API se nota en la primera request (el front muestra un aviso).
- La regla lleva la URL publica de la API: hay que corregirla si Render asigna otro nombre.
