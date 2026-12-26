# Colaborar

Puedes proponer ideas o avisar de fallos en las [issues de GitHub](https://github.com/uocraftteam/uocraft/issues). También son bienvenidas las texturas, el código y las mejoras de esta wiki.

## Compilar y probar el mod

Necesitas Java 25. En Windows usa `gradlew.bat` en lugar de `./gradlew`.

| Comando | Qué hace |
|---|---|
| `./gradlew build` | Genera el `.jar` en `build/libs/` |
| `./gradlew runClient` | Abre el juego con el mod |
| `./gradlew runGameTestServer` | Ejecuta los tests |
| `./gradlew runData` | Regenera los recursos generados |

La arquitectura y los pasos para añadir un bloque están en [CLAUDE.md](https://github.com/uocraftteam/uocraft/blob/main/CLAUDE.md), en inglés.

## Editar la wiki

Las páginas son archivos Markdown en `docs/`, uno por idioma: `aula.md` (castellano), `aula.ast.md` (asturiano) y `aula.en.md` (inglés). Para verla en local:

```text
pip install -r docs/requirements.txt
mkdocs serve
```

Si cambias cómo funciona algo, actualiza su página en los tres idiomas en el mismo pull request.

Las imágenes de las recetas se dibujan a partir de las recetas del mod. Si cambias una, ejecuta `runData` y después (necesita Pillow):

```text
python tools/wiki_recipes.py
```
