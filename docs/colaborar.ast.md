# Collaborar

Puedes proponer idees o avisar de fallos nes [issues de GitHub](https://github.com/uocraftteam/uocraft/issues). Tamién son bienveníes les testures, el códigu y les meyores d'esta wiki.

## Compilar y probar el mod

Precises Java 25. En Windows usa `gradlew.bat` en cuenta de `./gradlew`.

| Comandu | Qué fai |
|---|---|
| `./gradlew build` | Xenera'l `.jar` en `build/libs/` |
| `./gradlew runClient` | Abre'l xuegu col mod |
| `./gradlew runGameTestServer` | Executa les pruebes |
| `./gradlew runData` | Vuelve xenerar los recursos |

L'arquiteutura y los pasos p'amestar un bloque tán en [CLAUDE.md](https://github.com/uocraftteam/uocraft/blob/main/CLAUDE.md), n'inglés.

## Editar la wiki

Les páxines son ficheros Markdown en `docs/`, ún por llingua: `aula.md` (castellanu), `aula.ast.md` (asturianu) y `aula.en.md` (inglés). Pa vela en llocal:

```text
pip install -r docs/requirements.txt
mkdocs serve
```

Si camudes cómo funciona daqué, actualiza la so páxina nes tres llingües nel mesmu pull request.

Les imaxes de les recetes dibúxense a partir de les recetes del mod. Si camudes una, executa `runData` y dempués (precisa Pillow):

```text
python tools/wiki_recipes.py
```
