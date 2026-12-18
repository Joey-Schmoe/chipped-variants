# Phase 3 design: vertical slabs

Written Dec 18, 2026. **Status: implemented and tested in game, Dec 18, 2026.** Sections 0-6 are the original plan, written from reading code; decisions are in section 7, results in sections 8 and 9. The two code commits in section 6 were split as handwritten and generated files.

---

## 0. Summary

- **Subclassing Quark's block should be enough.** Placement, rotation, doubling and waterlogging all live in `VerticalSlabBlock`, and nothing in them depends on Quark having registered the block.
- **The Phase 2 code should need only one new line:** the item icon's shape. The wrapper model, connection rule and glass rule all read the block's shape.
- **Found: wooden vertical slabs wouldn't burn as fuel.** Quark adds fuel values in code, only for its own blocks. We need a small data file (section 4.3).
- **Found: our blocks can stop Vertical Slabs Everywhere (VSE) from making slabs for *other* mods.** VSE compares names without the mod ID (section 5).
- **Size:** 5,341 more blocks (16,023 total), 53,410 more block states, about 35,700 more generated files.
- **Plan:** measure first, then two code commits: handwritten code, then generated files (section 6).

---

## 1. What I read

| Source | Version | How |
|---|---|---|
| Quark, Zeta | 4.1-490, 1.1-41 (pack versions) | Jars, disassembled with `javap`; data files read directly |
| Vertical Slabs Everywhere | commit `1dc63a8`, Aug 18, 2026 | Source |
| Distant Horizons | 3.3.3 (pack version) | Jar, `javap` |
| NeoForge | 21.1.268 | Source |
| Our mod | `dd2ba0565` | Source |

The pack's Quark config has vertical slabs and their side connections turned on (checked Dec 18).

---

## 2. Quark's vertical slab

### 2.1 States and shapes

- Two properties: `type` (`north`, `south`, `west`, `east`, `double`) and `waterlogged`. That makes 10 states.
- **`type` is the side the open face looks toward.** A `north` slab fills the *south* half of the block.
- Each `type` holds one `VoxelShape` object, shared by every vertical slab in the game. `double` uses vanilla's shared full cube. So our per-shape caches gain only a few entries, as hoped.

### 2.2 Behavior we inherit

| Action | Result |
|---|---|
| Click the side of a block | The slab's flat back sits against that block |
| Click the top or bottom of a block | The slab goes to the half nearest the edge you clicked |
| Click a vertical slab's open face with the same item | It becomes a double slab |
| Click another block so the new slab would land in a vertical slab's space | It becomes a double slab, unless you clicked in the slab's own facing direction |
| Place in water, or use a water bucket | Waterlogged; a double slab can't be |
| Rotate or mirror (structures, schematics) | `type` turns with it |

### 2.3 Quark features that recognize vertical slabs

- **Walls, panes and iron bars** connect to the thin sides of vertical slabs. Quark checks the tag `quark:vertical_slabs` and the `type` property, so ours work once tagged. This follows Quark's config (`allowSideConnections`, and the module being enabled).
- **Rotation lock** checks for the `type` property, so it works too.
- If someone turns Quark's vertical slabs module off, Quark hides its recipes. Our blocks and recipes would stay.

### 2.4 Things Quark does only for its own blocks

- **Furnace fuel:** see 4.3.
- **Block colors:** none of our parents are tinted, so there's nothing to do.
- **Flammability:** the parent-copying methods exist in the class, but Zeta only connects them for a different interface. Chipped registers no flammability, so ours won't catch fire, which matches the parents.

---

## 3. Our block class

`variant/VariantVerticalSlabBlock extends org.violetmoon.quark...VerticalSlabBlock implements VariantBlock`:

- The constructor passes `() -> parent` and the properties to Quark's class, then sets our loot table, like the slab.
- `parent()` returns Quark's own `parent.get()`. A second field with the same name would hide Quark's.
- The same overrides as `VariantSlabBlock`: `getAppearance`, `skipRendering`, `hidesNeighborFace`, and the three glass methods. They're repeated because Java can't share overrides between classes that extend different blocks.

Other code:

| File | Change |
|---|---|
| `VariantShape` | Add `VERTICAL_SLAB("_vertical_slab")`. No ID collisions among all 16,023 IDs (checked by script) |
| `VariantRegistry.create` | One new `case` |
| `Octants.ofItem` | South half filled, like Quark's item model |
| `neoforge.mods.toml` | Quark's version range from `*` to `[4.1-490,)`, since we now extend its class |

### 3.1 Connected textures, expected

| Situation | Expected |
|---|---|
| Two `north` slabs side by side or stacked | Connect on the open face and the back |
| `north` slab beside a full parent block | Connects on the south side only |
| `north` slab beside a `south` slab | Open faces and backs don't connect |
| Full parent block against the slab's back | Both touching faces hidden |
| Full parent block in front of the open face | Both faces kept |
| Vertical slab above a bottom slab | Sides don't connect: the bottom slab doesn't reach that edge |
| Double vertical slab | Same as the parent block |

**Look at this in game:** a `west` slab stacked on an `east` slab. Their north and south sides count as connected, because both reach the shared edge, but they touch different halves of it. A border line will be missing there. The same thing happens today with a bottom slab beside a top slab. If it looks bad, the rule can also require that the two edges overlap.

### 3.2 Distant Horizons 3.3.3

DH only swaps vanilla `SlabBlock` states to a full block, so vertical slabs take the path stairs already use. It takes the first texture it finds, starting with the **top** face. Every vertical slab has a top face, so it should get a real color.

---

## 4. Data files

### 4.1 Recipes, the same as Quark's

| Recipe | Result |
|---|---|
| 3 slabs in a column | 3 vertical slabs |
| 1 vertical slab | 1 slab |
| Stonecutter: 1 parent block (stone-like parents only, 3,638) | 2 vertical slabs |

- **CLAUDE.md says "3 slabs → 3 vertical slabs and back, as Quark does".** Quark's way back is one at a time, not three.
- VSE also has slab ↔ vertical slab in the stonecutter. Quark doesn't, so I left it out.
- **Sync size:** the server sends all recipes to each player on login. I estimate ours grow from about 2 MB to 3.5 MB, before compression. NeoForge splits packets over 8 MB, so this shouldn't break logins.

### 4.2 Tags

- `quark:vertical_slab` (singular), for blocks and items. `quark:vertical_slabs` already includes it.
- `quark:wooden_vertical_slabs` for plank parents, blocks and items.
- The copied tool and behavior tags, as for slabs, plus the item tag `non_flammable_wood`.
- **Not** `minecraft:slabs` or `wooden_slabs`; Quark doesn't add its own there either.

### 4.3 Furnace fuel

Wooden slabs burn because NeoForge gives `minecraft:wooden_slabs` a fuel value. Quark's vertical slabs aren't in that tag. Zeta gives them 150 ticks in code, but only for Quark's own blocks.

**Fix:** generate NeoForge's fuel file (`data/neoforge/data_maps/item/furnace_fuels.json`) with 150 ticks for each of our wooden vertical slabs, except crimson and warped. That should be 347 entries. I'd list items one by one, because giving the value to Quark's tag would also change Quark's crimson and warped slabs.

### 4.4 Loot, names, models

- **Loot:** 1 item, or 2 when `type=double`.
- **Names:** "Oak Vertical Slab", Quark's word order.
- **Models:** the same three small files per block, with `block/block` display angles, as Quark uses.

### 4.5 Easy to miss

The compiler doesn't notice a missing shape in the block tag, loot, item tag and recipe providers. Section 6 checks their output by counting.

---

## 5. Vertical Slabs Everywhere, and our ID scheme

**No duplicates of ours:** VSE runs after all mods have registered blocks, finds `<base>_vertical_slab`, and skips every slab named `<base>_slab`.

**The problem:** it compares only `<base>`, in any mod. Once `chipped_variants:polished_andesite_vertical_slab` exists, another mod's `polished_andesite_slab` gets no vertical slab. VSE's `skipped_mods` doesn't help: it stops VSE from reading our slabs, not from counting our names.

**Part of the cause is ours.** Our IDs drop the parent's mod ID, so they claim generic names like `polished_andesite`. The same choice would make two parents collide if we ever covered a second mod that has a block of the same name.

**In the pack today: no clashes** among 143 slabs from the block-adding mods checked. Not checked: Create: Chipped, LaserIO, Applied Create, and the jars nested in Create Aeronautics.

| Option | Result |
|---|---|
| **A. Put the parent's mod ID in ours:** `chipped_variants:chipped_polished_andesite_slab` (recommended) | Our slab and vertical slab still match each other, so no duplicates. Nobody else's names match. No config. Also removes the second-mod collision |
| B. A slash instead: `chipped/polished_andesite_slab` | Doesn't work: VSE only compares the part after the last slash |
| C. A different ending than `_vertical_slab` | VSE would make duplicates of ours, unless configured |
| D. Keep the names; use `force_generate` when a clash appears | Works, but every pack has to configure it |
| E. Patch VSE from our mod | Breaks when VSE changes |

Cost of A: all 10,682 existing IDs change, so variants in dev worlds disappear and all generated files are renamed. Free today, impossible after the first server build. 19 names look odd (`chipped_chipped_gold_block_slab`). Display names don't change.

## 6. Plan

| # | Step | Check |
|---|---|---|
| 1 | **Baseline, no commit.** Done Dec 18, see section 8. | Sodium active in all client runs |
| 1b | **ID rename commits**, if option A in section 5 is chosen: code first, then generated files. | The list of parents is unchanged; file counts are unchanged; `build` passes |
| 2 | **Code commit.** Block class, enum value, all providers, fuel file. `DiscoveryProvider.SHAPES` is unchanged, so no new blocks yet. | `build` passes; `runData` changes nothing |
| 3 | **Data commit.** Turn the shape on, then `runDiscover` and `runData`. | A script confirms that no parent was removed and that the only change per line is the added shape. Counts: 5,341 loot tables, 10,682 crafting and 3,638 stonecutter recipes, 347 fuels. `build` passes |
| 4 | **Automatic check, no commit.** A temporary class at the title screen, as in Phase 2. | Shapes; table 3.1 for all 1,269 connected-texture parents; every vertical slab pairing for the 197 glass parents |
| 5 | **You, in game.** | Next to a Quark vertical slab: place, rotate, double, waterlog, break. Walls and panes beside it. Connected textures, glass, a pillar parent, item icons, fuel, EMI recipes, DH colors. Then `runServer` with a client |
| 6 | **VSE test** in a separate game folder, with Moonlight. | No vertical slabs made from our slabs |
| 7 | **Measure again**, as in step 1. | Compare with the baseline |
| 8 | **Docs commit.** CLAUDE.md status, README if needed. | |

Fixes found in steps 4 to 6 get their own commits.

Step 2 is the part to review closely. Step 3 is about 35,700 generated files, so review its script output and a few samples instead.

**World safety:** step 3 fixes 5,341 new IDs. They can still change until the first build goes on the server.

---

## 7. Decisions

1. **Recipes exactly like Quark's:** yes (Dec 18).
2. **Vertical slabs for all 5,341 parents:** yes, pending the second measurement (Dec 18).
3. **ID scheme** (section 5): option A (Dec 18). Our IDs now include the parent's mod ID.

---

## 8. Baseline (Dec 18, 10,682 variants)

Dev setup with FerriteCore and ModernFix, Sodium 0.8.13 active on the client. Heap after forced garbage collection. Server on a small throwaway world (`run/bench_world`).

| | Run 1 | Run 2 | Run 3 |
|---|---|---|---|
| Client heap, title screen | 644 MB | 643 MB | 645 MB |
| Client startup | 30.9 s | 29.4 s | 31.1 s |
| Server heap | 443 MB | 444 MB | 444 MB |
| Server startup | 30.4 s | 31.6 s | 31.5 s |

## 9. With vertical slabs (Dec 18, 16,023 variants)

Same setup, and the client heap read at the same moment as in section 8: when the loading threads shut down, about 58 s after the game is ready.

| | Run 1 | Run 2 | Run 3 | Average change |
|---|---|---|---|---|
| Client heap | 703 MB | 703 MB | 705 MB | +60 MB |
| Client startup | 31.4 s | 31.9 s | 32.3 s | +1.4 s |
| Server heap | 462 MB | 463 MB | 462 MB | +19 MB |
| Server startup | 33.9 s | 31.8 s | 30.6 s | +1.0 s, within the spread between runs |

Placement, drops, tags, fuel, the scenes in 3.1, glass faces and the VSE test were all checked automatically, with no failures. The VSE test had only Chipped and Quark installed.

**When measuring or testing again:** a new game folder (`-PtestDir`) opens on Distant Horizons' update screen, so a check must not wait for the title screen. The normal `run` folder has DH's updater turned off.
