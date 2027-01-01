# Design: placing slabs, stairs and vertical slabs

Written Dec 20, 2026, after play on the live server with 1.0.0 and a test build of the branch `sneak-placement`. **Status: live in `1.0.1` since Dec 21** (after a code review, the full automatic tests, planted bugs and a rehearsal on a copy of the world; `docs/history.md`). Tried in game by the developer (Dec 20). It replaces an earlier sneak rule (copy the clicked log, bark on sneak) that never left that branch.

The developer's in-game screenshots weren't kept. What they showed is described where it matters, with the block states read from F3 or set with the debug stick.

"From code" means read in another mod's code at the pack's versions, not tried in game.

---

## 1. The problem

A placed variant has up to three things to decide:

1. **Where the shape sits:** slab half, stair direction, vertical slab side.
2. **Which way the pattern runs:** `pattern_axis` for 557 parents, `pattern_facing` for 272.
3. **Bark or wood on cut faces:** `bark`, for the 83 unstripped logs.

A full log has only the second, and the clicked face answers it. 1.0.0 gives variants the same rule: the grain points out of the clicked face. That's right, but the first decision is incomplete for vertical slabs:

| Shape | Floor or ceiling click | Wall click |
|---|---|---|
| Flat slab (vanilla) | Lies flat on the floor | Top or bottom half: **where you click decides** |
| Vertical slab (Quark) | Stands at one edge: **where you click decides** | Always flat against the wall. **Where you click is ignored** |

From code (Quark 4.1-490, `VerticalSlabBlock.getDirectionForPlacement`): a wall click returns the clicked face; only floor and ceiling clicks look at the hit point. So a vertical slab sticking out of a flat wall (a "fin") can only be placed from the floor, the ceiling, or a neighboring block. In game: flat slabs placed against the inner and the outer half of a wall block landed in different places; vertical slabs landed the same either way.

**This affects every vertical slab, not just logs:** all 5,590 of ours, Quark's own and Vertical Slabs Everywhere's. Logs show it most because their grain follows the click. The look missing for the developer (from F3: `type=south, pattern_axis=x, bark=false` against a wall facing west, so a fin with bare wood and its grain out of the wall) is exactly what the 1.0.0 grain rule gives once the click position chooses a fin.

### What went wrong in the first attempt

The sneak rule on the branch tried to solve a placement-position problem with the pattern:
- It **coupled grain and bark** to one key, so sneaking always showed bark, and some looks became unreachable.
- "Left-right as you look" on the floor turned fins the wrong way: placed facing south, F3 showed `type=west, pattern_axis=x`, with end grain on the fin's broad faces.
- Copying the clicked log's grain made the result depend on what you clicked, which felt unpredictable.

## 2. The rules

### Position: zones on walls (vertical slabs only)

The developer's debug-stick examples: around a log in a wall, pieces against the inner half of each neighboring wall block hug the log, pieces against the outer half sit at the far side. Normal clicks keep the 1.0.0 grain (out of the wall) everywhere; flush pieces show end grain.


A wall click is split by where the hit lands, measured horizontally from the middle of the face:

| Hit | Result |
|---|---|
| Left 5 pixels (of 16) | Fin on the left half of the space, open face toward the middle |
| Middle 6 pixels | Flat against the wall, as Quark does today |
| Right 5 pixels | Fin on the right half |

- Only the horizontal position counts; height doesn't.
- Started at 4 pixels (a quarter). The first in-game test (Dec 20) found that a little small, so it's 5 now.
- Floor and ceiling clicks, doubling, water and everything else stay Quark's.
- Flat slabs and stairs keep vanilla's placement.
- Applies to all our vertical slabs, every family, also those without a pattern direction.

### Grain (557 parents with an axis)

| | Normal click | Sneaking |
|---|---|---|
| Vertical slab | Out of the clicked face, as in 1.0.0 | **Lengthwise:** horizontal, along the slab's face |
| Flat slab | Out of the clicked face | Left-right as you look (a flat slab has no length) |
| Stairs | Out of the clicked face | Along the step: horizontal, across the stairs' direction |

- Sneak is a rotation modifier only, as players expect from Create's blocks and others.
- The second half of a double slab keeps the first half's grain and bark (unchanged).
- `pattern_facing` (glazed terracotta, concrete) ignores sneaking: it follows the player, as in 1.0.0. **Since 1.1.0 their stairs do use it** (`pattern_turn`, `how-it-works.md` section 5).

### Bark

**Never set by placing** (decided Dec 20). Bark on a cut face shows a surface that can't exist there. The `bark` property stays (it's saved in worlds and frozen); commands, the debug stick and a possible later tool can set it. No world is affected: sneak-bark only ever existed on the dev branch.

## 3. What can be placed

Per vertical slab state (12 per pattern: 4 sides × 3 grains), from a single flat wall unless noted:

| Grain | How |
|---|---|
| Through the slab (rings on the open face) | Normal click, middle zone (flush) |
| Lengthwise horizontal | Sneak, middle zone (flush, along the wall); any click on an edge zone (fin, out of the wall); sneak on the floor |
| Upright | Normal floor or ceiling click; needs a block below or above |

- **All 12 states can be placed.** Before zones, fins against a flat wall needed a neighbor or the floor.
- **Limits:**
  - **A fin showing end grain** needs a block beside it to click.
  - **An upright piece partway up a wall** needs something to click from below or above. Stacking works: click the top of the slab below. That's Quark's floor rule; test it in game.
  - **Sneaking does nothing on fins:** their lengthwise grain is already the normal result. Accepted after the in-game test (Dec 20). If it turns out to matter, the free option is sneak = upright grain on fins.

Flat slabs: all 6 combinations (bottom or top × 3 grains), from a floor and a wall. Stairs: all 3 grains per direction and half: upright from the floor, front-to-back from a wall you face, along the step with sneak.

The 272 `pattern_facing` parents: every state, as before; zones change only where the slab sits.

## 4. What it can interfere with

| Situation | Effect | Verdict |
|---|---|---|
| **Sneaking to place against a chest, crafting table or Create block** (vanilla needs sneak there) | The grain turns too | Accepted; every sneak modifier has this. Only the 557 axis parents |
| **Sneaking at edges while bridging** with log slabs | Pieces get laid crosswise instead of continuing | Changes 1.0.0 behavior for players who sneak at edges. Judge in game |
| **Doubling:** clicking the open face of a single vertical slab | Still doubles, anywhere on that face | From code: Quark's `canBeReplaced` decides with its own private `getDirectionForPlacement`, which our override doesn't change. Our rule must skip a click that doubles; Quark's placement returns `double` first |
| **Continuing a row:** clicking the thin side of a flush slab | The half nearer the wall continues the row; the rest makes a fin | Better than today (always a fin). Tried in game with 5-pixel zones: kept as it is |
| **Quark's Lock Rotation (K)** | Overrides the side after us, so zones do nothing while locked | Expected |
| **Create deployers** (a fake player clicking) | **Zones are for people only** (fake players and placing without a player keep Quark's result) | Found Dec 20: a stationary deployer clicks the middle and placed flush, but one on a moving contraption fires as it enters a block and so clicks near the edge. Tried in game on a gantry: fins on the side it came from, flush only sometimes at 256 RPM; Quark's placed flush. Vertical Slab Zones (section 9) has the same rule |
| **Schematics, contraptions** | Don't place by clicking | Unaffected |
| **Quark's and Vertical Slabs Everywhere's vertical slabs** | Keep Quark's placement with this mod alone | Was inconsistent: same-shaped blocks placing differently. **Solved Jan 1, 2027** by Vertical Slab Zones (section 9) |
| **`PlacementTests.placeVerticalSlab`** | Clicks with a fake player, so ours must still match Quark's everywhere | Done: people's wall clicks are checked against hand-written results in `verticalSlabZones` and `verticalSlabDoubling` |

## 5. How it's built

- **The zone rule lives in one small class with no reference to our blocks:**
  - Input: the clicked face and the hit point. Output: the side the slab should open toward, or "no change".
  - It doesn't touch Quark's classes, so it can be reused (section 6) and tested on its own.
- **`VariantVerticalSlabBlock.getStateForPlacement`:**
  - calls Quark's placement first, so doubling and water stay Quark's;
  - then, for a wall click by a person that didn't double, replaces the side with the zone rule's answer;
  - then sets the grain.
- **Applying the rule to a block that already has it changes nothing.** So our own call stays, although Vertical Slab Zones now applies the rule to every vertical slab inside Quark (section 9.3).
- **The grain rule stays in `PatternState.place`,** which already serves all three shapes. Sneaking only changes the axis; bark is no longer touched.

**Tests:**
- Expected results are written out by hand:
  - zones at hits of 0, ±0.15, ±0.22, ±0.3 and ±0.45 (the border is ±0.1875);
  - every grain in the tables above;
  - bark never set by placing;
  - doubling at the edges of the open face.
- The normal-click tests from 1.0.0 must pass unchanged.
- Then plant bugs to check that the tests catch them, as before.

## 6. Quark's own vertical slabs

**Done: option B is live since Jan 1, 2027, as the mod Vertical Slab Zones** (section 9). The rest of this section is how it was decided.

Zones only on our blocks leave Quark's vertical slabs, and the 140 from Vertical Slabs Everywhere, placing the old way. Options:

| Option | What | Cost and risk |
|---|---|---|
| A. Accept for now | Ours have zones, theirs don't | Visible inconsistency in mixed builds |
| B. Separate patch mod | A small mod that changes Quark's private `getDirectionForPlacement` (a mixin) to use the same zone rule. Covers Quark's, VSE's and ours | Small. Breaks or does nothing when Quark changes that method: make it check for itself and log, not crash. Changes placement for the whole pack: a pack decision. **Careful:** `canBeReplaced` uses the same method to decide doubling, so the patch must leave clicks on a slab's own open face alone, or doubling near the edges stops working |
| C. The same patch inside this mod | As B, but in our jar | One jar fewer, but this mod then changes other mods' blocks, against "mods that do one specific thing" |
| D. Our own vertical slab system | Replace Quark's vertical slabs and VSE | Very large. Quark's and VSE's blocks already placed in the world belong to those mods: taking them over means aliasing their IDs, and a mistake deletes them. Only worth it if the mod ever has to work without Quark |

**Recommendation (Dec 20):** build A now, written so B can reuse the zone class unchanged. Decide between B and C after zones have been tried in game.

**Decided (Dec 21): B, a separate patch mod.** Zones were tried in game and shipped in 1.0.1, so the rule is known to work.
- **Why B:**
  - One patch covers all vertical slabs in the pack. Quark's own slabs, its copper slabs, Vertical Slabs Everywhere's (a 22-line subclass with no placement code of its own) and ours all use Quark's `VerticalSlabBlock`.
  - The patch registers no blocks, so it's safe for worlds: removing it deletes nothing.
- **Why not C:** a broken patch would then need a release of the mod that holds 16,770 blocks.
- **Why not D:** Quark stays in the pack, because several of its features and blocks are used. While Quark is installed, its own vanilla vertical slabs keep Quark's IDs and Quark's placement, so D can't fix them. Dropping Quark only matters if these mods are ever published.
- **How the patch works:** it replaces only the `getDirectionForPlacement` call inside `getStateForPlacement`, which runs after Quark's doubling check. It doesn't change the private method itself, because `canBeReplaced` uses that method too. That keeps doubling exactly as Quark does it.
- **The patch must:**
  - reuse the zone rule from `WallZones` unchanged;
  - keep Quark's placement for fake players;
  - log a warning and do nothing, instead of crashing, if Quark's method changes.
- **Version risk, checked Dec 21:** `VerticalSlabBlock.java` on Quark's `master` (the 1.21.1 branch) was last changed on Jan 10, 2025, in a porting cleanup. A mixin needs the method to exist, not one exact Quark version. Our own variants already extend this class, so a rewrite in Quark would affect this mod anyway.
- **Our own call in `VariantVerticalSlabBlock`:** stays, also after the patch ships. Applying the rule twice changes nothing (section 5), and the two mods then don't depend on each other (section 9.3).
- **Players need the patch too** (tested Jan 1, 2027): without it they can join, but every fin lies flat for a moment before the server corrects it. Ours don't flicker, because this mod has its own call.
- **Considered and set aside: E, our own generated vertical slabs replacing Vertical Slabs Everywhere.**
  - Our build-time list would need every covered mod pinned as a dependency for the build, and a new release whenever the pack's slab mods change. The developer ruled that out.
  - It would also gain little rendering: connected textures are the main reason for our wrapper model, and most non-Chipped slabs probably don't use them.

Not allowed: asking Quark to change it upstream (no issues or PRs on other people's projects).

## 7. Rejected

| Idea | Why not |
|---|---|
| A wrench to turn placed blocks, as the way to reach some looks | Adds a second step to every build. Still fine later as an optional extra |
| A key that cycles directions | A hidden mode to remember, and it needs a display |
| Copying the clicked log's grain when sneaking | Unpredictable: the same click gave different results on different blocks |
| Bark on sneak | Gamey; shows a surface that can't exist; coupled to rotation |
| "Left-right as you look" for vertical slabs on the floor | Turns fins at your sides the wrong way (section 1) |

## 8. Decided (Dec 20), confirmed by the in-game test

1. **Zone width:** a quarter on each side to start with; widened to 5 pixels of 16 after the first in-game test.
2. **Bridging while sneaking:** crosswise pieces are acceptable.
3. **Zones only on our blocks for now** (option A). Our rule is that the same shape places the same way, so Quark's slabs placing differently is a known gap. Closing it with B was decided on Dec 21 (section 6) and done on Jan 1, 2027.
4. Screenshots aren't kept in the repository.

**In-game test (developer, Dec 20, dev client without Create):** zones, sneak grain, doubling, bridging and Distant Horizons LODs all fine. Edge zones widened from 4 to 5 pixels, then confirmed. Create deployers were tried later the same day (section 4) and led to zones for people only.

## 9. Plan: the Quark patch (option B)

**Status: built and live since Jan 1, 2027, as Vertical Slab Zones 1.0.0** (https://github.com/Joey-Schmoe/vertical-slab-zones). This section is the original plan and isn't updated any more; that project's `CLAUDE.md` is newer and wins where they differ. What the plan left open:
- **Mod ID:** `vertical_slab_zones`. It isn't frozen, because the mod registers nothing.
- **Is the patch active?** Checked once when the first world loads, by asking Quark's own slab where it would go, not with a mixin plugin's `postApply` (9.3).
- **Lock Rotation** runs after the patch and wins while locked (read in code and tried in game).
- **Players without the jar** can join, but see fins flicker. The pack has it on both sides.
- **The in-game list in 9.6** passed completely, Vertical Slabs Everywhere and a moving Create deployer included.

Written Dec 21, 2026, for a new session in its own project directory. That session starts with this section and section 2 ("Position: zones on walls") as its brief.

"From code" again means read in Quark's source (`master`, the 1.21.1 branch, checked Dec 21), not tried in game.

### 9.1 What it is

- A small, separate NeoForge 1.21.1 mod with no blocks, items or data.
- It changes where Quark's vertical slabs go when a person clicks a wall, using the zone rule from section 2.
- Every vertical slab built on Quark's class gets the change:
  - Quark's own, copper included;
  - Vertical Slabs Everywhere's;
  - ours.
- Nothing else about placement changes: floor and ceiling clicks, doubling, water and Lock Rotation stay Quark's.
- It's world-safe: it registers nothing, so adding or removing it never changes a world.

### 9.2 Facts it builds on (from code)

- **Placement:** `VerticalSlabBlock.getStateForPlacement`
  1. returns `double` first if the space already holds this slab;
  2. sets the water;
  3. calls the private `getDirectionForPlacement(context)` and turns the result into `type` with `VerticalSlabType.fromDirection`.
- **`getDirectionForPlacement`:** returns the clicked face for wall clicks. Floor and ceiling clicks use the hit point.
- **`canBeReplaced`:** calls the same private method to decide whether a click on a slab's open face completes it.
  - So the patch must **not** change that method itself. It changes only the call inside `getStateForPlacement`.
- **Subclasses:**
  - `QuarkVerticalSlabBlock` and `WeatheringCopperVerticalSlabBlock` don't override `getStateForPlacement`.
  - Vertical Slabs Everywhere's `VerticalSlabBlock` is a 22-line subclass with no overrides.
  - Ours (`VariantVerticalSlabBlock`) calls Quark's method first, then applies the same zones itself (section 5).
- **Name mappings:** NeoForge 1.21.1 runs with Mojang's names, so no refmap or remapping is needed for the patch. The "missing refmap" warnings from Quark's and Zeta's own mixins (CLAUDE.md section 10) are unrelated.
- **Lock Rotation:** Quark's Lock Rotation (`IRotationLockable`, `LockRotationModule`) adjusts the placed state. Whether that happens before or after `getStateForPlacement` isn't checked; check it in game (9.6).

### 9.3 Design

**The patch** is one mixin on `org.violetmoon.quark.content.building.block.VerticalSlabBlock`:
- **Hook:** MixinExtras `@WrapOperation` on the `INVOKE` of `getDirectionForPlacement` inside `getStateForPlacement`.
  - A mixin is code that changes another mod's class while the game loads. `@WrapOperation` runs our code around one method call, so Quark's call still happens.
  - NeoForge 1.21.1 ships MixinExtras. Verify in the MDK before relying on it.
- **Rule:**
  1. Call Quark's method as usual.
  2. If the placing entity is a person (`context.getPlayer()` is not null and not a NeoForge `FakePlayer`), ask the zone rule with the clicked face and the click position minus the center of the target space.
  3. Use its answer if it gives one; otherwise keep Quark's.

  These are exactly the steps in `VariantVerticalSlabBlock.getStateForPlacement` and `aimedByPerson` in this repo, which `PlacementTests` already checks.
- **Zone rule:** a copy of `WallZones.java` (45 lines, no dependencies besides Minecraft).
  - It's a copy, not a dependency on this mod, so the patch works without Chipped Variants.
  - Both copies say in a comment that the other exists. **Changing the zone width means changing both**, and the patch's test pins the same numbers (9.5), so a difference shows up.

**If Quark changes:**
- The patch must log one clear warning and leave placement alone, never crash the game.
- Suggested way: `require = 0` on the injector, plus a check at startup that the wrap really landed, e.g. through a mixin config plugin's `postApply`, or a flag the wrapper sets that a game test checks.
- The session picks the mechanism and proves both paths: the normal one, and one where the target is missing on purpose.

**What it doesn't do:**
- no config (the zones aren't optional per player);
- no networking;
- no keybinds;
- no change to sneaking, grain or flat slabs.

**Chipped Variants keeps its own call** (a change from section 5, which said it could be removed later):
- Running the rule twice gives the same answer, so keeping it costs nothing.
- It means Chipped Variants never needs the patch, and the patch never needs Chipped Variants.

### 9.4 Project setup

**Directory:** its own folder next to this one (not inside it), with its own git repo and `CLAUDE.md`.

**Base:** the NeoForge MDK for 1.21.1, with the same `neo_version` as this repo's `gradle.properties` (`21.1.265`). That's the pack's version; a newer one stops the mod from loading (CLAUDE.md section 10).

**Dependencies:**
- Quark and Zeta with the same Modrinth version IDs as this repo (`quark_version`, `zeta_version`), for compiling and dev runs only. They come out of the jar.
- In `neoforge.mods.toml`, Quark is `required` with a range that starts at the pack's version and has no upper bound. The patch checks itself (9.3), so it doesn't need pinning.
- Zeta isn't referenced by the patch's code.
- `side = "BOTH"`.

**Undecided; the developer chooses at the start of the session:**
- **Mod ID:** `[a-z][a-z0-9_]{1,63}`, no hyphens, frozen once released. Suggestions: `quark_slab_zones`, `vertical_slab_zones`.
- **Display name and GitHub repo name:** public MIT repo, like this one.
- **Players:** whether players must have the jar. Placement also runs on the player's own game as a prediction, so without the patch they'd probably see Quark's result for a moment before the server corrects it. Not tested; 9.6 checks it.
- **NeoForge handshake:** whether NeoForge lets a player without the patch join a server that has it. Not tested; 9.6 checks it. The pack can install it on both sides either way.

**The new `CLAUDE.md`** carries over from this one:
- section 9 (working agreement);
- section 2 (publishing rules: GitHub releases only, nothing on CurseForge or Modrinth, no PRs or issues on Quark);
- the testing rules from section 10 ("Tests");
- a short "why this exists" pointing to this file.

### 9.5 Automatic tests (game tests, as in this repo)

Expected results are written by hand, never taken from the patch's own code.

1. **`zonesOnQuarkSlab`:** the same grid as `PlacementTests.verticalSlabZones` (4 faces, sideways 0, ±0.15, ±0.22, ±0.3 and ±0.45, 3 heights, 4 yaws, sneaking, water), with `quark:oak_vertical_slab`.
   - a person gets fins beyond ±0.1875;
   - a `FakePlayer` always gets Quark's flush result.
2. **`zonesOnSubclass`:** the same for `quark:cut_copper_vertical_slab` (`WeatheringCopperVerticalSlabBlock`), which shows that subclasses inherit the patch. Vertical Slabs Everywhere isn't in the dev setup (it needs Moonlight); its class has no overrides, so this test covers it. Confirm in game (9.6).
3. **`doublingUnchanged`:** as `verticalSlabDoubling`. Clicking a single slab's open face anywhere, also within 0.45 of its edges, completes it, for a person and a fake player.
4. **`floorAndCeilingUnchanged`:** floor and ceiling clicks at several hit points give Quark's own result (expected values from section 1's description of Quark's rule, written out by hand).
5. **`patchIsActive`:** fails if the startup check from 9.3 reports that the wrap didn't land, so a Quark update that silently disables the patch fails the build instead of shipping.

**Planted bugs, one per run**, each test must fail on at least one:
- zone width 4/16 instead of 3/16;
- fake players not excluded;
- the private method patched instead of the call, which must break `doublingUnchanged`;
- the wrap removed.

Run `./gradlew build` and `./gradlew runGameTestServer` for every step.

### 9.6 Steps for the session

Each step is one commit, shown as a diff and approved first (CLAUDE.md section 9).

1. **Setup:** MDK, mod ID, dependencies, `CLAUDE.md`, README (personal, unsupported, not affiliated with Quark; credits). Check that `./gradlew build` runs and the dev client starts with Quark.
2. **Zone rule:** the `WallZones` copy and its unit-level test.
3. **Mixin:** the wrap, the person check and the "is it active" check. Tests 1–5. Planted bugs.
4. **In game, dev client (developer):**
   - Quark oak vertical slab: left, middle and right zones on all four wall faces;
   - doubling near the edges of an open face;
   - floor and ceiling;
   - Lock Rotation (K) still wins while locked;
   - copper slabs still weather and wax;
   - one Chipped Variants vertical slab next to a Quark one: identical results;
   - if `-Pcreate` is available, a deployer on a gantry places Quark's way.
5. **Players without the jar:** a dev server with the patch and a client without it. Can the client join? Does placement look right after the server corrects it? This decides how the pack installs it.
6. **Vertical Slabs Everywhere:** it stays in the pack, reluctantly (developer, Dec 23): it fills a gap that this mod can't fill, but has issues of its own. Try one of its slabs in game.
7. **Release:** adapt `docs/releasing.md` from this repo. The patch has no blocks, so the world-copy step only confirms that the server starts and the log shows the patch as active.
   - Version `1.0.0`.
   - The GitHub release and the pack change follow the same pattern. The developer makes the pack change.

### 9.7 Size and risks

**Size:** small. About 150 lines of code including the zone copy, plus the tests. One session for steps 1–3, then the in-game checks.

**Risks:**
- **Quark rewrites `getStateForPlacement` or renames `getDirectionForPlacement`.** The patch then turns itself off with a warning and test 5 fails. Fixing it means updating the injection point. Chipped Variants is affected by such a rewrite anyway (it extends the class).
- **Another mod also changes this method.** Unlikely, but if one does, the two changes can clash; the "is it active" check and the log show it.
- **The two zone copies drift apart.** Guarded by both test suites pinning the same numbers, and by the comment in both files.
