---
description: Cruza un SDD con su plan, tests y código y lista lo que no cierra (solo lectura)
argument-hint: "[ruta del SDD]"
---

Analiza la coherencia del SDD `$ARGUMENTS` (si no se indica, el más reciente de `docs/specs/`). **No modifiques ningún archivo.**

1. Extrae historias, requisitos (RF) y criterios (CA). Si no tienen identificadores, numéralos solo en el informe.
2. Para cada RF y CA busca: la entrega que lo planifica, el test que lo prueba y el código que lo implementa. Verifica leyendo, no por el nombre.
3. Busca también: código o entregas sin requisito, contradicciones con ADR, términos ambiguos y números que no coinciden entre secciones.
4. Informa:
   - Tabla `ID | Plan | Test | Código | Estado` (cubierto, parcial, falta).
   - Hallazgos ordenados por gravedad, con archivo y línea.
   - Si la etapa todavía no llegó (sin código aún), dilo en vez de marcarlo como falla.
5. Termina con las correcciones propuestas y espera la decisión del usuario.
