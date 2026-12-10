# Maquetas Thymeleaf

Plantillas base de las pantallas que genera `task new_entity -- <Entidad> <campos> --ui=thymeleaf`.
Entregadas por el molde desde la version 2.7.0. Son de este servicio: editarlas cambia las pantallas que se generen
despues (las ya generadas no se tocan).

Las tres son obligatorias: `list.html`, `form.html` y `detail.html`.

| Marcador | Valor |
|---|---|
| `{{Entity}}` | nombre de la entidad (`Alumno`). Obligatorio en las tres |
| `{{entity}}` | con minuscula inicial (`alumno`) |
| `{{entities}}` | plural (`alumnos`) |
| `{{path}}` | ruta de las pantallas (`alumnos`, o la de `--path`) |

Bloque que se repite una vez por campo, obligatorio en `list.html` y `form.html`:

```html
<!--@fields-->
<label>{{field.label}} {{field.input}}</label>
<!--@/fields-->
```

Dentro del bloque: `{{field.name}}`, `{{field.label}}`, `{{field.input}}` (control segun el tipo, ya enlazado con
`th:field`) y `{{field.required}}` (`true` o `false`). No hay logica: solo reemplazo y repeticion.
Cualquier otro `{{...}}` hace abortar el generador (la sintaxis `${{...}}` y `*{{...}}` de Thymeleaf si se admite).

Las pruebas e2e generadas buscan los textos `Guardar`, `Editar`, `Borrar` y `Siguiente`, y las etiquetas de los
campos: si los cambias, ajusta `e2e/tests`.
