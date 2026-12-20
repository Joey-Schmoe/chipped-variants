# Version 1: research and build plan

Written Dec 19, 2026, while the developer was away. **Status: everything here is built except the chisel, which is paused.** It adds to `rotation-design.md` (direction, inner wood) and `swapper-design.md` (the chisel), and says where they need to change.

"From code" means read in the mod's or the game's own code at the pack's versions, not tried in game.

---

## 0. Where we are (end of the session of Dec 19, 2026)

- Branch `version-1-features`, pushed. GitHub's three checks passed on commit `51fc769e4`. Built, tested and committed: the new parents, direction, inner wood, map color, schematic cost. 27 automatic tests.
- **The review in section 9 is done** (results: CLAUDE.md section 10). **The chisel is paused and not part of version 1** (Dec 19, CLAUDE.md section 10). Phase 5 has started; its results are in CLAUDE.md section 10.

## 1. Decisions for the developer

| # | Question | Recommendation |
|---|---|---|
| 1 | Name of the stored direction (section 2) | Names of our own, `pattern_axis` and `pattern_facing`, instead of vanilla's `axis` and `facing`. **Decided: yes** |
| 2 | Create's schematics charge 1 item for a double vertical slab, which then drops 2 (section 3) | Fix it for our blocks, with an optional link to Create. Quark's own slabs keep the problem. **Decided: yes** |
| 3 | Maps could show a lying log in its bark color, like the full block | Yes. It costs nothing extra. **Decided: yes** |

## 2. The direction property must not be called `axis`

**Found (from code, Create 6.0.10, `StructureTransform.apply`).** When a contraption turns around a horizontal axis, Create checks these in order and stops at the first match:

1. stairs: turned by Create's own rule;
2. blocks with vanilla's `facing` (6 directions);
3. blocks with vanilla's `axis`: only the axis is turned;
4. only for half turns: `rotate(180)`, then vanilla slabs flip between top and bottom. A block with vanilla's horizontal `facing` is skipped here if it points along the turning axis.

Today our slabs reach rule 4 and flip correctly. With vanilla's `axis` they would stop at rule 3, so **a log slab turned upside down would stay a bottom slab**. With vanilla's horizontal `facing`, some concrete slabs would not flip either.

**Solution:** Minecraft treats two properties as the same only if type, name and values match. A property with its own name isn't recognized by Create, and the slab flips as now.

- Athena doesn't care: it reads the axis from the *parent's* state that `getAppearance()` returns.
- A half turn never changes a pillar's axis, so nothing is lost there.
- Turning around the vertical axis uses our own `rotate()`, which turns the direction.
- The chisel can't simply "copy every shared property" between a full block and a variant, but it never has to: swaps stay within one shape. A plain vanilla slab has no direction, and is covered by the "remember" rule.
- **Property names are saved in the world.** Freeze them with the IDs at the first release.

**Limits that stay, also for vanilla and Quark blocks:** a quarter turn around a horizontal axis leaves slabs lying, and vertical slabs on a half turn around a horizontal axis can end up on the wrong side. Create has an API (`MovedBlockTransformerRegistries`) that could fix both for our blocks. **Decided Dec 19: don't use it.** Our blocks should turn like vanilla's, not differently from the other slabs on the same contraption.

**What follows for patterns (from code):** they can end up pointing differently from the full Chipped block. Log variants don't turn with their full log on a quarter turn around a horizontal axis (seen in game). On a half turn, a `pattern_facing` along the turning axis is reversed on slabs and vertical slabs, while Create leaves the full block alone.

## 3. Create's schematics and double vertical slabs

**Found (from code, `ItemRequirement.defaultOf`):** Create asks for 2 items only if the block has *vanilla's* slab type and it's double. Quark's vertical slab has a `type` property of its own, so a double one costs 1 item. Broken, it drops 2. With a schematic cannon this makes slabs out of nothing.

- It affects Quark's own vertical slabs too, and probably those of Vertical Slabs Everywhere. Our mod doesn't cause it, but adds 5,590 more blocks to it.
- **Fix for ours:** register a rule in Create's `SchematicRequirementRegistries.BLOCKS`. It needs Create as a compile-only dependency, in one class that is loaded only if Create is installed.
- **Built** in `compat/CreateCompat`. The developer saw a cost of 1 in game before the fix. The test `schematicCost` compares the cost with the drops for every variant.

## 4. Step 2: direction and bark/wood (common code)

**Built as described here**, in `variant/PatternState.java`, with tests in `PatternTests.java`.

Suggested: one class, `variant/PatternState`, that all three block classes use. It knows which properties a parent needs, and turns a variant's state into the parent's state.

| Parent has | Slab, vertical slab | Stairs |
|---|---|---|
| `axis` (557: 549 + 8 hay) | `pattern_axis` | `pattern_axis` |
| `facing` (272: 96 concrete + 176 glazed terracotta) | `pattern_facing` | nothing: opposite of the stairs' own `facing` |
| cut log (83) | also `bark` | also `bark` |

- **Adding the property:** Minecraft calls `createBlockStateDefinition` inside the base constructor, before our fields exist. Set a `ThreadLocal` with the parent while the constructor's arguments are worked out: `super(PatternState.begin(parent, properties))`. Clear it after the constructor.
- **Defaults by hand:** upright, north, `bark=false`. Minecraft's own first values are x and *true*.
- **Map color and light:** today frozen to the parent's default in `VariantRegistry.create`. They can now ask the parent's state that matches ours. Minecraft runs these functions while the block is still being built, so capture the parent in the function and don't use the block's own field.
- **Placing:** call `super.getStateForPlacement`, then add the direction. If the clicked position already holds this block, it's the second half: leave the direction alone. Vanilla's and Quark's code both keep the existing state there (checked).
- **Rotate and mirror:** Quark's and vanilla's stairs versions start from the given state, so call `super` and then turn ours. Vanilla's slab has none, so override it. A quarter turn swaps x and z; mirroring leaves an axis alone; `facing` follows `rotation.rotate` and `mirror.mirror`.
- **`Appearance.of`:** use the matching parent state instead of the default one. Nothing else changes: the rules look at shapes.
- **`FaceHiding`:** no change. Glass is a separate class from all parents with a direction.
- **Which 83 logs have bark:** the 10 unstripped log and stem families, without names starting with `bundled_`, `firewood_` or `mixed_`. Server and client both need this, so the rule belongs in common code. A test should check for exactly 83.

**Tests**
- `PlacementTests.ours()` takes the first variant, an acacia log. Pick a plain parent there, or it can't be compared with stone.
- `VariantDataTests.properties` expects the parent's default map color in every state; it needs the matching direction.
- New: place each kind of parent and its variants with every face and view direction, and compare with what the *full block* gets. Rotate and mirror against the full block. Doubling keeps the direction. A saved state without the new properties loads with the defaults. Total number of states as expected.
- New: our slabs must not have vanilla's `axis` or `facing` (section 2).
- Plant a bug for each new test, in a copy of the project. Copying without `src/generated` is much faster, and fine for tests that don't need data.

## 5. Steps 3 and 4: drawing (client)

- **Direction:** in `VariantBakedModel`, replace the fixed `parentState` by one worked out from the state being drawn, in `parentModel`, `getQuads`, `getRenderTypes`, `getModelData` and `useAmbientOcclusion`. Items and particles keep the default. The caches hold only shapes and don't change.
- **What's behind it** (counted from Chipped's files): 302 of the 557 `axis` parents have ordinary models with three directions. The other 255 are the 248 Athena pillars and 7 that look the same in every direction. All 272 `facing` parents have simple one-texture models.
- **Athena pillars:** Athena compares our answer with the neighbor's, including the axis, so differently turned pillars don't connect, like full blocks.
- **Inner wood:** for cut faces along the grain, ask the model of `minecraft:stripped_<log>` with the same axis, without model data. All 10 stripped blocks exist. Cuts across the grain keep the parent's rings.
- **Mushroom flesh:** the same trick with vanilla's mushroom block and all six sides set to false. Its model has one piece per side, each listed under its own side, so it fits how we ask for faces (checked in its files). It returns nothing without a block state, so always pass the mushroom block's own state, for items too.
- **Check:** the temporary title-screen class from Phase 2 (CLAUDE.md, "How it was checked"), for all 248 pillars in three directions, then in game, including Distant Horizons.

## 6. In-game test of Create, schematics and ships

**Results (developer, Dec 19, full pack):**

- **Contraption on a bearing with a horizontal axis.** Between two positions half a turn apart, slabs flipped between top and bottom, stairs turned upside down and vertical slabs changed sides. The vanilla slab and Quark's vertical slab did the same.
- **Create applies only the turn since the last stop.** Two quarter turns therefore don't add up to a half turn: in one 180° position nothing had flipped. It wasn't recorded whether the arm stopped on the way.
- **Schematic:** a double vertical slab cost 1 item. Fixed since (section 3).
- **Aeronautics ship:** no problems, see CLAUDE.md. Weights weren't compared.

What was expected, from code:

| Test | Expected |
|---|---|
| Contraption turning around the vertical axis | Everything turns with it |
| Half turn around a horizontal axis | Slabs flip, stairs flip, vertical slabs may end up on the wrong side (Quark's do too) |
| Quarter turn around a horizontal axis | Slabs and vertical slabs stay as they were |
| Schematic with a double vertical slab | Costs 1 item, drops 2 (section 3) |
| Weight on a ship | Slab, stairs and vertical slab weigh the same |

- **Correction:** I said vertical slabs probably weigh more than lying ones. That's wrong; I had read only part of Sable's list. It also has Quark's vertical slab tags, which ours are in.
- Sable counts stone-like slabs as 0.5 and wooden ones as 0.25, doubled for double slabs, and all shapes as half volume. Full blocks of vanilla stone count as 2 and most others as 1, so stone slabs are light for their size. That's the same for most vanilla slabs.

## 7. Chipped Chisel: additions to the design

- **Pattern lookup:** Chipped's `ChippedRecipe.ingredients()` is public, one ingredient per group. Our own test already reads it. There are now 192 groups per shape, and 5,590 parents.
- **Preview, a trap:** vanilla keeps no copy of the real block when a mod changes the client's world. If the server changes a previewed block, the client can't tell afterwards what was real. So on leaving a preview, the client puts back what it remembers, and **on closing, the server sends the real state of every selected block again**. That repairs any mistake.
- Vanilla's own prediction system isn't suited: it ends as soon as the server confirms any later action.
- **Distant Horizons might save a previewed pattern in its LODs** on a multiplayer client. Test: preview, close, and look from far away.
- **Swapping full blocks can trigger them:** sand and gravel check whether they should fall, and sponge soaks up nearby water and turns into vanilla's wet sponge. NeoForge's own item placement first records the change, then asks protection mods, then finishes it. Following that route lets us skip those reactions. Test with floating sand, and sponge beside water.
- **Flags:** "tell clients" plus "don't update neighbor shapes" keeps torches in place.
- **Permission per block:** `level.mayInteract`, `player.mayUseItemAt`, and NeoForge's place event.
- **Reach on ships:** Sable changes `Player.canInteractWithBlock`, so use that method and not a distance calculation of our own.
- **Outline on ships, open question:** ship blocks are stored far away from where they're drawn, so an outline drawn at the block's position would be in the wrong place. Look at how Sable moves the normal block outline before step 6.

## 8. Order of work

1. Developer: the decisions in section 1, and the test in section 6 when there's time.
2. Step 2, common code with tests. One commit.
3. Step 3, drawing the direction. One commit, after a look in game.
4. Step 4, inner wood and mushroom flesh. One commit, after a look in game.
5. The optional link to Create (decision 2). Done.
6. ~~The chisel~~ Paused, not part of version 1.
7. Measure memory, then Phase 5. Done, in progress.

## 9. Review before the chisel

Decided Dec 19. The developer can't judge the code and relies on the report, so report problems plainly, and say what wasn't checked.

**Size:** about 3,100 lines in `src/main`, of which about 1,900 run in the game; the rest generates files. 1,600 lines of tests. No mixins.

**Known gaps. Start with these:**
1. Done: `released_ids.txt` protects the block IDs and the names `pattern_axis`, `pattern_facing` and `bark`.
2. No committed test covers drawing. The two checks used on Dec 19 are kept in `docs/drawing-checks/`. To run one, copy it to `client/model/` without `.txt`, start `./gradlew runClient -PtestDir=../build/check`, look for `DIRCHECK` or `INCHECK` in the output, and delete the copy. Turn them into something permanent.
3. Memory: the full pack's +620 MB is still only partly explained. Phase 5 measured the server with and without our mod, and the client only with it (CLAUDE.md section 10).
4. Ran on a dedicated server with a real client (Dec 19): all 16,770 blocks arrived right and survived a restart. Also ran on a copy of the server world, with 66 sample blocks (Phase 5).
5. `docs/` and CLAUDE.md together have about 1,400 lines, with outdated parts. CLAUDE.md is read in every session.

**How:**
- Report first, change nothing. For each finding: what a player would notice, how likely it is, and the evidence (a failing test or a reproduction).
- Fix only proven problems, one per commit. No restructuring for style.
- Look in this order: lost or copied items (hotkey, drops, recipes, schematics), lost blocks (IDs, saved states), crashes on the server or at startup, client crashes and drawing, then the rest.
- Question the tests too: the same author wrote the code and the tests, and on Dec 19 three bark checks turned out to check nothing.
- Stop after one session. The chisel gets a review of its own, since it's the first feature that changes blocks in the world.
