# Design: pattern direction, inner wood, and new block families

Written Dec 19, 2026. **Status: built and passed in game (Dec 19). The button for bark or wood comes with the chisel. More detail: `version1-notes.md`.** Part of version 1. The Chipped Chisel (`docs/swapper-design.md`) is paused and not part of version 1, so until then only commands can set bark. What to judge in game is in section 7.

**Principle (developer, Dec 19):** variants behave like their full block wherever possible, so using them stays intuitive.

---

## 1. The problem

Some Chipped blocks store a direction. Our variants don't, so they always show the parent's default one: `parent.defaultBlockState()` in `VariantBakedModel` and `Appearance`.

| Parents | Patterns | Property | Full block's rule when placed |
|---|---|---|---|
| Logs, stems, bone block, pillars | 549 | `axis` (x, y, z) | The clicked face |
| Concrete: bolted, hazard, railed, reinforced, rusted, warning | 96 | `facing` (4 horizontal) | Opposite of the player's direction |
| Glazed terracotta (new) | 176 | `facing` (4 horizontal) | Opposite of the player's direction |

- Checked in Chipped's `DirectionBlock.getStateForPlacement`: `getHorizontalDirection().getOpposite()`. Vanilla's glazed terracotta does the same.
- Plain terracotta has no direction, except its pillars and columns.
- **The 96 concretes have one texture on all six sides, and turning them only turns the top and bottom.** On glazed terracotta the turn can be seen on the sides too.

## 2. Placement (decided Dec 19; `facing` pending in-game testing)

The properties are called `pattern_axis`, `pattern_facing` and `bark`. Not `axis` and `facing`: Create would then stop flipping our slabs on contraptions (`version1-notes.md` section 2).

| Shape | `axis` parents | `facing` parents |
|---|---|---|
| Slab | Clicked face, like a log | Faces the player, like the full block |
| Vertical slab | Clicked face, like a log | Faces the player |
| Stairs | Clicked face, like a log; all three directions | Not stored: opposite of the stairs' own `facing` |

- `axis`: the rings point toward and away from the clicked face. Against a wall they face away from it, on the end of a lying log the variant continues it, and on a floor or ceiling it's upright.
- **Why stairs need no extra property for `facing`:** stairs take the player's direction, and the full block takes its opposite. Deriving one from the other gives exactly what the full block would show when placed from the same spot. The limit: the pattern can't be turned separately from the steps.
- The second half of a double slab keeps the first half's direction.
- Rotating and mirroring (structures, schematics, contraptions) turn the new property too. On contraptions that turn around a horizontal axis it can differ from the full block; accepted (`version1-notes.md` section 2).

## 3. Cost (estimated, not measured)

| | Extra block states | Per side (client or server) |
|---|---|---|
| Slabs and vertical slabs, `axis` | 17,568 | 2.5 MB |
| Stairs, `axis` | 87,840 | 12.7 MB |
| Slabs and vertical slabs, `facing`, concrete | 4,608 | 0.7 MB |
| Slabs and vertical slabs, `facing`, glazed terracotta | 8,448 | 1.2 MB |
| Stairs, `facing` | 0 | 0 |
| Bark or wood on cut faces (section 4) | 23,904 | 3.4 MB |
| **Total** | **142,368** | **about 21 MB** |

With hay, the built version has 143,904 extra states, 680,544 in total. Memory was measured only for the whole mod (CLAUDE.md, Phase 5).

Scaled from 74 MB for 512,736 states (`memory-results.md`). The new blocks themselves come on top (section 5). Storing the direction separately on `facing` stairs would add 65,280 states, about 9 MB.

## 4. Inner wood

Cut faces (a slab's top, a vertical slab's open face, a stair's step) reuse the parent's outer texture from that side, as vanilla slabs do. That's right for most blocks, but puts bark inside a log.

**Decided:** on the unstripped log and stem families (10 families, 112 patterns), cut faces along the grain show the matching vanilla stripped log, turned with the axis. Cuts across the grain keep the rings. Drawing only: no new states, changeable at any time.

Every family was scanned (models, then by eye for the suspicious ones):

| Family | Patterns | What a cut would show | Proposal |
|---|---|---|---|
| Logs and stems | 83 | Wood | Inner wood |
| Log bundles (`bundled`, `firewood`, `mixed`) | 29 | More small sticks, as their ends show | Keep the outer texture |
| Red and brown mushroom blocks | 37 | Pale flesh. Vanilla has `mushroom_block_inside` | Use it (decided, pending in-game testing) |
| Melon, pumpkin (new) | 26 | Flesh. Vanilla has no texture for it | Keep the rind |
| Bookshelf | 33 | A shallower shelf | Keep: useful as a thin bookshelf |
| Hay, dried kelp, bone, mushroom stem, stripped logs | - | Much the same as outside | Keep |
| Everything else | - | Solid material, or a carved or laid pattern | Keep |

**Consequence:** a cut face can never show bark.

- Bare wood shows on a vertical slab placed on the floor, a lying slab placed against a wall, and the riser of stairs placed on the floor.
- A vertical slab placed against a wall, or a slab under a ceiling, is cut across the grain, so it shows rings. The bark choice changes nothing there. (Corrected Dec 19: this section used to say bare wood.)

**Decided, a stored choice** (the developer may revisit how it works): a yes/no property on the variants of the 83 log patterns, for whether cut faces show bark. Wood is the default when placing. A button in the chisel's palette, shown only for these variants, switches it; Shift and the preview work as for patterns. The item doesn't remember it, like the direction. About 24,000 states, 3.4 MB per side. Build it together with the direction, since both add a property to the same blocks. The button comes with the chisel.

## 5. New block families (built Dec 19)

Glazed terracotta 176, sand and gravel 19, pumpkin 16, soul sand 13, moss 10, hay 8, sponge 7: 249 parents, 747 blocks.

- They were rejected by class (`DiscoveryRules.kindOf`), soul sand by the full-cube check.
- Their variants don't fall, soak up water, spread with bone meal, make bubble columns or turn into carved pumpkins. Soul sand variants don't let you sink in.
- Hay variants soften falls like hay. Every variant asks its parent how much a fall hurts.
- Tags: Soul Speed works on soul sand variants. They don't count for soul fire (it would float above a bottom slab) or withers (half price), and sand variants aren't in `minecraft:sand`.
- Hay has an `axis` and needs section 2. Its states aren't in the table above (8 parents, about 0.2 MB).
- Everything already in the list stays. Skipped: leaves, redstone lamps, mangrove roots, barrels, carved pumpkins and jack o'lanterns.

## 6. Where it touches the code

- **Block classes:** the property can only exist on variants whose parent has it, so it depends on the parent while the block is being constructed. Minecraft builds the state list inside the base constructor, before our fields are set, so pass the parent through a temporary variable set just before it. Set the defaults by hand (upright, wood): Minecraft's own pick would be a lying log that shows bark.
- **`VariantBakedModel`:** ask the parent with the state that matches the variant's direction. The caches per `VoxelShape` only hold shapes, so they don't change.
- **`Appearance`:** return the parent state with the direction; Athena reads the pillar's axis from it. Recheck the 248 `athena:pillar` parents.
- **`FaceHiding`:** probably unaffected. Discovery counts all 197 glass parents as `TransparentBlock`, not as pillars. Confirm that none has a direction.
- **Item icons and Distant Horizons:** the default direction keeps today's look. Check LOD colors on turned variants.
- **Tests:** `PlacementTests` compares the first variant, an acacia log, with stone; it needs a plain parent once logs have a direction. Compare placement with the full block for every clicked face and player direction; rotate and mirror; double slabs; old saved states without the property load with the default.

## 7. To judge in game

- The mushroom inside texture.
- The `facing` rule, including stairs whose pattern turns with the steps.
- The bark/wood button: is it easy to find and use?
