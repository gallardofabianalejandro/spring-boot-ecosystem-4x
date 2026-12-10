# ADR-013: jwt-auth se queda en el archetype; al starter solo va lo generico

Fecha: 2026-12-09. Estado: aceptado.

## Contexto
Se pidio evaluar convertir la capacidad `jwt-auth` (usuarios, registro, login, refresh) en un starter.

## Decision
No se mueve entera. Usuario, tabla, migracion, casos de uso y endpoints son del dominio de cada servicio: el lab
eShop los adapto (modulo `identity`, schema propio). En un starter quedarian entidades JPA, migraciones y
controllers que cada servicio tendria que sortear.

Va al starter `jwt` lo generico y sensible: `RefreshCookie` (HttpOnly, SameSite=Strict, Secure). El filtro y la
emision de tokens ya estaban ahi.

## Consecuencias
- Un arreglo en la cookie llega a todos los servicios subiendo la version del ecosistema.
- Se revisa si aparece un segundo servicio que copie los casos de uso sin cambiarlos.
