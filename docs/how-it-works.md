# How the mod works, and why

The design as built, with the reasons that aren't obvious from the code. Merged on Dec 19, 2026 from the design notes of Phases 2 and 3, the direction design and the version 1 research. The originals, with rejected ideas and estimates, are in git: `git show af46c74b1:docs/phase2-design.md` (also `phase3-design.md`, `rotation-design.md`, `version1-notes.md`, `memory-results.md`).

"From code" means read in another mod's code at the pack's versions, not tried in game.

---

## 1. Drawing: the wrapper model (`client/model/`)

Each variant has one small model file that names its parent block and no textures. `VariantBakedModel` asks the parent's real model for its faces and cuts them to the variant's shape. That's why connected textures work, and why Distant Horizons (DH) always gets real faces.

**Which state goes into which call to the parent's model:**

| Call | State | Why |
|---|---|---|
| `getModelData` | the **variant's** | Athena asks this state for its appearance. With the parent's state our connection rule never runs, and Athena deletes faces that should stay |
| `getQuads`, `getRenderTypes` | the **parent's**, turned to match the variant's direction | Chipped registers render types for the parent only |

- **Shapes are sets of eighth-blocks** (`Octants`). A face between two filled eighths is skipped. A face on the block's edge can be hidden by a neighbor. A face inside the block (a slab's top) is moved inward and is never hidden. One code path covers every shape.
- **Cutting faces** (`QuadClipper`) is our own math. Create's version rounds the texture scale, which is wrong for faces that show part of a texture.
- **Caches are kept per shape object, never per block state.** There are about 680,000 states but only a few dozen shapes. Chunk-building threads and DH's threads share them.
- **Look up the parent's model on every use.** Asked too early, it can be the "missing" model.
- **Items** use the parent's *item* model: without world data, Athena puts a pillar's side texture on its top.
- **Without world data,** Athena's giant, pillar and limited-pillar models return all six sides for any requested side, so the wrapper filters by direction.
- **DH 3.3.3** swaps slabs to `type=double` and asks for faces with no level and no render type, so the wrapper must then return every layer. Vertical slabs and stairs aren't swapped; DH takes the first texture it finds.

## 2. Connected textures (`variant/Appearance.java`)

Athena asks both blocks what they look like, through NeoForge's `getAppearance`. If a block and the neighbor *in front of* a face look the same, Athena doesn't draw that face. If a neighbor *beside* the face looks the same, the textures connect.

Always answering "I look like my parent" would delete visible faces, such as those between two stacked bottom slabs. So:

- **Neighbor in front of the face:** answer "the parent" only if our shape fills that whole side, otherwise air.
- **Neighbor beside the face:** answer "the parent" only if both faces lie at the same depth and both shapes reach the edge they share, otherwise air.
- **Parents with an `axis`** always answer "the parent" for the face in front, because Athena reads the pillar's axis from that answer.
- The answer carries the variant's stored direction, so differently turned pillars don't connect, like full blocks.

**Why air, and not our own block:** two slabs of the same kind would both answer "myself", match, and lose visible faces. Athena never matches air. **Scanned Dec 19** (277 jars, nested ones included): besides Athena, only AE2's glass and facades and Create's connected textures ask for it, and from their code air only means "don't connect" to them. If a mod misbehaves next to our variants, still suspect this first.

**Accepted limits:**
- A full block's side connects along its whole edge to a slab that covers only half of it.
- A stair's inner step face reuses the outer face's connections.
- Where two shapes share an edge but touch different halves of it (a top slab beside a bottom slab, a west-facing on an east-facing vertical slab), the border line is missing.

## 3. Glass (`variant/FaceHiding.java`)

`skipRendering` hides our face, and NeoForge's `hidesNeighborFace` hides the face of the full block beside us. The game can only hide a face completely or not at all, so a face that is covered **in part** needs more (since 1.1.0; until then the covered part stayed visible through the glass):

- **Our own face:** the model cuts the covered quarters away. It looks at the neighbors in `getModelData` (`VariantBakedModel.lookAround`).
- **A full block's face:** we can't change that block's model. The game hides the whole face, and **our** model draws the uncovered part, with the full block's own model and connections.
- **Except blue ice:** it's solid, and the game doesn't hide solid blocks' faces this way (`supportsExternalFaceHiding`). It draws them itself, so we must not, or they'd be drawn twice.
- Something that draws the full block but not our model's part of its face would show a hole there.

The rule asks whether the parent hides faces between two of itself, not whether it is glass. Chipped's ice doesn't, so its variants don't either.

## 4. Vertical slabs

`VariantVerticalSlabBlock` extends Quark's `VerticalSlabBlock` and inherits placing, doubling, turning and water.

- **One planned difference from Quark:** a wall click by a person on the left or right 5 pixels of the face makes a fin on that side (`variant/WallZones.java`). Quark ignores where a wall is clicked. Fake players (Create's deployers) and placing without a player keep Quark's result: a moving deployer clicks near a block's edge by accident. Quark's own vertical slabs get the same zones from our separate mod Vertical Slab Zones, which has a copy of `WallZones.java`: change both together.

- **Quark's `type` is the side the open face looks toward:** `type=north` fills the *south* half.
- Quark's walls and panes connect to ours through the tag `quark:vertical_slab` (singular). Like Quark's own, ours aren't in `minecraft:slabs`.
- Quark sets furnace fuel only for its own blocks, so `VariantFuelProvider` writes NeoForge's fuel file, item by item. Giving the value to Quark's tag would also make crimson and warped slabs burn.
- **Why our IDs contain the parent's mod ID:** Vertical Slabs Everywhere compares names without the mod ID. A generic `polished_andesite_vertical_slab` of ours would stop it from making another mod's.

## 5. Pattern direction and bark (`variant/PatternState.java`)

Principle (developer, Dec 19): variants behave like their full block wherever possible.

| Parent has | Slab, vertical slab | Stairs |
|---|---|---|
| `axis` (557 parents) | `pattern_axis`: the clicked face, like a log | `pattern_axis` |
| `facing` (288 parents: 192 glazed terracotta, 96 concrete) | `pattern_facing`: toward the player | `pattern_turn` (since 1.1.0): quarter turns to the right, seen from above, away from the normal direction. Normal (0) is opposite to the stairs' own `facing`, which is what the full block would show |
| A cut log or stem (83 parents) | also `bark` | also `bark` |

**Placing while sneaking** (only parents with an `axis`; `PatternState.place`) turns the grain lengthwise: along a vertical slab's open face, along a stair's step, and left to right as the player sees it on a flat slab. Nothing else changes. Placing never sets `bark`. Design, reasons and limits: `docs/placement-design.md`.

**Placing glazed terracotta and concrete stairs while sneaking** turns the pattern by where you click: near the left or right edge (5 pixels, like the vertical slabs' zones) it looks to that side, in the middle away from the player. With a normal click, which makes it look toward the player, that's all four directions. Slabs don't need it, because their shape doesn't depend on where the player looks.

- **`pattern_turn` counts from the stairs, and isn't a direction,** because stairs placed with 1.0.x stored nothing. They load as 0 and look as before. A direction would have turned most of them north.
- **Cost, measured Dec 26:** 69,120 more block states, 17 MB on a client at the title screen with FerriteCore, no measurable startup time. Not measured on a server or in the full pack.

- **Never call them `axis` and `facing`.** From Create's code, a contraption checks vanilla's `axis` before it flips slabs, so a log slab turned upside down would stay a bottom slab.
- **Which 83:** the 10 unstripped log and stem families, without names starting with `bundled_`, `firewood_` or `mixed_`.
- Minecraft builds the list of states inside the base constructor, before our fields exist. The parent is therefore passed through a temporary variable set just before it.
- Defaults are set by hand (upright, north, `bark=false`). Minecraft's own pick would be a lying log that shows bark.
- The second half of a double slab keeps the first half's direction.

**Cut faces** (`client/model/Insides.java`): cuts along the grain of those logs show vanilla's stripped log, and all cuts of mushroom blocks show vanilla's mushroom block without skin. Cuts across the grain keep the rings. `bark=true` shows bark instead; only commands and the debug stick set it. Other families keep their outer texture: vanilla has no inside for melons and pumpkins, and a bundle of sticks looks right as it is.

## 6. What variants don't take over from their parent

- They don't fall, soak up water, spread with bone meal, make bubble columns or turn into carved pumpkins. Soul sand variants don't let you sink in.
- **Since 1.1.0:** variants pass some actions on to their parent: damage, bubble columns, redstone power, catching fire, beacon color, amethyst's chime (`variant/ParentBehavior.java`). Chipped's own blocks do almost none of this, so only plain variants change. The rule and its limits: `plain-variants-design.md`, "Special behavior".
- Partial shapes don't suffocate, block the view, conduct redstone or let mobs spawn where stone's shapes don't.
- They do take over mining speed, fall damage (hay), Soul Speed and the tags in `VariantBlockTagsProvider`. The tags left out on purpose, with reasons, are `NOT_SHARED` in `VariantDataTests`.

## 7. Create

- **Schematics:** Create counts 2 items only for vanilla's double slabs. A double vertical slab would cost 1 and drop 2, so `compat/CreateCompat` registers our own rule. Quark's own vertical slabs still cost 1.
- **Contraptions:** slabs and stairs flip on half turns around a horizontal axis. On quarter turns, slabs and vertical slabs stay as they were, and patterns can end up pointing differently from the full block. Vertical slabs can end up on the wrong side, as Quark's do. **Decided Dec 19: no rules of our own,** so our blocks turn like the others on the same contraption.
- **Ships (Sable):** stone-like slabs weigh 0.5 and wooden ones 0.25, doubled for double slabs. Wool has its own file, `physics_block_properties/wool.json`.

## 8. Testing what's drawn

No committed test covers drawing. `docs/drawing-checks/` has two checks from Dec 19, and `TempGlassCheck` from Dec 26: every pair of shapes of all 216 glass and ice parents, looking for faces between them that are missing, doubled or should be hidden. To run one, copy it to `client/model/` without `.txt`, start `./gradlew runClient -PtestDir=../build/check` (it closes by itself after about 90 seconds), look for `DIRCHECK`, `INCHECK` or `GLASSCHECK` in the output, and delete the copy. Do this after any change in `client/model/` or `Appearance`, and then look in game.

## 9. The keys (`client/Hotkeys.java`)

V opens Chipped's workbench (`workbench/WorkbenchNetwork`). Shift+V and Alt+V turn stacks into their plain form (`tidy/`; since 1.1.0). Design, limits and decisions for those two: `docs/tidy-design.md`.

- **The client only says which key was pressed and where.** The server checks that this menu is still open and does the rest.
- **The plain form is looked up in the loaded `chipped:workbench` recipes** at every key press, without a list or cache of our own. So the keys do nothing that the workbench doesn't allow, and stay right after `/reload`.
- **A key with a modifier goes first.** In screens, NeoForge also counts plain V as pressed while Shift or Alt is held.
- **Only chests, barrels, ender chests and shulker boxes are converted in place** (`TidyNetwork.isChest`: exactly two vanilla menu classes). Other containers can have their own slot rules, so a stack there is first moved to the inventory with a normal shift-click.
- **The stack selected in Chipped's workbench is left alone.** Otherwise its screen would go on showing the old item and patterns.
- **Creative mode:** with an item tab open, the client ignores normal updates for the main inventory, so the server sends those slots directly.
