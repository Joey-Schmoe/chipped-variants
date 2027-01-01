# chipped-variants — Project Handover

Handover from the planning session (Dec 17, 2026) to the development sessions. Read all of it before writing code. Sections 9 and 10 are rules, not suggestions.

---

## 1. Goal

Build a **personal-use NeoForge 1.21.1 mod** that adds **slab, stair and vertical-slab variants of Chipped blocks**. The variants must:

- render **Athena connected textures** correctly, and connect to their parent blocks;
- render correctly in **Distant Horizons LODs**;
- place vertical slabs **exactly like Quark's vertical slabs**.

The mod also adds a **hotkey that opens a crafting menu for the item under the mouse cursor**, for both Chipped blocks and the new variants.

It replaces Copycats+ in the SchmoeCraft modpack. Copycats+ was removed (Dec 17, 2026) because copycat blocks render wrong in Distant Horizons (magenta / missing textures) and because of crash and server issues on its tracker.

### Requirements

| Priority | Requirement |
|---|---|
| Need | Stair and slab variants of Chipped blocks |
| Need | Correct LOD rendering of the variants in Distant Horizons |
| Strong want | Vertical slab variants that place, rotate, double and waterlog like Quark's vertical slabs |
| Strong want | Craft from the inventory with a hotkey. Opens the menu prefilled with the item under the mouse cursor (see section 5.5) |
| Out of scope | Step variants (dropped Dec 19, 2026; Create's copycat steps are used instead, see section 10) |
| Later, not in version 1 (Dec 19, 2026) | Chipped Chisel, the pattern swapper: a hand-held item that changes the pattern of a placed Chipped block or variant in the world (`docs/swapper-design.md` on the branch `chipped-chisel`). Swapping a pattern within the same shape is 1:1, so no ratios are involved |
| Out of scope | Mixed slab stacking (dropped; Double Slabs was rejected, see section 3) |
| Out of scope | Walls (dropped Dec 18, 2026) |
| Out of scope | Dynamic variant generation for any block or mod. Keep the block list in one place so it could be added later, but don't build it |
| Limit for plain variants (Dec 21, 2026) | Only for the base block of a Chipped group that already has our variants, and only shapes that neither vanilla nor Quark has: 475 blocks (`docs/plain-variants-design.md`) |

---

## 2. Project facts

- **Mod ID:** `chipped_variants` (decided Dec 17, 2026). NeoForge mod IDs must match `[a-z][a-z0-9_]{1,63}`, so no hyphens. The repo and display name can be `chipped-variants`. The display name may change later. Changing the **mod ID** after blocks are placed deletes them unless every old ID gets an alias (section 7).
- **Repo:** https://github.com/Joey-Schmoe/chipped-variants (public, MIT license), remote `origin`, branch `main`. First pushed Dec 18, 2026.
- **Distribution:** GitHub releases, added to the pack with `packwiz url add`. **Never** publish to CurseForge or Modrinth, and never open PRs on other people's projects (ChippedExtras, Vertical Slabs Everywhere, etc.). Mark the README as *personal, unsupported, not affiliated with Chipped or ChippedExtras*.
- **Developer:** a hobbyist with basic programming knowledge. Learning matters as much as the result. They have built one NeoForge 1.21.1 mod before (Create: Resource Tweaks, a data-only mod), so the MDK workflow is familiar.
- **Dev machine:** Windows desktop with an RTX 5070, running Claude Code locally. It can build with Gradle and launch the real client.

---

## 3. Modpack context (SchmoeCraft)

- Repo: https://github.com/Joey-Schmoe/SchmoeCraft. packwiz, Modrinth-first. It runs on Unraid in `itzg/minecraft-server`, with players connecting over Tailscale.
- **NeoForge 1.21.1.** Relevant mods already in the pack:
  - **Chipped 4.0.2**, with Resourceful Lib and Athena. Chipped is All Rights Reserved and hasn't been updated since Oct 2024, so it's a stable target.
  - **Quark + Zeta.** The vertical slabs module **is enabled**.
  - **Create 6.0.10** (still has its own copycats).
  - **Distant Horizons.**
  - EMI with TooManyRecipeViewers, Sodium 0.8.12+, Iris (optional), Create Aeronautics / Sable.
- **The server world is permanent.** Anything that requires a new world is a last resort. Every block this mod registers becomes a permanent part of that world: removing the mod, or removing a block from the mod, deletes every placed copy.
- Backups: Simple Backups (3 rotating) plus manual downloads. There's no permanent test server; each release uses a temporary one on the dev machine (`docs/releasing.md`).
- The pack's `decisions.md` direction applies: Vanilla+ around Create, and mods that do one specific thing.

### Companion mods (separate jars)

- **Vertical Slab Zones** (our own, https://github.com/Joey-Schmoe/vertical-slab-zones, in the pack since Jan 1, 2027): gives Quark's and Vertical Slabs Everywhere's vertical slabs the same wall zones as ours. It has its own folder (`vertical_slab_zones`, next to this one), `CLAUDE.md` and release guide.
  - The two mods don't need each other. Both have a copy of `WallZones.java`: **a change to the zones has to be made in both.**
  - It registers nothing, so removing it never changes a world.
- **Vertical Slabs Everywhere** (`jim7061/vertical-slabs-everywhere`, unmodified, in the pack since Dec 20, 2026): NeoForge 1.21.1, MIT. Requires **Moonlight Lib** (added to the pack together with it), Quark and Zeta. It adds Quark vertical slabs for every slab other mods register: 140 in the pack. **It stays, reluctantly** (developer, Dec 23): it covers non-Chipped slabs, which this mod can't without pinning other mods, but it has issues of its own. Removing it would delete every placed one. It **does not** fix Athena connected textures (section 4.3), so this mod makes its own vertical slabs for Chipped variants.
  - VSE skips any material that already has a block ending in `_vertical_slab`. **Name our vertical slabs `<base>_vertical_slab`** so VSE skips them, with the same `<base>` as our normal slab (ID scheme: section 5.1). No VSE config should be needed.

### Rejected alternatives (don't re-propose without a new reason)

- **ShapeGen:** it brings unwanted global changes (recipe rebalancing, stonecutter overhaul).
- **Keeping Copycats+ and writing a DH compat:** that leaves the crash issues in place, and copycats aren't real variant items.
- **Publicly porting ChippedExtras:** the developer doesn't want to maintain a public port or submit PRs.
- **Double Slabs:** GPL-3.0, looks unmaintained on NeoForge 1.21.1, and slab stacking was dropped from scope.

---

## 4. Technical findings from planning

### 4.1 ChippedExtras: the reference implementation

Source: https://github.com/puredoom/ChippedExtras. It's Forge 1.20.1, ForgeGradle 6, Java 17, about 1,000 lines in 13 Java files.

How it works:
1. A **datagen** step, `ChippedDiscoveryProvider`, scans the block registry for `chipped:*` blocks and writes `assets/chippedexttras/generated/registry.json` (base, slab, stairs, wall IDs).
2. The same datagen run produces models, blockstates, recipes, loot tables, block tags and lang entries.
3. At startup, `GeneratedRegistry.bootstrapFromJson()` reads `registry.json` and registers `FixedSlabBlock`, `FixedStairBlock` and `FixedWallBlock`, plus their BlockItems.
4. The README says to run `runData` before compiling.

Flaws to fix, not copy:
- **The filter is too narrow.** It only keeps names with `brick`, `stone` or `tile` tokens, and excludes dripstone, bars, lamps, lanterns, torches and tables. Planks, wood, glass and the other families get nothing.
- **Properties are hardcoded:** strength 1.5/6.0 and `MapColor.STONE` for everything. Only the sound comes from the parent.
- **Models are plain JSON pointing at textures,** so Athena connected textures are lost (4.2).
- The repo is v1.2 but the released jar is v1.4, so the repo may lag the release.
- The license is inconsistent: the repo LICENSE is MIT, CurseForge says EPL-2.0, and `mods.toml` says ARR. We only borrow ideas and small patterns, and our repo is MIT. Credit ChippedExtras in the README.

Using it as a design reference is fine. A clean rewrite on NeoForge 1.21.1 APIs is preferred over a mechanical port.

### 4.2 Athena connected textures: the core rendering problem

Read in Athena's source (`terrarium-earth/Athena`, `CtmUtils`):

- Athena decides connections through NeoForge's **`getAppearance(...)`** on both blocks. Two blocks connect only if the neighbor's appearance resolves to the **same block** as this block's appearance (`otherStateAppearance.is(stateAppearance.getBlock())`).

Read in Create's source (`mc1.21.1/dev`, `content/decoration/copycat/CopycatBlock.java`):

- `CopycatBlock` **overrides `getAppearance()` to return its material**, so Athena treats a copycat holding Chipped bricks as Chipped bricks.
- Create's copycat **model** reuses the material's actual baked model (Athena's connected model included) and trims its quads to the copycat's shape.
- `isIgnoredConnectivitySide(...)` stops faces from connecting where they shouldn't, e.g. the recessed top face of a bottom slab.

**The fix, in two parts for every variant block:**
1. **Appearance:** override `getAppearance()` to return the parent block's default state, but **only for flush faces and matching face depths**; otherwise return air. Athena hides any face whose neighbor has the same appearance, so "always the parent" would delete a bottom slab's top face under a parent block. Exact rule: `docs/how-it-works.md` section 2.
2. **Wrapper model:** a custom baked model, registered through a NeoForge custom model loader, that wraps the **parent block's baked model**:
   - delegates `getQuads` and model data to it, using the variant's own level and position so neighbor checks run from the variant. Pass the **variant** state to `getModelData` (so Athena asks our `getAppearance()`), and the **parent** state to `getRenderTypes` and `getQuads`;
   - trims and repositions the quads to the slab, stair or vertical-slab shape;
   - copies render type and tint from the parent.

   Create's copycat model classes are the reference. **Create is MIT-licensed**, so adapting its code is allowed with attribution.

Because the parent never changes, the wrapper can always return real quads, even when no level data is available. That's also why it should work in **Distant Horizons**, where copycats render magenta because they have no visible model until block data supplies one. Confirmed in game on DH 3.3.3 and 3.4.1 (Phase 2).

### 4.3 Vertical slabs and Quark compatibility

- Vertical Slabs Everywhere gets Quark-identical behavior by **extending Quark's vertical slab block class**. Our vertical slab does the same: subclass Quark's vertical slab block, and add our `getAppearance()` override and wrapper model. Read VSE's source for the exact class names and how it registers and tags blocks. Quark 4.1-490 ships `quark:vertical_slab`, `quark:vertical_slabs` and `quark:wooden_vertical_slabs` (block and item); there are no `c:vertical_slabs` or `c:slabs` tags (checked Dec 18, 2026).
- **Checked in Quark 4.1-490:** the base class `org.violetmoon.quark.content.building.block.VerticalSlabBlock(Supplier<Block> parent, Properties)` is public and needs no Zeta module; subclass it. Its subclass `QuarkVerticalSlabBlock` requires a `ZetaModule`, so avoid it. `VerticalSlabBlock` gets block colors only through Zeta's registry, so register our own block colors if any parent is tinted.
- This makes **Quark + Zeta hard dependencies** (both already in the pack).
- Why VSE alone isn't enough: its blocks don't override `getAppearance()`, and its models inherit the parent slab's JSON model. So Chipped vertical slabs from it would likely lose connected textures (unverified).

### 4.4 Chipped workbench menus: the hotkey foundation

The developer confirmed this from Chipped's source. Workbenches and Chipped's **Saw** item (a portable workbench) both open the menu with:

```java
player.openMenu(new WorkbenchMenuProvider(getName()));        // workbench block
player.openMenu(new WorkbenchMenuProvider(getName(stack)));   // Saw item
```

There's no block position, so no "standing next to the block" check. Since Chipped 3.1.0, **every workbench can craft every Chipped block**. The menu has **no input slot** (checked in 4.0.2, Dec 18, 2026): you select a stack in your own inventory, and crafting replaces it there, always 1:1. Call Chipped's API as a dependency; **never copy Chipped code or assets** (ARR).

### 4.5 Licenses

| Piece | License | Use |
|---|---|---|
| This mod | MIT | — |
| ChippedExtras | MIT (repo) / conflicting elsewhere | Design reference, credited |
| Create (copycat code) | MIT | Adapt the wrapper-model and appearance approach, with attribution |
| Vertical Slabs Everywhere | MIT | Separate unmodified jar; read as reference |
| Chipped, Athena | Chipped is ARR | Dependency only, no copying. Generated models reference Chipped resources by ID and never copy textures |
| Quark, Zeta | Own licenses | Dependency only |

---

## 5. Architecture

One mod, organized by module:

### 5.1 Block list (single source of truth)
- Datagen discovery in the ChippedExtras style: scan `chipped:*` at `runData` time and write a generated list of base block, enabled shapes and variant IDs.
- Replace the token filter with a **capability-based filter**:
  - include full-cube, non-block-entity, non-functional blocks;
  - exclude workbenches, lamps, lanterns, torches, bars, panes, doors, trapdoors, plants, leaves and anything already slab- or stair-shaped;
  - plus a small explicit include/exclude list for edge cases.
- Log counts per family at datagen. The list is reviewed by a human before shipping.
- IDs are deterministic and never change: `chipped_variants:<parent mod ID>_<parent path>_slab`, `_stairs`, `_vertical_slab`, e.g. `chipped_variants:chipped_cracked_stone_slab`. The parent's mod ID was added Dec 18, 2026, before any server build: Vertical Slabs Everywhere compares block names without the mod ID, so a generic name of ours would stop it from making another mod's vertical slab. It also keeps parents from different mods apart.

### 5.2 Registration
- Read the generated list at startup and register blocks and items with NeoForge 1.21.1 APIs (`DeferredRegister.createBlocks/createItems`, `DeferredBlock`).
- Properties copy the parent: start from `BlockBehaviour.Properties.ofFullCopy(parent)`. **Verify** it doesn't carry over anything that breaks variants, such as the parent's loot table reference in 1.21. If it does, override.
- Creative tab: our own tab, grouped by base block.

### 5.3 Variant block classes
- Slab and stair classes extend vanilla `SlabBlock` / `StairBlock`. The vertical slab extends Quark's vertical slab block (4.3).
- Each class overrides `getAppearance()` (4.2) and handles transparency and pillar-axis parents. Some Chipped blocks are rotatable or pillar-like, and some are glass.

### 5.4 Models and data
- Blockstates point at the custom wrapper loader (`chipped_variants:variant`) with the parent block ID and shape as parameters. There are no texture references.
- Datagen also produces:
  - **Loot:** slabs drop 2 when doubled.
  - **Tags:** mineable tool tags copied from the parent; vanilla slab and stair tags; Quark vertical-slab tags.
  - **Recipes:** standard crafting (3 blocks → 6 slabs, 6 blocks → 4 stairs, 3 slabs → 3 vertical slabs, and 1 vertical slab → 1 slab, as Quark does; 1 stairs → 1 block), plus **stonecutter recipes for our variants only**. Never change existing recipes or stonecutter behavior.
  - **Lang names:** derived from the parent's name.

### 5.5 Hotkey crafting
Decided Dec 18, 2026, after trying a menu of our own that also converted shapes (dropped: ratios don't fit a menu without input and output slots; it's commit `563c80845`).
- **Behavior:** in any inventory or container screen, hover an item and press the hotkey (V by default, rebindable). While playing, it uses the main-hand item. Chipped's own workbench opens with that stack selected.
- **Patterns only:** the workbench changes the pattern within one shape, always 1:1. Stairs show stairs, slabs show slabs. Our variants are added to it with three `chipped:workbench` recipe files, so Chipped's own workbenches and Saw handle them too.
- **Changing shape** is done with crafting table and stonecutter recipes (5.4).
- **The hotkey is free:** no workbench or Saw needed.
- **Tidy keys** (from 1.1.0 on): Shift+V turns the stack into its plain form, Alt+V the whole inventory or the open chest. Always 1:1, within one shape (`docs/tidy-design.md`).

---

## 6. Plan

Phases 0 to 4 and the version 1 features are finished: `docs/history.md` has the plan, what was tested and what was found. Phase 5 is finished too: the mod is live. What's left is in section 10.

---

## 7. Testing and world-safety rules

- Never test on the live world. Use the dev world, then a **copy** of the server world.
- Before any build goes on the server: confirm Simple Backups ran and download a manual backup.
- **Stop the live server with `docker stop -t 120 <container>`** before copying the world, and check its log for "All dimensions are saved". Unraid's Stop button kills it after 10 seconds by default (found Dec 26; `docs/releasing.md`, section 3).
- The mod ID and variant ID scheme are frozen: the mod is on the server since Dec 20, 2026. Never rename or remove a registered block without an explicit migration plan agreed with the developer.
- **The block list is frozen at the first release** (decided Dec 18, 2026). `src/gametest/resources/released_ids.txt` lists every block and the names of what it stores. The test `releasedBlocksStillExist` fails if one is gone, or if a new block isn't listed yet; it then writes the lines to add to `build/gametest/released_ids_to_add.txt`. 1.1.0 is on the server, so only add lines.
- **What worlds store** (reviewed Dec 19, 2026): the ID, the property names and their values. Tests guard all three (`releasedBlocksStillExist`, `storedValues`). The vertical slabs' `type` and its values come from Quark.
- **If a rename is ever unavoidable,** use NeoForge's `addAlias(old, new)` on both `BLOCKS` and `ITEMS`. Tested Dec 19 with a saved block and item, also from another mod ID: both loaded as the new one, with everything they stored. Keep the alias forever. `releasedBlocksStillExist` doesn't follow aliases on purpose, so it will ask for a decision.
- **If Chipped removes a parent block,** the game stops at startup with "Parent block ... doesn't exist" instead of deleting variants. Don't work around that by removing lines from the list.
- After discovery-filter changes, diff the generated list. Removed entries mean blocks deleted from the world.

---

## 8. Version notes and gotchas

- Forge 1.20.1 → NeoForge 1.21.1 API differences to expect when reading ChippedExtras:
  - `net.minecraftforge` → `net.neoforged`;
  - `RegistryObject` → `DeferredHolder` / `DeferredBlock`;
  - `ForgeRegistries.BLOCKS` → `BuiltInRegistries.BLOCK`;
  - `new ResourceLocation(a, b)` → `ResourceLocation.fromNamespaceAndPath(a, b)`;
  - the mod constructor receives `IEventBus`;
  - `mods.toml` → `neoforge.mods.toml`;
  - datagen providers take a `HolderLookup.Provider`; recipe providers use `RecipeOutput`;
  - data folders are singular (`recipe/`, `loot_table/`, `tags/block/`).
- These are from memory. Check NeoForge's official primers and docs when anything doesn't compile.
- Versions and compatibility change often. Check current information before trusting memory, especially Chipped, Athena, Quark, Zeta and Distant Horizons versions and APIs.
- Create Collision Crashfix is in the pack because of a Create 6.0.10 crash. It's unrelated, but don't be surprised by it in logs.

---

## 9. Working agreement for the AI

- **Explain changes at a basic level.** Say what a piece of code does and why, assuming basic programming knowledge. Learning is a goal.
- **The developer can't check the code** (said Dec 19, 2026) and relies fully on your reports. Lead with problems, say what wasn't tested, and never round a result up.
- **Small, reviewable steps.** One logical change per commit. Show diffs and wait for approval before committing. No large unreviewed rewrites.
- **Be direct.** If an approach in this document turns out to be wrong, say so with the reason and propose the better option. Don't patch around it silently.
- **Never change the SchmoeCraft pack repo** (developer, Dec 21): it's their own learning project. Read it, check it, and give them the commands. That includes `decisions.md`, `mods/` and configs. Don't touch the server without asking.
- **No publishing:** no CurseForge or Modrinth uploads, no PRs or issues on third-party repos.
- **For crashes:** work from the `Caused by` chain and the top of the stack trace. If a full log is pasted, use the relevant part and say what to trim next time.
- Before large or long-running operations (many tool calls, big refactors, long builds), say what you'll do and wait for a go-ahead.
- At the end of each session that changed something, give a short status update for this file (section 10).

---

## 10. Status

Version 1.1.0 is live on the server since Dec 26, 2026 (1.0.0 since Dec 20, 1.0.1 since Dec 21). Finished work, with test results and measurements, is in `docs/history.md`. The design and its reasons are in `docs/how-it-works.md`: **read it before changing anything in `client/model/` or `variant/`.**

### Overview (updated Jan 1, 2027)

| State | What | Where to read |
|---|---|---|
| **Live** | 1.0.x: slabs, stairs, vertical slabs, connected textures, LODs, hotkey, stored grain, wall zones | `docs/how-it-works.md`, `docs/history.md` |
| **Live** | New in 1.1.0: 475 plain variants, covered glass faces hidden, sneaking turns the pattern of terracotta and concrete stairs, the tidy keys (Shift+V and Alt+V) | `docs/plain-variants-design.md`, `docs/tidy-design.md`, results in `docs/history.md` |
| **Live, separate mod** | Vertical Slab Zones 1.0.0 (the Quark patch): wall zones for Quark's and Vertical Slabs Everywhere's vertical slabs, since Jan 1, 2027 | Section 3; that project's own `CLAUDE.md` |
| **Paused** | Chipped Chisel. Server side only, on the branch `chipped-chisel`; its newest tests were never proven with planted bugs | `docs/swapper-design.md` **on that branch** |
| **Ideas** | Converting inside Create's "Return items", our own toolbox-like item, our own vertical slab without Quark | `docs/clutter-control.md`; "Later" below |
| **Dropped** | Steps, walls, mixed slab stacking, variants for other mods' blocks | Section 1 |

### Current numbers

1.1.0, live and on `main`: 5,590 Chipped parents in 191 families and 159 plain vanilla parents → 17,245 blocks, 773,744 block states, 40,429 recipes, 192 workbench groups per shape, 109,446 generated files, 46 automatic tests.

### Working on the code

- **After changing `DiscoveryRules`:** `runDiscover`, diff `variants.json`, then `runData`. Both outputs are committed.
- **Checks for every step:** `./gradlew build` (dev runs don't use the jar, so a broken jar goes unnoticed) and `./gradlew runGameTestServer`, also with `-PwithoutCreate`. Don't run two Gradle builds at once. GitHub runs all of these and compares the generated files with a fresh run.
- **Tests:** expected results must not come from the code being tested. After writing or changing a test, plant bugs in a copy of the project and check that the tests notice: `node tools/planted-bugs.mjs <folder for the copy>`. Choose the mistakes that would hurt most, not a fixed number. Several bugs per run are fine (developer, Dec 25) as long as they can't hide or cancel each other; the script only counts a bug if the right test names it. Nothing drawn on screen is covered.
- **Only some tests while working on something:** `-Ptests=drops,tags`. Every commit still needs all tests. The developer won't trade test quality for speed (Dec 25).
- **Dependency versions** are the pack's Modrinth version IDs in `gradle.properties`. When the pack updates one, copy the `version =` ID from its `mods/*.pw.toml`. **`neo_version` must match the pack too:** `mods.toml` uses it as the minimum, so a newer one stops the mod from loading.
- **Athena isn't on the server.** Server-side code must never reference its classes.
- **Sodium is held at 0.8.13** until Sable ships a release with a newer Veil. **Sable 2.0.7 (Dec 20) does: it has Veil 4.6.0.** Whether that ends the crash with Sodium 0.8.15 isn't known: Veil's changelogs don't mention it, and nobody has tried. The pack has Sable 2.0.6. Test it in the pack first, then update here. In dev runs, "Loaded configuration file for Sodium" in the log shows that it's really active.
- **Test switches:** `-Piris` adds Iris; `-Pcreate` adds Create to the dev client (the game-test server always has it, unless `-PwithoutCreate`); `-PtestDir=<name>` uses the game folder `run/<name>`. A new game folder opens on Distant Horizons' update screen.
- **Test items:** `tools/test-kit.txt` is a command that gives a chest with 22 stacks for trying the keys. Copy it with `Get-Content tools\test-kit.txt | Set-Clipboard` and paste it into a command block (`/give @s command_block`), because it's too long for the chat. It needs Create (`-Pcreate`), because of the toolbox in it. A server also needs `enable-command-block=true` in `server.properties`.
- **`runServer` takes no typed commands** unless `programArgument '--nogui'` in `build.gradle` is commented out.
- **Keep `zip64 = true`:** the jar has more files than the classic zip format allows.
- **Adding a shape:** the compiler doesn't point out a missing case in the block tag, item tag, loot, recipe and fuel providers. Check their output by counting.
- **Variants set their own loot table.** Chipped's blocks have none, and `ofFullCopy` copies that.
- Expected, harmless dev-log warnings: missing Quark/Zeta mixin refmaps, Quark's optional Lootr mixin, vanilla's teleport-command ambiguity.

### Rules that protect worlds and items

- **Frozen since Dec 20, 2026:** the mod ID, all block IDs, and the property names `pattern_axis`, `pattern_facing` and `bark` (section 7). Since Dec 26 also `pattern_turn` and the 475 plain variants.
- **Hotkey:** from a chest slot it does a normal shift-click first. Output slots are ignored, since shift-clicking them would craft. The menu opens after `doCloseContainer()`, or items on the cursor or in the 2x2 grid stay behind.
- **Tidy keys:** contents are only converted in place in exactly two vanilla menu classes (`TidyNetwork.isChest`). Don't widen that to their subclasses: Quark's shulker box opened inside the inventory is one, and it's stored in an item.
- **Only `compat/CreateCompat` may use Create's code,** and only `ChippedVariants` may call it, after checking that Create is installed.

### Decided; don't reopen without a new reason

- Stairs are vanilla `StairBlock` with 80 states. A smaller version would break compatibility.
- The stairs → block recipes stay. They're the first thing to cut if memory or EMI's loading time becomes a problem; removing recipes never affects a world.
- Slabs → block is Quark's "Slabs To Blocks". If that Quark module is turned off, slabs can't go back to blocks. Only plain snow slabs have our own recipe for it (`docs/plain-variants-design.md`).
- Stonecutter recipes only for parents mined with a pickaxe. No recipe-book advancements.
- No config for turning families off: it would delete placed blocks.
- No turning rules of our own on Create contraptions.
- Chipped's own bug that placed pillars show the side texture on top is left alone; our variants match it.
- Steps and walls were dropped.
- **The mod ID and the whole block list stay as they are** (reviewed with the developer, Dec 19): all 5,590 parents, melon and 11 look-alikes included. Blocks can still be added later.

### What the pack needs

- Memory: the live server has 14 GB with ZGC (checked by the developer, Dec 19), far more than needed.
- Our mod on the server **and** every client, or NeoForge refuses the connection.
- Vertical Slab Zones on both sides too. Without it a player can still join, but Quark's and Vertical Slabs Everywhere's fins flicker when placed (tested Jan 1, 2027).
- Quark's "Automatic Recipe Unlock" must stay off (it is, since Dec 19). With our recipes it adds 6 MB to every player's file.
- Distant Horizons' `ignoredRenderBlockCsv` must list all 17 copycat blocks (it does, since Dec 20).

### Later, not in version 1

- **Chipped Chisel** (pattern swapper): paused on Dec 19. It turned out bigger than its low priority justifies. The server side is on the branch `chipped-chisel`, with nothing usable in game. Don't merge that branch as it is. To continue, read "Before continuing" in `docs/swapper-design.md` **on that branch**. Adding it later is safe for worlds.
- **Less inventory clutter** (developer, Dec 20, after hours of play on the live server). Its own feature: design, plan and build it separately.
  - **Chosen Dec 21: tidy keys** that convert one stack or the whole inventory back to the plain form. Before them, **475 plain slabs, stairs and vertical slabs** for vanilla blocks that have none (amethyst, concrete, wool, logs...). Both are in 1.1.0. Never develop on `main`.
  - The problem, the options it was chosen from and what they would cost: `docs/clutter-control.md`. A toolbox-like item was the developer's first wish; reconsider it only if play with the tidy keys shows what's missing.
- **Our own vertical slab instead of Quark's,** so the mod doesn't require Quark if it's ever published. World-safe if the IDs and the `type` and `waterlogged` properties stay the same. Quark's tags and its slabs → block recipe would need replacing.

### Placement rework: version 1.0.1 (live since Dec 21, 2026)

Vertical slabs make a fin when a wall is clicked on its left or right 5 pixels (`variant/WallZones.java`); sneaking turns a log or pillar variant's grain lengthwise; placing never sets `bark`. Results in `docs/history.md`. Design, reasons and limits: `docs/placement-design.md`.
- **Zones are for people only.** Create deployers and other fake players keep Quark's placement: a deployer on a moving contraption "clicks" near a block's edge and made fins (found in game, Dec 20; the fix confirmed in game on a gantry, Dec 21).
- **Not tested automatically:** clicking the thin side of a vertical slab to continue a row (tried in game).
- **Quark's own and Vertical Slabs Everywhere's vertical slabs** have the same zones since Jan 1, 2027, through our separate mod Vertical Slab Zones (section 3).
- **Open, for later:** sneaking does nothing on fins; revisit only if it turns out to matter.

### Live since Dec 20, 2026

`1.1.0` runs on the live server and is on the pack's `main` (since Dec 26). **Every block ID and stored value is permanent** (section 7), and going back to 1.0.1 would delete the new blocks. Never replace a released jar; a fix becomes `1.1.1`. Raise `mod_version` before the next build. How the releases went is in `docs/history.md`.

- **Releasing an update:** follow `docs/releasing.md` step by step: build and test, a local test server with a copy of the world, GitHub release, pack branch, one more start of the test server from it, backup with the server stopped, merge into the pack's `main`. Pushing that merge is the go-live: server and players follow it.
- **The pack repo (SchmoeCraft) is the developer's own learning project:** they make the pack changes themselves. Read and check it, never edit it.
- **After every start following a mod update,** compare these log lines: "Registering 17245 variant blocks", "Registered 140 vertical slab variants" (Vertical Slabs Everywhere), "All 17245 variant loot tables are loaded". If the 140 goes down, placed slabs were deleted. Vertical Slab Zones logs "The Quark patch is active"; if it says "NOT active", Quark has probably changed, and only placement is affected.
- **Distant Horizons is pinned at 3.3.3.** 3.5.0 is out and changes how LODs are kept in video memory and how glass is drawn; our mod was tested on 3.3.3 and 3.4.1 only. Updating to 3.4.1 resets its whole config, on the server and for every player (tested Dec 20). Rebuild the pack's config, copycat list included, from the new version's file.
- **packwiz replaces a config only when the pack's copy changes,** and then replaces the whole file, with the player's own settings.

**Still to do** (the developer does these):
1. Watch the server's log ("Can't keep up!") and memory with several players and while exploring. So far (Dec 23) only the developer has played, mostly in one area, and saw nothing in the log. That doesn't cover heavy chunk loading, the usual cause of hitching.
2. Once every player has started the game once (not yet, Dec 23), set `preserve = true` for `config/DistantHorizons.toml` in the pack's `index.toml`, so later pack changes don't overwrite players' settings. `packwiz refresh` keeps the flag (tested Dec 20). Existing players and the server then no longer get changes to that file.

---

## 11. Sources

- ChippedExtras: https://github.com/puredoom/ChippedExtras · https://www.curseforge.com/minecraft/mc-mods/chippedextras
- Athena: https://github.com/terrarium-earth/Athena (`common/.../api/client/utils/CtmUtils.java`)
- Create (copycats): https://github.com/Creators-of-Create/Create, branch `mc1.21.1/dev`, `src/main/java/com/simibubi/create/content/decoration/copycat/`
- Vertical Slabs Everywhere: https://github.com/jim7061/vertical-slabs-everywhere · https://modrinth.com/mod/vertical-slabs-everywhere
- Vertical Slab Zones (ours): https://github.com/Joey-Schmoe/vertical-slab-zones
- Chipped: https://modrinth.com/mod/chipped
- SchmoeCraft pack: https://github.com/Joey-Schmoe/SchmoeCraft
