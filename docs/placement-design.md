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
- `pattern_facing` (glazed terracotta, concrete) ignores sneaking: it follows the player, as in 1.0.0.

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
| **Create deployers** (a fake player clicking) | **Zones are for people only** (fake players and placing without a player keep Quark's result) | Found Dec 20: a stationary deployer clicks the middle and placed flush, but one on a moving contraption fires as it enters a block and so clicks near the edge. Tried in game on a gantry: fins on the side it came from, flush only sometimes at 256 RPM; Quark's placed flush. Any later Quark patch (section 6) needs the same rule |
| **Schematics, contraptions** | Don't place by clicking | Unaffected |
| **Quark's and Vertical Slabs Everywhere's vertical slabs** | Keep Quark's placement | **Inconsistent:** same-shaped blocks placing differently. Section 6 |
| **`PlacementTests.placeVerticalSlab`** | Clicks with a fake player, so ours must still match Quark's everywhere | Done: people's wall clicks are checked against hand-written results in `verticalSlabZones` and `verticalSlabDoubling` |

## 5. How it's built

- **The zone rule lives in one small class with no reference to our blocks:**
  - Input: the clicked face and the hit point. Output: the side the slab should open toward, or "no change".
  - It doesn't touch Quark's classes, so it can be reused (section 6) and tested on its own.
- **`VariantVerticalSlabBlock.getStateForPlacement`:**
  - calls Quark's placement first, so doubling and water stay Quark's;
  - then, for a wall click by a person that didn't double, replaces the side with the zone rule's answer;
  - then sets the grain.
- **Applying the rule to a block that already has it changes nothing.** So if a later fix applies it to every vertical slab inside Quark, our own call can stay until that fix has been tried, and then be removed.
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

Zones only on our blocks leave Quark's vertical slabs, and the 140 from Vertical Slabs Everywhere, placing the old way. Options:

| Option | What | Cost and risk |
|---|---|---|
| A. Accept for now | Ours have zones, theirs don't | Visible inconsistency in mixed builds |
| B. Separate patch mod | A small mod that changes Quark's private `getDirectionForPlacement` (a mixin) to use the same zone rule. Covers Quark's, VSE's and ours | Small. Breaks or does nothing when Quark changes that method: make it check for itself and log, not crash. Changes placement for the whole pack: a pack decision. **Careful:** `canBeReplaced` uses the same method to decide doubling, so the patch must leave clicks on a slab's own open face alone, or doubling near the edges stops working |
| C. The same patch inside this mod | As B, but in our jar | One jar fewer, but this mod then changes other mods' blocks, against "mods that do one specific thing" |
| D. Our own vertical slab system | Replace Quark's vertical slabs and VSE | Very large. Quark's and VSE's blocks already placed in the world belong to those mods: taking them over means aliasing their IDs, and a mistake deletes them. Only worth it if the mod ever has to work without Quark |

**Recommendation:** build A now, written so B can reuse the zone class unchanged. Decide between B and C after zones have been tried in game, so the pack only gets a Quark patch for a rule that's known to work. B over C, because only the patch then depends on Quark's private method, and removing it is easy if Quark changes. D only if we drop Quark entirely; it's the "own vertical slab" idea already in CLAUDE.md's "Later" list.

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
3. **Zones only on our blocks for now** (option A). Our rule is that the same shape places the same way, so Quark's slabs placing differently is a known gap until B, C or D.
4. Screenshots aren't kept in the repository.

**In-game test (developer, Dec 20, dev client without Create):** zones, sneak grain, doubling, bridging and Distant Horizons LODs all fine. Edge zones widened from 4 to 5 pixels, then confirmed. Create deployers were tried later the same day (section 4) and led to zones for people only.
