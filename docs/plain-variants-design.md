# Design: plain slabs, stairs and vertical slabs

Written Dec 21, 2026. **Status: built on the branch `plain-variants`; see "Progress" at the end. Steps 1 to 5 are finished. The tidy keys (`tidy-design.md`) are finished too, on the branch `tidy-keys`, so the release is next.** The design comes from reading code and data files; nothing was tried in game.

## What and why

Many vanilla blocks that Chipped has patterns for have no slab or stairs of their own: amethyst, concrete, wool, terracotta, glass, logs, ice and more. Vanilla has none, and Quark doesn't add them: its vertical slabs feature only stands **existing** slabs upright (checked: 59 of vanilla's 60 slabs have one, all but the unobtainable petrified oak).

So add plain variants of those blocks to our mod:

| | |
|---|---|
| Blocks without a plain slab, stairs and vertical slab | 158 |
| Smooth stone, which only lacks stairs | 1 |
| **New blocks** | **475** (158 x 3 + 1), on top of 16,770: about 3% more |

- IDs follow the existing scheme: `chipped_variants:minecraft_amethyst_block_slab`.
- Only shapes that don't exist yet. Cobblestone keeps vanilla's slab.
- With these, every group in the workbench has exactly one plain item in every shape, which is what the tidy keys need.

**Permanent:** every block added here stays in the world forever, like the others. Adding blocks is safe for existing ones.

Only vanilla and Quark were checked for existing shapes, not the pack's other mods. A duplicate from another mod would be harmless.

## Scope limit (decided Dec 21)

**Only make a plain variant if the block is the base of a Chipped group that already has our variants, and only for shapes that neither vanilla nor Quark has.** That's exactly these 475 blocks. No other vanilla or modded blocks.

It stays in this mod, not a separate one: the plain block is part of Chipped's own group, the tidy keys need it, and it uses the same placement, grain, model and recipe code.

## What already works, from code

- The ID scheme, loot, tags, names and crafting recipes don't care which mod the parent is from. Names fall back to the ID ("Amethyst Block" → "Amethyst Slab").
- `VariantRecipeProvider.workbench` uses our variant for any group member that has one, so the plain ones join their groups without changes.
- Vertical Slabs Everywhere skips names ending in `_vertical_slab`, so its count should stay at 140. Check it.

## What has to change

1. **Discovery** only reads Chipped's palettes. Add each palette's base block, with only the shapes that are missing. The missing shapes come from the same lookup as `plainShape`.
2. **11 blocks have a type that wasn't reviewed yet:** amethyst, blue ice, ice, crying obsidian, magma, mud, netherrack, redstone block and the 3 mushroom blocks. What they should do: next section. Check that their copied properties are safe (slipperiness, random ticks, mud's low collision box).
3. **Three name rules break on vanilla names.** They expect a pattern word in front, such as `nailed_oak_log`:
   - `PatternState.strippedLog("oak_log")` finds nothing and stops the game. For `dark_oak_log` it silently returns stripped **oak**.
   - `PatternState.isCutLog("mushroom_stem")` says yes, so it would be treated as a log.
   - `Insides.of` misses the plain mushroom blocks, so their cut faces would show skin.
4. **Tests** that assume Chipped parents, and `released_ids.txt`: 475 new entries, only added lines.

## Special behavior

**Decided Dec 21: rule A.** A variant behaves like the full block it's made from. The developer's view (Dec 21): ice that doesn't melt or sand that doesn't fall is fine, a magma slab that doesn't hurt isn't.

**Today, from code:**
- **Settings are copied to our variants:** light level, slipperiness, soul sand's slowness, note block sound, glow. So are mining speed, hay's softer landing, Soul Speed, and netherrack's endless fire.
- **Actions aren't, except hay's landing.**
- **But Chipped's own full blocks lack most actions too.** It registers its patterned magma, redstone, ice, amethyst, crying obsidian, mud and netherrack as ordinary blocks. A full patterned magma block doesn't hurt or make bubbles, and a full patterned redstone block gives no power. Its soul sand slows you down but makes no bubble column, because NeoForge only checks for vanilla's block. Its wool doesn't burn.
- So today's patterned variants match their full blocks here. The gap only opens with plain variants, because vanilla's full blocks do have these actions.

| Rule | Plain variants | Patterned variants | Chipped's full blocks |
|---|---|---|---|
| **A. Like the full block it's made from (chosen)** | Work | Decorative, as now | Decorative, as now |
| B. All our variants work | Work | Work | Decorative: a magma slab hurts, its own full block doesn't |
| C. Everything works | Work | Work | Work, but only by patching the game for Chipped's blocks (mixins) |

B and C would change blocks already placed on the live server: a patterned magma floor would start to hurt.

**What plain variants would do.** All possible with overrides in our own block classes, without mixins:

| Behavior | How |
|---|---|
| Magma hurts, and mobs avoid it | Pass `stepOn` on to the parent; answer `getBlockPathType` |
| Bubble columns above magma (down) and soul sand (up) | `getBubbleColumnDirection`, plus the ticks in `onPlace`, `updateShape` and `tick`. Over a bottom slab, the column starts in the block above it |
| Redstone gives power | Pass `isSignalSource` and `getSignal` on. A slab gives full power for half the redstone |
| Wool, logs, hay, bookshelves and others catch fire like their full block | Pass on NeoForge's flammability methods. Parents that don't burn stay that way |
| Stained glass colors a beacon beam; amethyst chimes when hit | Pass on `getBeaconColorMultiplier` and `onProjectileHit` |

With rule A the code asks the parent, so patterned variants keep their behavior without a list of exceptions. Bubble columns need care: NeoForge's answer looks at the state it's given, so pass the parent's state.

**Left out for every variant:**
- falling, melting, soaking up water, spreading with bone meal, carving, sinking in, crying obsidian's drips;
- stripping with an axe, tilling and making paths;
- beacon bases, enchanting power, lodestone compasses, and burning as furnace fuel (coal, logs): these would give a whole block's effect for half the material, or need rules of their own.

**A limit of the game:** a **bottom** ice slab isn't slippery. From code, the game looks half a block below your feet for slipperiness, which is the block under the slab. Top, double and vertical slabs are fine. This is already so for patterned ice, and fixing it needs a mixin.

**Another limit, found Dec 21 while building step 2:** a redstone variant does nothing at the **side** input of a comparator. There the game checks for the real redstone block by name (`SignalGetter.getControlInputSignal`), so fixing it needs a mixin. From code, other redstone uses go through calls we pass on.

## Tags, drops and recipes (decided Dec 25)

Plain variants should look and feel like **vanilla's** slabs, not like Chipped's blocks.

**Tags.** Vanilla's own slabs have only slab and tool tags, so ours stay close to that.
- **Copied from the full block, besides what patterned variants already get:** `crystal_sound_blocks`, `vibration_resonators` (amethyst), `guarded_by_piglins` and the item tag `piglin_loved` (gold, raw gold, gilded blackstone), `snaps_goat_horn` (overworld logs, packed ice), `snow_layer_cannot_survive_on` (ice, packed ice). Chipped's blocks have none of these, so nothing changes for patterned variants.
- **Left out:** everything else. Above all the tags for what a block is made of: a slab in `minecraft:logs` could be crafted into 4 planks. The full list with reasons is `NOT_SHARED` in `VariantDataTests`. A magma slab doesn't heat Create's boilers, because that would be the full effect for half the material.
- Checked against vanilla, NeoForge, Quark, Create and Chipped, not the pack's other mods.

**Drops.** 32 of the 159 blocks don't simply drop themselves:
- **21 give nothing without Silk Touch, and neither do their variants:** 17 kinds of glass, 3 of ice, and mushroom stem. Quark makes full glass drop shards; the variants don't (developer, Dec 25).
- **11 drop something else** (bookshelf, clay, glowstone, sea lantern, melon, snow block, deepslate, gravel, gilded blackstone, brown and red mushroom block). Their variants drop themselves, as vanilla's stone slab does although stone drops cobblestone.
- Patterned glass and ice keep dropping themselves: they're live.

**Snow slabs have their own recipe,** the only clash among our crafting recipes: three snow blocks in a row make vanilla's snow layers. So 1 snow block → 2 slabs, and 2 slabs → 1 block. The second one is ours because Quark's "Slabs To Blocks" only knows slabs made from three in a row.

## Plan

| # | Step | Check |
|---|---|---|
| 1 | Fix the name rules, with tests for all 10 plain logs and stems and the mushroom blocks | Existing variants give the same answers as before |
| 2 | Special behavior, by rule A | Tests: damage, bubble columns, redstone and fire, each compared with the full block, and that patterned variants still do nothing |
| 3 | Discovery, `runDiscover` | Diff of `variants.json`: 159 added parents, **no removed or changed line** |
| 4 | `runData`, automatic tests, planted bugs | 17,245 blocks; every workbench group has one plain item per shape |
| 5 | In game | Logs and stems (bark and wood), mushrooms, glass, ice, magma, mud, glazed terracotta; connections to plain and patterned neighbors; Distant Horizons |
| 6 | Release, together with the tidy keys | `releasing.md`: the expected block and loot counts change to 17,245 |

## Progress (Dec 26, 2026)

Work happens on the branch `plain-variants`, never on `main` (developer, Dec 21). The version there is `1.1.0`, so test builds can't be mistaken for the released 1.0.1 jar. Everything is on GitHub since Dec 26.

**Step 1: done, committed (`236144cb8`).** All 33 tests pass, with and without Create. Six planted bugs, one per run, were all caught by the new tests `patternInsides` and `patternCutGrain`. Not checked: what's drawn on screen (step 5).

**Step 2: done, committed (`8207f3496`).** Never tried in game.
- Code: `variant/ParentBehavior.java` (new) and the same block of methods in the three variant block classes. Waterlogged variants don't burn, like vanilla's.
- Tests: `BehaviorTests.java` (new). `behavesLikeFullBlock` does the same things to a full block and its variants and compares. `behaviorOfAll` asks every variant, and checks that variants of Chipped's blocks still do nothing special.
- **Result in a copy with ten plain blocks added** (magma, soul sand, redstone block, white wool, oak log, hay, bookshelf, crimson stem, red stained glass, amethyst): both tests pass. Eight other tests fail there, because the ten have no generated files, aren't in `released_ids.txt`, and add two logs to a fixed count.
- **Planted bugs, 12 of 12 caught, one per run:** no damage, also for stairs only; bubbles the wrong way; no bubbles after placing, and none when water arrives; no power; waterlogged variants burn; vertical slabs never burn; mobs ignore magma; no chime; no beacon color; patterned magma hurts.
- **The test itself had one mistake,** fixed on Dec 23: Chipped's 13 patterned soul sands set a timer that then does nothing, and the test wanted our variants to do the same.
- On the real blocks both tests pass since step 3.

**Step 3: done, committed (`997dbd5ae`).** `variants.json` got 159 lines, and none was removed or changed. The plain block comes first in its family, also in the creative tab. Which plain shapes exist already is decided in one place, `discovery/PlainShapes.java`; the workbench recipes use it too.

**Step 4: built and tested (Dec 26).**
- **Generated files:** 2,943 new. Only existing lists got longer (tags, names, workbench groups and the like); no existing name, recipe or drop changed.
- **All 35 tests pass,** with and without Create. 17,245 blocks and loot tables. Every workbench group has exactly one plain item per shape. The jar builds.
- **The tests found two things that reading files had missed:** the snow recipe clash, and Quark's glass shards.
- **Planted bugs, 14 of 14 caught,** in two runs (`tools/planted-bugs.mjs`). One was missed at first because another bug in the same run cancelled it out; it moved to the other run.
- The 475 lines in `released_ids.txt` become permanent when 1.1.0 goes live, not before.
- Three names appear twice: Chipped has a patterned obsidian called "Crying Obsidian", like vanilla's block, so their variants share names too. The full blocks do as well; left alone.

**Step 5: tried in game by the developer (Dec 26).** Good: logs, mushrooms, connections, Distant Horizons, magma, drops, snow recipes, hotkey. Two findings:
- **Glass:** the part of a face that a slab covers stayed visible through the glass, for patterned glass too. Fixed (`how-it-works.md`, section 3), and confirmed by `TempGlassCheck` and by the developer in game.
- **Glazed terracotta and concrete stairs** couldn't be turned separately from their pattern. Sneaking while placing now does that, for all 288 (developer, Dec 26, after comparing the cost with a version that reaches only two directions). It adds the stored value `pattern_turn`; see `how-it-works.md`, section 5. Tried in game by the developer the same day: 2x2 designs, click zones, older stairs and Distant Horizons are all fine.

Netherrack and mud stairs look normal too. Not reported on: piglins near gold variants.

**Left for the release (step 6):**
- Measure memory on the server and in the full pack: the 475 blocks and the 69,120 block states of the turnable stairs. Only a client at the title screen was measured (17 MB for the stairs).
- New numbers in `releasing.md` and the README: done on the branch `tidy-keys` (Dec 26).
- Vertical Slabs Everywhere must still register 140.

**Ideas for faster testing, not started** (without testing less, developer, Dec 25):
- Gradle copies all 110,000 generated files again whenever one changes, about 4 minutes. The game could probably read them from `src/generated` directly.
- The planted bugs as a GitHub job that's started by hand. Not on the developer's Unraid server: it runs the live game.

**Practical notes:**
- One test run takes about 3 minutes and 5 GB of memory, and 4 minutes more whenever a generated file changed: Gradle then copies all of them again. It runs beside an open Minecraft, one at a time, with 10 GB free. Never two Gradle builds in the same folder.
- Copy the project with `git clone --local -c core.longpaths=true`. Without that setting some recipe file names are too long and the copy is left empty. Check `git status` in the copy before using it.
- `tools/planted-bugs.mjs` makes such a copy itself and plants the bugs for steps 3 and 4. Step 2's twelve bugs were planted with an older script that isn't in the project; two of them are in the new one.
- After a version change, the next build copies all generated files again and takes a few minutes.
