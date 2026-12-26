# Contributing

You can suggest ideas or report bugs in the [GitHub issues](https://github.com/uocraftteam/uocraft/issues). Textures, code and improvements to this wiki are welcome too.

## Build and try the mod

You need Java 25. On Windows use `gradlew.bat` instead of `./gradlew`.

| Command | What it does |
|---|---|
| `./gradlew build` | Creates the `.jar` in `build/libs/` |
| `./gradlew runClient` | Starts the game with the mod |
| `./gradlew runGameTestServer` | Runs the tests |
| `./gradlew runData` | Regenerates the generated resources |

The architecture and the steps to add a block are in [CLAUDE.md](https://github.com/uocraftteam/uocraft/blob/main/CLAUDE.md).

## Editing the wiki

The pages are Markdown files in `docs/`, one per language: `aula.md` (Spanish), `aula.ast.md` (Asturian) and `aula.en.md` (English). To see it locally:

```text
pip install -r docs/requirements.txt
mkdocs serve
```

If you change how something works, update its page in all three languages in the same pull request.

The recipe images are drawn from the mod's recipes. If you change one, run `runData` and then (needs Pillow):

```text
python tools/wiki_recipes.py
```
