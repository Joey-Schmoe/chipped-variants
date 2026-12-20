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
| Later, not in version 1 (Dec 19, 2026) | Chipped Chisel, the pattern swapper: a hand-held item that changes the pattern of a placed Chipped block or variant in the world (`docs/swapper-design.md`). Swapping a pattern within the same shape is 1:1, so no ratios are involved |
| Out of scope | Mixed slab stacking (dropped; Double Slabs was rejected, see section 3) |
| Out of scope | Walls (dropped Dec 18, 2026) |
| Out of scope | Dynamic variant generation for any block or mod. Keep the block list in one place so it could be added later, but don't build it |

---

## 2. Project facts

- **Mod ID:** `chipped_variants` (decided Dec 17, 2026). NeoForge mod IDs must match `[a-z][a-z0-9_]{1,63}`, so no hyphens. The repo and display name can be `chipped-variants`. The name may change later. Changing the **mod ID** after blocks are placed in the world deletes them, so settle it before the first build goes on the server.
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
- Backups: Simple Backups (3 rotating) plus manual downloads. There's no permanent test server; Phase 5 uses a temporary one on the dev machine (section 10).
- The pack's `decisions.md` direction applies: Vanilla+ around Create, and mods that do one specific thing.

### Planned companion mod (separate jar, unmodified)

- **Vertical Slabs Everywhere** (`jim7061/vertical-slabs-everywhere`): NeoForge 1.21.1, MIT. Requires **Moonlight Lib** (added to the pack together with it), Quark and Zeta. It adds Quark vertical slabs for every slab other mods register. It's optional and covers non-Chipped slabs. It **does not** fix Athena connected textures (section 4.3), so this mod makes its own vertical slabs for Chipped variants.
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
1. **Appearance:** override `getAppearance()` to return the parent block's default state, but **only for flush faces and matching face depths**; otherwise return air. Athena hides any face whose neighbor has the same appearance, so "always the parent" would delete a bottom slab's top face under a parent block. Exact rule: `docs/phase2-design.md` section 3.2.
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

---

## 6. Phased plan

Each phase ends with its checks passing and a commit the developer reviews. Don't start the next phase with a failing check.

**Phase 0: Environment**
- NeoForge 1.21.1 MDK (ModDevGradle), Java 21, MIT LICENSE, README, `.gitignore`.
- Dependencies from the Modrinth Maven: Chipped (NeoForge 1.21.1 4.0.2), Resourceful Lib, Athena, Quark, Zeta. **Check the current versions** in the pack's `mods/*.pw.toml` and match them.
- Check: `runClient` launches with Chipped and Quark loaded; `runData` and `build` succeed on an empty mod.

**Phase 1: Slabs and stairs, plain models**
- Discovery, generated list, registration, plain JSON models (temporary), loot, tags, recipes, lang.
- Check: a dev world places slabs and stairs for several families (stone, wood/planks, glass, a rotatable concrete); breaking them drops the right items; recipes appear in EMI; `runServer` loads with a client connected. Review the discovery counts.

**Phase 2: Wrapper models and appearance (highest risk)**
- Custom model loader, wrapper baked model, `getAppearance()` overrides, flush-face rules. Use Create's copycat code as the reference.
- Check:
  - a connected-texture Chipped block's slab connects to an adjacent full block, and slabs connect to slabs;
  - non-flush faces don't wrongly connect;
  - translucent and cutout parents render correctly;
  - tinted parents keep their tint;
  - **Distant Horizons** renders the variants with correct colors at LOD distance.
- Test on the dev client with DH, and with Iris both on and off.

**Phase 3: Vertical slabs**
- Subclass Quark's vertical slab with appearance and wrapper support; recipes and tags.
- Check:
  - placement, rotation, doubling and waterlogging match a Quark vanilla vertical slab side by side;
  - connected textures work;
  - with Vertical Slabs Everywhere installed, it creates **no** duplicates for our blocks.

**Phase 4: Hotkey and pattern crafting**
- Keybind, message, server validation, Chipped menu opening, workbench recipes for our variants.
- Check (the design changed during the phase, see 5.5):
  - works from the player inventory, from a container (chest) screen, and while playing;
  - the stack moves correctly with no duplication or loss, including stacks >1 and a full inventory;
  - multiplayer works on the dev server;
  - no conflict with EMI's key.

**Phase 5: Pack integration**
- Test against a **copy of the server world** with the full pack, including the Copycats+ removal and Vertical Slabs Everywhere + Moonlight.
- Check: startup time and memory against the baseline, no log errors, LODs correct.
- Cut a GitHub release and add it with `packwiz url add` in a pack branch.

**Design session, before Phase 5:** done (Dec 19, 2026). The version 1 features it settled are listed in section 10 and come before Phase 5. Walls (Dec 18, 2026) and steps (Dec 19, 2026) were dropped.

---

## 7. Testing and world-safety rules

- Never test on the live world. Use the dev world, then a **copy** of the server world.
- Before any build goes on the server: confirm Simple Backups ran and download a manual backup.
- Freeze the mod ID and variant ID scheme before the first server deployment. After that, never rename or remove a registered block without an explicit migration plan agreed with the developer.
- **The block list is frozen at the first release** (decided Dec 18, 2026). `src/gametest/resources/released_ids.txt` lists every block and the names of what it stores. The test `releasedBlocksStillExist` fails if one is gone, or if a new block isn't listed yet; it then writes the lines to add to `build/gametest/released_ids_to_add.txt`. Once a build has been on the server, only add lines.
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
- **Don't touch the SchmoeCraft pack repo or server** without asking. That includes `decisions.md`, `mods/` and configs.
- **No publishing:** no CurseForge or Modrinth uploads, no PRs or issues on third-party repos.
- **For crashes:** work from the `Caused by` chain and the top of the stack trace. If a full log is pasted, use the relevant part and say what to trim next time.
- Before large or long-running operations (many tool calls, big refactors, long builds), say what you'll do and wait for a go-ahead.
- At the end of each session that changed something, give a short status update for this file (section 10).

---

## 10. Status

- [x] Planning complete (Dec 17, 2026)
- [x] Phase 0: environment (Dec 17, 2026)
  - Package `io.github.joeyschmoe.chippedvariants`; main classes `ChippedVariants` and `ChippedVariantsClient` (client-only entry point).
  - Dependencies come from the Modrinth Maven repository, pinned to the pack's Modrinth version IDs in `gradle.properties`: Chipped 4.0.2, Resourceful Lib 3.0.12, Quark 4.1-490, Zeta 1.1-41, Athena 4.0.6. When the pack updates a dependency, copy the `version =` ID from its `mods/*.pw.toml`. **`neo_version` must match the pack too** (`neoforge` in its `pack.toml`): `mods.toml` uses it as the minimum version, so a newer one stops the mod from loading. It was 21.1.268 against the pack's 21.1.265 until the pre-Phase 5 audit.
  - **Athena is client-only in the pack** (`side = "client"`), so it isn't on the server. It's `localRuntime` here, never a compile dependency. Server-side code must not reference Athena classes.
  - Expected harmless dev-log warnings: missing Quark/Zeta mixin refmaps, Quark's optional Lootr mixin, vanilla teleport-command ambiguity.
  - The dev machine has no Python; use PowerShell or Bash for scripting.
- [x] Phase 1: slabs and stairs (Dec 18, 2026)
  - **Checks passed** (developer, dev client and server): placing and breaking wool, obsidian, wood, glass and bricks, with correct drops, double-slab counts and tool tiers; wooden slabs burn as fuel; recipes visible in EMI; variants render as Distant Horizons LODs (note: viewing through a spyglass raises DH's detail level, so don't use one when checking LODs); `runServer` with a client connected.
  - **Workflow.** `runDiscover` scans Chipped's palette families (public `ModBlocks` fields, via reflection) and writes `src/discovery/resources/chipped_variants/variants.json`, which is committed and read at startup, plus `src/discovery/report.txt`, which is committed for review. `runData` (with `--existing-mod chipped`) generates models, loot, tags, recipes and lang into `src/generated/resources`, also committed. After changing `DiscoveryRules`, run `runDiscover`, diff the list, then run `runData`.
  - **List at the end of Phase 1:** 5,341 parents in 168 families → 10,682 blocks. Capability filter: no block entity, full cube, model render shape, class `Block` / `RotatedPillarBlock` / Chipped `DirectionBlock` / `TransparentBlock`. Since then: vertical slabs (Phase 3) and 249 more parents (version 1 features, the current numbers).
  - **Stairs are vanilla `StairBlock` (80 states)**, decided Dec 17 after a benchmark with FerriteCore + ModernFix (pack defaults). The full plan costs +228 MB client heap, +3.5 s client startup, +140 MB server heap. A 16-state stair that computes its corners from neighbors would save ~100 MB but breaks vanilla stair compatibility. Revisit only if Phase 5 shows memory trouble. (The benchmark branch and worktree were deleted after Phase 1; these numbers are the record.)
  - **Chipped facts found:**
    - Every Chipped block uses `noLootTable()`; a Chipped mixin makes `chipped:` blocks drop themselves. `ofFullCopy` copies that, so variants set their own loot table, and a startup check fails if any variant doesn't use `chipped_variants:blocks/<id>`.
    - Copied map-color and light functions can read parent-only properties (logs read `axis`), so both are frozen to the parent's default state.
    - Chipped sets render types in code, per family: glass, stained glass and ice are translucent. The wrapper model gets them by asking the parent's model with the parent's state. In code, read them with `ItemBlockRenderTypes.getRenderLayers`, not `getChunkRenderType`.
    - Chipped's tool tags are family tags (`#chipped:stone`) inside vanilla `mineable/*.json`. Chipped only uses `needs_diamond_tool`.
  - **Recipes:** crafting for every variant. Stonecutter only for `mineable/pickaxe` parents, ice included (decided Dec 18; still so after Phase 4). No recipe-book advancements: 21k would be re-checked on every inventory change. Vanilla's `stonecutterResultFromBase` defaults to the `minecraft:` namespace, so we use explicit IDs.
  - **Names** follow vanilla style ("Stone Bricks" → "Stone Brick Slab", "Oak Planks" → "Oak Slab"); names that would collide keep Chipped's wording.
  - **Tags:** NeoForge 1.21.1 has no `c:slabs` / `c:stairs` (only sandstone ones). We use `minecraft:slabs` / `stairs` / `wooden_*`. For Quark's vertical slab tags, see 4.3.
  - **Dev runtime** at pack versions: EMI 1.1.24, Distant Horizons 3.3.3, Sodium 0.8.13. **Sodium is held at 0.8.13 (Dec 18, pinned in the pack):** 0.8.15 needs a newer Veil than the one the current Sable release bundles. Update it together with the pack once Sable ships a fixed release.
    - **Sodium wasn't really active in dev runs until Dec 18 (Phase 2 step 6).** Its jar is a starter with the real mod inside. As a `localRuntime` dependency only the starter loaded: the mod list showed Sodium, but vanilla's renderer drew everything. All in-game checks before that, including Phase 1, used vanilla's renderer. It's now on `clientAdditionalRuntimeClasspath`. To check that it's active, look for "Loaded configuration file for Sodium" in the log.
    - **Test switches:** `-Piris` adds Iris. `-PtestDir=<name>` uses the game folder `run/<name>`, for trying other mod versions, e.g. `-PtestDir=dh34 -Pdistanthorizons_version=BoqqUsRP` (DH 3.4.1).
    The pack stays on DH 3.3.3 by choice. DH 3.4.0 adds "block model rendering" for LODs, which may exercise our models more directly; the Phase 2 wrapper passed the in-game test on DH 3.4.1 (Dec 18).
  - **Jar is zip64.** Phase 1's ~77,000 generated files exceeded the classic zip limit of 65,535 entries, so the `jar` task sets `zip64 = true`. Phase 2 brought it down to 60,704, but vertical slabs will cross the limit again, so keep it. Dev runs load from build folders, not the jar, so **run `./gradlew build` as part of every step's checks**; this failure went unnoticed from step 3 to step 5. The built jar opens with Java's zip filesystem (which NeoForge uses to read mod jars), with all files readable (checked on the Phase 1 jar, Dec 18). It also loads in a real NeoForge install (Dec 18, pre-Phase 5 tests).
  - **Menu clutter.** `assets/emi/index/stacks/chipped_variants.json` (in `src/main/resources`) filters every `chipped_variants:` item out of EMI's item list; recipes still show under the parent's uses (U). Players can override it with a resource pack. Creative items are `PARENT_TAB_ONLY`: in our tab, not in creative search. EMI 1.1.24 has no collapsible item groups.
  - **Pre-Phase 2 review (Dec 18, 2026)**, a cold review of Phase 1 before heavy implementation. Fixed:
    - **Tags:** besides tool tags, variants copy `dragon_immune` (obsidian), `infiniburn_overworld` (netherrack) and `impermeable` (glass) from the parent, plus the item tag `non_flammable_wood` (crimson and warped; without it those variants burned as furnace fuel). `ParentTags` reads block or item tags. Not copied on purpose: `minecraft:ice`, `minecraft:wool`. Since the pre-Phase 5 audit, wool variants do copy `dampens_vibrations` (quiet footsteps, like carpets) but not `occludes_vibration_signals`, and every variant takes its mining speed from its parent, so shears are fast on wool variants. The full list of tags left out is `NOT_SHARED` in `VariantDataTests`.
    - **Loot check at server start:** logs an error if any variant's loot file didn't load (e.g. `runData` not rerun after `runDiscover`).
    - **Glass variants** repeat vanilla `TransparentBlock`'s three overrides (skylight passes, no shading, empty visual shape). Confirmed in game.
    - **Confirmed correct:** `StairBlock` in 1.21.1 only uses the base state for explosion resistance; what `ofFullCopy` copies (only drops, map color and light needed handling); Chipped registers no flammability (variants not catching fire matches parents); no server code references Athena.
  - **Known limit:** variants of horizontal (`DirectionBlock`, 96) and pillar (549) parents only show the parent's default orientation. Fixed in version 1, step 3.
- [x] Phase 2: wrapper models and appearance (Dec 18, 2026)
  - **Where things are:** `client/model/` has the wrapper (`VariantBakedModel`), shapes as eighth-blocks (`Octants`), face cutting (`QuadClipper`) and the model file reader (`VariantModelLoader`). `variant/` has the connection rule (`Appearance`) and glass face hiding (`FaceHiding`); both run on the server too. The reasons are in `docs/phase2-design.md`; its sections 11-13 say where the code differs from the plan.
  - **Rules to keep:**
    - The parent model gets the **parent's** state in `getQuads` and `getRenderTypes`, and the **variant's** state in `getModelData`.
    - Cache per `VoxelShape` object, never per block state (~460,000 variant states).
    - DH 3.3.3 swaps slab states to `type=double` and asks for quads with no level or render type. The wrapper must return quads for every layer in that call.
    - **Air is the "don't connect" appearance** (decided Dec 18). Safe for Athena. If any mod misbehaves next to our variants, suspect this first; scan the pack's jars for `getAppearance` callers in Phase 5.
  - **Accepted limits:** a full block's side connects along its whole edge to a slab, and a stair's inner step face reuses the outer face's connections. Both looked fine in game.
  - **Step 1 done (Dec 18, 2026): octant wrapper model**, in `client/model/`. Datagen writes one blockstate, block model and item model per variant. In-game checks passed (shapes, glass and ice, stair icons, particles, DH 3.3.3 colors).
    - **Memory:** client heap at the title screen went from 1,108 MB to 652 MB (3 runs each, after a forced GC, with FerriteCore and ModernFix added temporarily). Don't compare with Phase 1's +228 MB: the saving is larger than that figure, and why is unexplained. Both runs were before Sodium was really active, so **Phase 3 needs a fresh baseline**.
    - **Found:** with no model data, Athena's giant, pillar and limited-pillar models (373 parents) return all six sides' quads for *any* requested side. The wrapper keeps only quads facing the requested side.
    - **Found:** Athena's no-data fallback puts a pillar's side texture on its top. Items therefore use the parent's *item* model.
  - **Steps 3 and 4 done (Dec 18): connected textures.** The rule is in `variant/Appearance.java` (common code, no Athena). Checked with 16 block combinations run through Athena in the client, for all 1,269 connected-texture parents, and then in game by the developer, including DH colors.
    - Parents with an `axis` property answer "the parent" even for non-flush faces: Athena reads the pillar's axis from that answer. All 248 `athena:pillar` parents have `axis`; no other Athena parent does.
    - **Chipped bug, left alone (decided Dec 18):** the tops of placed `athena:pillar` blocks show the side texture, because Chipped lists it as `particle`, which Athena uses for the ends. The developer confirmed it in a client without our mod. Our variants match the placed parent; item icons show the proper end. A modpack resource pack correcting those 248 blockstates would fix both.
  - **Step 5 done (Dec 18): faces between glass variants are hidden**, in `variant/FaceHiding.java`. Two hooks share one rule: `skipRendering` hides our face, and NeoForge's `hidesNeighborFace` hides the face of the full Chipped block next to us. Vanilla and Sodium use both. Checked for every slab and stair shape pair of the 197 glass parents, and in game with vanilla's renderer.
    - 66 translucent parents (by the counts, the `minecraft:ice` family) don't hide faces between their own full blocks in Chipped. Our variants match that.
  - **Step 6 done (Dec 18): in-game checks passed** by the developer with real Sodium 0.8.13, with Iris 1.8.14-beta.1, and with DH 3.4.1 in a separate game folder.
  - **How it was checked (reuse this).** There are no committed tests. For each step, a temporary class in `client/model/` ran once at the title screen in `runClient`, printed pass/fail lines, closed the game, and was deleted before the commit. A small fake `BlockAndTintGetter` (a map of positions to states) is enough to run Athena and face culling on any block combination, for every parent.
  - **How memory was measured:** add FerriteCore (`maven.modrinth:ferrite-core:x7kQWVju`) and ModernFix (`maven.modrinth:modernfix:ZDZENbHH`) as `localRuntime` without committing. Launch 3 times with nothing else running, wait for ModernFix's "Game took ... seconds to start" line, then `jcmd <pid> GC.run` twice and `GC.heap_info`.
- [x] Phase 3: vertical slabs (Dec 18, 2026)
  - **Where things are:** `variant/VariantVerticalSlabBlock` extends Quark's `VerticalSlabBlock`. The research, decisions and measurements are in `docs/phase3-design.md`. The Phase 2 code needed only the item icon's shape in `Octants.ofItem`.
  - **List at the end of Phase 3:** 5,341 parents → 16,023 blocks, with IDs that include the parent's mod ID (5.1). About 96,400 generated files.
  - **Found:**
    - Quark's `type` is the side the open face looks toward: `type=north` fills the south half.
    - Quark sets furnace fuel only for its own blocks. `VariantFuelProvider` writes NeoForge's fuel file for our 347 burnable wooden ones.
    - Quark's tag for its vertical slabs is `quark:vertical_slab` (singular); `quark:vertical_slabs` includes it. Like Quark's, ours aren't in `minecraft:slabs`.
  - **Recipes** match Quark's: 3 slabs → 3 vertical slabs, 1 vertical slab → 1 slab, and stone-like parents → 2 in the stonecutter.
  - **Checked automatically, no failures:** placement against Quark's own slab (20,736 cases), rotation, water, drops, tags, fuel, 12 connected-texture scenes for all 1,269 Athena parents, and glass faces for every shape pair. Then tested in game by the developer.
  - **Vertical Slabs Everywhere** skipped all 5,341 of our slabs with no config. Tested on a server with only Chipped and Quark; repeat with the full pack in Phase 5.
  - **Cost of vertical slabs** (FerriteCore, ModernFix and real Sodium, average of 3 runs): client heap 644 → 704 MB, server heap 444 → 462 MB, about 1 s more startup on each.
  - **Accepted limit:** where a west-facing slab sits on an east-facing one, the border line between them is missing (as with a bottom slab beside a top slab).
  - Also tested on a dedicated server with a client connected (Dec 18, pre-Phase 5 tests).
  - **Adding another shape:** the compiler doesn't point out a missing case in the block tag, item tag, loot, recipe and fuel providers. Check their output by counting.
  - **Test script lessons:** a new game folder (`-PtestDir`) opens on Distant Horizons' update screen, so don't wait for the title screen. Give every wait a time limit, and make sure a memory reading comes from the game's process, not Gradle's.
- [x] Phase 4: hotkey and patterns for variants (Dec 18, 2026)
  - Built on a feature branch and merged with a merge commit, so `git revert -m 1 <merge commit>` removes the whole feature. It adds no blocks or items, so no world depends on it.
  - **Where things are:** `workbench/WorkbenchNetwork` has the two messages (open the workbench; select this slot), `client/workbench/WorkbenchHotkey` the key. `VariantRecipeProvider` writes the workbench recipes. No menu or screen of our own, no mixins.
  - **How the stack gets selected:** Chipped's menu can't be opened with a selection, so once it's open, the client clicks the slot through the screen's normal `mouseClicked`. Chipped's code then updates the client and server copies of the menu itself.
  - **Rules to keep:**
    - Opening from a chest slot does a normal shift-click first. Output slots are ignored, since shift-clicking them would craft.
    - The menu is opened after `doCloseContainer()`. Without it, items on the cursor or in the 2x2 grid stay behind in the player's inventory menu.
  - **Workbench groups:** 169 per shape, copied in order from the tags in Chipped's own workbench recipes, not from our family list: Chipped keeps "bricks" and "borderless bricks" apart, and our list has both under `minecraft:bricks`. Where vanilla has the plain slab or stairs (33 slabs, 32 stairs, counting Quark's calcite and dripstone) it's in the group, and so is Quark's vertical slab of it (33). Plain bricks are the only items in two groups: "bricks" and "borderless bricks".
  - **Shape recipes:** stairs → block is ours (1:1). Slabs → block is Quark's "Slabs To Blocks", which builds its list from 3-in-a-row slab recipes, ours included. If that Quark module is ever turned off, slabs can't go back to blocks.
  - **Checked automatically, no failures:** groups equal Chipped's for all 16,023 variants; V while playing, over an inventory slot, over a chest slot, with items on the cursor, with a full inventory, and while typing in chat; crafting patterns for stairs, slabs, vertical slabs and plain vanilla slabs; stairs → block for all stairs; Quark's slab list for all slabs; crafting on a dedicated server. Then tested in game by the developer: V on held, inventory and chest items, Chipped's workbench and Saw on variants, and stairs → block. Shift + Craft was tested on the earlier version.
  - **EMI loading cost.** EMI "bakes" recipes in the background on each world join; pages already open meanwhile. Time with neither addition 16 s, with the workbench groups 24 s, with the 5,341 stairs → block recipes too 32 and 43 s (two runs; the others are one run each, and vary).
  - **First to cut: the 5,341 stairs → block recipes** (decided Dec 18). They stay for now. If the full pack or its server has memory or performance trouble, remove them first, or replace them with one programmed recipe, as Quark does for slabs (EMI would then need a small plugin to show it). Removing recipes never affects a world. They cost 13 MB on a client and 9 MB on the server (Dec 19).
  - A mouse button works as the hotkey, and no mod in the pack conflicts with V (Dec 18, pre-Phase 5 tests). Bound to right-click, it takes over right-clicks on supported items in inventories.
  - **How it was tested (reuse this):** a temporary client class drove the real game with key and mouse events in a new world, then joined a dedicated server. Use `-PtestDir=../build/<name>` for throwaway game folders, one each for client and server. Run `./gradlew classes` once first: two Gradle runs building at the same time broke each other. Have the client wait for the server's port, and clear the player's inventory at login.
- [x] Before Phase 5: code audit, automatic tests and in-game tests of the built jar (Dec 18, 2026)
  - Phase 5 is in effect the release stage (a GitHub release for the pack, see section 2), so IDs and features should be settled here. The ID freeze rules are in section 7.
  - **Audit done (Dec 18, 2026).** Fixed: the NeoForge version (Phase 0 note), Quark's plain calcite and dripstone shapes missing from the workbench groups, and wool variants' footsteps and shears speed.
  - **Automatic tests:** `./gradlew runGameTestServer`, code in `src/gametest`, not in the jar. They cover IDs, properties, mining speed, drops, tags, fuel, recipes, workbench groups, placement against vanilla's and Quark's blocks, the hotkey's server side (no item lost or duplicated), and the rules for connected textures and hidden faces.
    - **Rules to keep:** expected results must not come from the code being tested. After writing a test, plant a bug in a copy of the project and check that the test fails. This found a hole in the hotkey test. One bug per run: planted together, one can hide another.
    - **Not covered:** anything drawn on screen (wrapper model, Athena, Distant Horizons), the key itself, and recipes of other pack mods. Distant Horizons can't run on the test server.
  - **GitHub** builds the jar, runs the tests, and compares `src/generated` and the block list with a fresh run, in three jobs.
  - **Built jar tested by the developer (Dec 18, 2026), no problems found.** In a small Prism instance (Chipped, Quark and their libraries): textures, connections, drops, shears, sculk sensors, and the hotkey on V and on a mouse button. In the full pack with a copy of the server world: loading, LOD shape and color, and no key conflict. The log had no errors from our mod.
  - **Cost in the full pack** (singleplayer, so client and server together; world copy, standing still; one run each): objects in use 2,249 → 2,869 MB (**+620 MB**), startup about 38-40 → 43 s, EMI's recipe loading 8 → 14 s. The split by part was measured later in the dev setup: `docs/memory-results.md`. With Prism's 4 GB, singleplayer had little room left, so use 6-8 GB.
    - **How to measure:** `jcmd <pid> GC.class_histogram` twice, game unpaused, and use the total on the last line. `GC.heap_info` after `GC.run` is wrong in a running world: the game makes over 1 GB of short-lived data every few seconds. Use a fresh world copy for each run.
  - **Copycats+ is already off the live server** (developer, Dec 18, 2026). World backups from before that log errors about `copycats:` blocks; those aren't ours.
  - **Dedicated server tested by the developer** (dev server, client running the built jar): vertical slabs on every side and on top, doubling, 2 drops, water in and out, connections between parent and all three shapes, and everything in place after rejoining.
    - The client needs our jar too, or NeoForge refuses the connection ("Channel of mod "Chipped Variants" failed to connect").
    - `runServer` doesn't accept typed commands. To use commands, comment out `programArgument '--nogui'` in `build.gradle` for the session; the server then opens a window with a command box.
- [x] Design and feature session, before Phase 5 (Dec 18-19, 2026). The version 1 feature set is settled; what's built is listed under "Version 1 features"
  - **Memory cost by part is measured** (Dec 19): `docs/memory-results.md`. In the dev setup the mod costs about 241 MB on a dedicated server and 365 MB on a client in a world. Three quarters of that is the blocks themselves, not recipes. The full pack's +620 MB isn't fully explained.
  - **Steps: dropped** (decided Dec 19). Create's own copycat steps are used instead, hidden from Distant Horizons with its `ignoredRenderBlockCsv` setting (in DH 3.3.3, "Ignored Block CSV" under culling). That's a client setting, so the pack has to ship it. Extended to all copycats in Phase 5.
  - **Stairs → block recipes stay** (decided Dec 19): they cost 13 MB on a client and 9 MB on the server.
  - **Pattern swapper, the Chipped Chisel: paused on Dec 19, not part of version 1.** It turned out bigger than its low priority justifies. The server side is built on the branch `chipped-chisel`, without anything usable in game. Don't merge that branch as it is. To continue, read `docs/swapper-design.md` **on that branch**, "Before continuing" first. Adding it later is safe for worlds: one item, no blocks.
  - **Design pass** (Dec 19):
    - **No config for turning families off.** It would delete placed blocks, and server and clients would need the same settings.
    - **Vertical Slabs Everywhere goes in the pack,** as planned. Quark stays in the pack too.
    - **Later, not for version 1:** our own vertical slab instead of Quark's, so the mod doesn't require Quark if it's ever published. World-safe if the IDs and the `type` and `waterlogged` properties stay the same. We'd also have to replace Quark's tags and its slabs → block recipe.
    - **In version 1:** pattern direction for variants of rotatable parents, inner wood on cut logs, and 249 more parents (glazed terracotta, sand, gravel, pumpkin, soul sand, moss, hay, sponge). Cut logs store a bark/wood choice, which only commands can set until the chisel exists. Design: `docs/rotation-design.md`. Nothing in the current block list is cut.
    - **Tested since:** our variants on Create contraptions, in schematics and on Aeronautics / Sable ships (results under "Version 1 features"). The variants' weight on ships was never compared in game.
- [x] Version 1 features, on the branch `version-1-features` (Dec 19, 2026)
  - Research and decisions: `docs/version1-notes.md`.
  - **Review done (Dec 19)**, `docs/version1-notes.md` section 9. The chisel is paused (see above).
    - **Found and fixed:** slabs and stairs of mud and soul sand copied the full block's "suffocates, blocks view, conducts redstone, mobs spawn" rules, so they pushed players and blacked out the screen. Wool variants weighed too much on Sable's ships; `physics_block_properties/wool.json` gives them half a wool block.
    - **Quark's "Automatic Recipe Unlock" must stay off in the pack** (turned off there Dec 19). It saves every recipe in every player's file: with our 39,400 recipes, 6.3 MB per player instead of 0.6, and 150 ms per save instead of 15.
    - **Server memory in the full pack:** 973 MB without our mod, 1,275 with `main`, 1,318 with this branch.
  - **Step 1 done (Dec 19): 249 new parents**, from 23 families. **Current list:** 5,590 parents in 191 families → 16,770 blocks, 192 workbench groups per shape, about 106,500 generated files. Nothing was removed from the list. Passed the automatic tests and the developer's look in game.
    - Behavior that variants do and don't take over, and the tags left out: `docs/rotation-design.md` section 5.
  - **Step 2 done (Dec 19): variants store the direction of their pattern, and logs store bark or wood.**
    - All of it is in `variant/PatternState.java`. Properties: `pattern_axis`, `pattern_facing`, `bark`. **Their names are saved in worlds: freeze them with the IDs at the first release.** Never rename them to vanilla's `axis` or `facing`: from Create's code, its contraptions would then stop flipping our slabs.
    - 680,544 block states, 143,904 more than without it. Memory: Phase 5.
    - Lying log variants have the bark color on vanilla maps, like the full block. Exception: a bottom slab with wood on top has the stripped log's color (`PatternState.seenFromAbove`). JourneyMap, which the pack uses, reads the model's textures instead (from its code).
    - Tests in `PatternTests` compare with placing, turning and mirroring the full block. All planted bugs were caught. Copies for planted bugs don't need `src/generated`: tests that need data then fail, the others work.
  - **Step 3 built (Dec 19): the model draws that direction.** Passed in game. Checked with a temporary title-screen class for all 829 parents that can be turned, in every direction: double slabs draw exactly what the full block draws in six scenes (one without world data, as Distant Horizons asks), and so do the undersides of straight stairs in two. On the old model the same check failed in every scene.
  - **Step 4 built (Dec 19): inner wood and mushroom flesh**, in `client/model/Insides.java`. Passed in game. Cut faces along the grain of the 83 logs come from vanilla's stripped log, and all cut faces of the 37 mushroom blocks from vanilla's mushroom block without skin. Item icons too. With `bark=true` a log's cut faces show bark as before; until the chisel exists, only commands can set it. Checked with a temporary title-screen class: texture of every cut face in every state, grain direction, icons, and that the outside didn't change.
  - **In-game test of steps 1, 3 and 4 (developer, Dec 19): everything passed.** Notes:
    - Stairs connect even when their patterns point in different directions. Clicking the lower part of an existing stair gives another direction than clicking the ground in the same spot, because the clicked face decides. Accepted, not a bug.
    - Melon variants are hard to read visually, but they stay (decided Dec 19).
  - **Tested by the developer with Create and Aeronautics (Dec 19).** Details: `docs/version1-notes.md` section 6.
    - Ships: shapes, textures and connections stayed right through assembling, moving, turning upside down and disassembling.
    - **Contraptions: our blocks get no turning rules of their own** (decided Dec 19). Slabs, vertical slabs and stairs turn like vanilla's and Quark's, mistakes included. Don't register them in Create's `MovedBlockTransformerRegistries`.
    - **Schematics: double vertical slabs cost 2 items** (decided Dec 19, because 1 item for 2 drops breaks the balance). Create is an optional dependency for this: only `compat/CreateCompat` may use its code, and only `ChippedVariants` may call that, after checking that Create is installed. Quark's own vertical slabs still cost 1.
    - The test server loads Create. `./gradlew runGameTestServer -PwithoutCreate` checks that the mod works without it.
- [ ] Phase 5: pack integration
  - **Tested on Dec 19, 2026 with `1.0.0-rc1`, all passed:** the full pack on a local dedicated server with a copy of the server world, and the developer joining with the full client. Sample blocks, connections, drops, V, soul sand, schematic cost, LODs with shaders on and off, rejoining. No errors from our mod in either log. 66 sample variants were placed and survived every restart.
  - **Memory:** server idle 900 → 1,263 MB on the first start and 845 → 1,237 MB after a restart. Client in the world 2,410 MB of 8 GB, with no matching run without our mod.
  - **Vertical Slabs Everywhere 1.0.1 with Moonlight 3.9.6 goes in the pack** (developer, Dec 19, unless a problem turns up). It skipped all 5,590 of our vertical slabs and added 140: Create, Create Deco, AE2 and Oritech. No clear memory cost on the server. Its slabs don't connect textures; accepted, and not ours to fix.
    - It decides at every start which blocks to add. If an update of another mod adds its own `_vertical_slab` with the same name, VSE stops adding its version and placed ones are deleted (from its description, not tried). Compare its log line "Registered 140 vertical slab variants" after mod updates.
  - **All copycat blocks get hidden from Distant Horizons** (developer, Dec 19), in `ignoredRenderBlockCsv` in the pack's `DistantHorizons.toml`. They exist only in Create (4 IDs) and Create: Connected (13 IDs). Tried in game with `create:copycat_step` only.
  - **Automatic tests beside the pack's server mods (Dec 19):** 25 of 27 pass. JourneyMap was left out, because it crashes on the test's simulated player. The two that fail are differences with the pack, not lost blocks or items:
    - The pack has Quark's "More Stone Variants" off, which turns off the recipes of Quark's calcite and dripstone slabs and stairs. Chipped's workbench still offers those six blocks in our groups. Not fixed.
    - Other mods' tags that variants don't copy. The ones players could notice: wool variants don't count as airtight for Aeronautics' balloons, and Farmer's Delight's knives aren't faster on them.
    - To repeat: copy the pack's mods and configs into `build/gametest`, without the mods that Gradle already adds. Create: Central Kitchen's own test classes must be deleted from its copied jar, or the server doesn't start.
  - **`getAppearance` scan of the pack (Dec 19):** no problem found, see `docs/phase2-design.md` section 3.3.
  - **Test server:** the folder `schmoecraft-test-server` on the Desktop, outside the repo; `run-test.sh` starts it, measures and stops it. Join with `127.0.0.1`, not `localhost`. Delete it after Phase 5.
  - **Left:** hide the other copycats, release `1.0.0`, pack branch, test that branch as players will download it, manual backup with the server stopped, go live.

---

## 11. Sources

- ChippedExtras: https://github.com/puredoom/ChippedExtras · https://www.curseforge.com/minecraft/mc-mods/chippedextras
- Athena: https://github.com/terrarium-earth/Athena (`common/.../api/client/utils/CtmUtils.java`)
- Create (copycats): https://github.com/Creators-of-Create/Create, branch `mc1.21.1/dev`, `src/main/java/com/simibubi/create/content/decoration/copycat/`
- Vertical Slabs Everywhere: https://github.com/jim7061/vertical-slabs-everywhere · https://modrinth.com/mod/vertical-slabs-everywhere
- Chipped: https://modrinth.com/mod/chipped
- SchmoeCraft pack: https://github.com/Joey-Schmoe/SchmoeCraft
