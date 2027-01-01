# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

UOCraft is a NeoForge mod (Minecraft 26.4.1, Java 25, mod id `uocraft`) made by and for students of the University of Oviedo. Code is written in English; in-game text is maintained in Spanish (`es_es.json`), English (`en_us.json`) and Asturian (`ast_es.json`).

## Commands

Use `gradlew.bat` on Windows, `./gradlew` elsewhere.

- `./gradlew build`: compile and package the mod jar (`build/libs/`)
- `./gradlew compileJava`: quick compile check
- `./gradlew runClient`: launch the game with the mod
- `./gradlew runServer`: launch a dedicated server (no GUI)
- `./gradlew runData`: regenerate `src/generated/resources/`
- `./gradlew runGameTestServer`: run the game tests; exits with an error if a required one fails

There are no unit tests or linter. CI (`.github/workflows/test.yml`) runs `build` and `runGameTestServer`.

Game tests live in `src/gametest/java`, a source set that is not packaged in the jar. `ModGameTests` registers them: write a method taking a `GameTestHelper` that ends with `helper.succeed()` and add it in its class's `addTests`. Act through the helpers in `TestSupport` (they go through the real player interaction code). Tests registered with `addKnownBug` are optional: they are reported without failing the run. Turn them into `add` once the bug is fixed. The tests run on a server, so they don't cover rendering or client-side behaviour.

Versions (Minecraft, NeoForge, mod version) and mod metadata live in `gradle.properties`. They are expanded into `src/main/templates/META-INF/neoforge.mods.toml` at build time, so don't hardcode them there.

## Architecture

**Registration.** `Uocraft` (the `@Mod` class) passes the mod event bus to one static `registerX(IEventBus)` method per registry holder: `ModBlocks`, `ModItems`, `ModSounds`, `ModCreativeModTabs`, `ModEntities`, `ModBlockEntities`. Each holder owns a `DeferredRegister`; a new holder must be wired into that constructor. `ModBlocks.registerBlock` also registers the matching block item into `ModItems.ITEMS`, so blocks need no separate item. Block properties must call `setId(...)`.

**Events.** `@EventBusSubscriber` classes: `ModEvents` (common, e.g. entity attributes), `ModClientEvents` (client only, e.g. entity renderers, registered in `ClientRegistries.ENTITY_RENDERER` under the entity type's id), `DataGenerators` and `Config`. Keep client-only classes out of common code. `Config` is still the NeoForge template example and nothing uses its values.

**Resources come from two places**, both on the main resource path:
- `src/generated/resources/` is `runData` output and is committed. Never edit it by hand; change the provider in `datagen/` and rerun. It covers blockstates, item models, simple block models, loot tables, recipes and mineable tags.
- `src/main/resources/` is handwritten: textures, lang files, sounds, the jukebox song, the `eii` structure (NBT plus worldgen JSON), and the custom block models (`computer_*`, `green_seminar_table*`) that `ModModelProvider` references by name.

`ModDataPackProvider` exists but is not hooked up in `DataGenerators`; worldgen and jukebox data are handwritten JSON.

**Stateful blocks** (`block/custom/`) keep what their model shows in blockstate properties:
- `ComputerBlock` is a tower with optional `mouse`, `keyboard` and `monitor` properties, added by using the item on it and removed by using it without an item. `connected_to_server` is true when a server block is directly behind the computer (opposite `FACING`) or the table below has `network`. On a table (`on_table`) with a monitor the tower hangs under it (without one it stays on top), and the computer falls off as items if the table goes away. The model is a multipart; the screen is off without keyboard and mouse, then shows "no network" or the desktop.
- `TableBlock` joins same-facing tables at its sides (`joined_cw`, `joined_ccw`), dropping the inner legs. A server next to any table of the row sets `network` on all of them (recomputed in a scheduled tick).
- `CoffeeMachineBlock` is two blocks tall (`HALF`), with one shared `coffees_remaining` count stored on the upper half (the lower half stays at 0). Either half dispenses, and 16 cocoa beans in hand add one coffee. The upper half shows the count as a battery on its sides. Breaking it drops nothing. It is meant to be rare and exclusive, because its coffee gives Speed III (overpowered): do not add a recipe or a drop for it, and be sparing with any new way to get the machine or coffee.
- `ServerBlock` has a `ServerBlockEntity` that keeps the accounts and mail of the players (`Mailboxes`). Breaking it loses them.

New blockstate properties must also be handled in `ModModelProvider`.

**The operating system of the computers.** `ComputerBlockEntity` holds the disk (`VirtualFileSystem`), the owner and a `Kernel`, and implements `Machine`, the only thing the kernel knows about the world (so `ShellTests` runs one without blocks).
- `computer/shell/` parses and runs scripts, `computer/kernel/` has processes, pipes and terminals, and `computer/command/` the commands, listed in `Commands`. Everything runs on the server thread in small steps inside a budget per tick (`Limits`, `TickBudget`): a command must never block or loop; it returns and is called again. Processes are not saved; `/etc/rc.local` runs at boot with the permissions of the owner.
- Every process and terminal has a `User`. Go through `UserFiles` (which checks permissions), not the disk. Terminals belong to one player, survive closing the screen and are never shown to anybody else.
- `NetworkGraph` and `Lan` find what the cables join. The scan is shared within a tick: a block that can be part of a network must call `NetworkGraph.changed` when placed or removed. `Messenger` sends chat and mail. With several servers, the one in charge has the accounts.
- The client sends `ComputerRequest` and gets `ComputerReply` (an answer) or `ComputerState` (pushed when the terminals or processes change). `ComputerServer` validates every request: treat all of it as untrusted.
- `client/OsScreen` is the desktop and each program is an `OsWindow`. Their texts are the `gui.uocraft.os.*` keys; command output is in English and not translated.

## Wiki

Player documentation is in `docs/`, in Spanish (`page.md`), Asturian (`page.ast.md`) and English (`page.en.md`), built with MkDocs Material and published to GitHub Pages by `.github/workflows/docs.yml`. When a change alters how something behaves or is obtained, update its page in all three languages in the same change. For Asturian, use the names the game shows (Minecraft ships `ast_es`) and check other words in the DALLA (diccionariu.alladixital.org).

## Adding a block or item

1. Register it in `ModBlocks` or `ModItems`.
2. Add it to the list in `ModCreativeModTabs`.
3. Add its model in `ModModelProvider`; for blocks, also add loot in `ModBlockLoot` (datagen fails for any registered block without loot) and tags in `ModBlockTagProvider`. Add recipes in `ModRecipeProvider`.
4. Add the texture and the names in the three lang files.
5. Run `runData` and commit the generated files.

Classes are declared `final` by convention to prevent unintended subclassing.
