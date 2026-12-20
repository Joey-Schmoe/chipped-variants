# Phase 2 design: wrapper models and appearance

Written Dec 18, 2026, overnight, without supervision. **Status: reviewed and accepted Dec 18, 2026** (decisions in section 8). Everything below was written from reading source code, before any implementation. **Implemented and tested in game, Dec 18, 2026.** Sections 0-10 are the original plan, kept as a record. Where the code differs, sections 11-13 say so, and they win.

---

## 0. Summary

- **One finding changes the plan in CLAUDE.md.** If the wrapper only "delegates to the parent's model", Athena **deletes the top face of every bottom slab** that has a parent block above it, and the same happens to other non-flush faces. Athena hides any face whose neighbor has the same appearance. Fix: our `getAppearance()` answers "not the parent" when Athena asks about a face that isn't flush (section 3.2).
- **Another correction to CLAUDE.md.** CLAUDE.md says to pass the *parent's* block state to the model-data call. Athena needs the *variant's* state there, or our `getAppearance()` never runs for our own block. The parent's state is still right for `getRenderTypes` and `getQuads` (section 2.3).
- **Proposed geometry method: octants.** Slabs, all 80 stair states and Quark vertical slabs are all made of eighth-blocks. The wrapper cuts each of the parent's faces into the 0.5 × 0.5 pieces the shape needs, moving any piece that sits inside the block. That's one code path for every shape, and Athena already builds its faces from quarters (section 4).
- **Distant Horizons 3.3.3 should work.** It asks the model for quads with no level data, and the wrapper can always answer that with real quads (section 6).
- **Side effect worth measuring:** one model file per variant instead of 2–3, plus one baked model per block instead of dozens of rotated ones. That could lower the +228 MB client heap measured in Phase 1. Unmeasured (section 5.4).
- **Proposed commit plan:** six small steps, each with an in-game check (section 9).

---

## 1. What I read

| Source | Version | Where |
|---|---|---|
| Athena | 4.0.6, branch `1.21.1` (same version as the pack) | `AthenaBakedModel`, `WrappedGetter`, `CtmUtils`, `CtmState`, `ConnectedBlockModel`, `GiantBlockModel`, `PillarBlockModel`, `LimitedPillarBlockModel` |
| Create | `mc1.21.1/dev`, Dec 13, 2026 | `CopycatBlock`, `CopycatModel`, `CopycatStepModel`, `CopycatStepBlock`, `FilteredBlockAndTintGetter`, `BakedModelHelper.cropAndMove`, `LICENSE.md` |
| NeoForge | 21.1.268 sources (our version) | `IBlockExtension`, `IGeometryLoader`, `IUnbakedGeometry`, `BakedModelWrapper`, `ModelEvent`, `ClientHooks`, vanilla `SectionCompiler` |
| Distant Horizons | 3.3.3 jar, disassembled with `javap` | `ClientBlockStateColorCache_neoforge`, `QuadWrapper_neoforge` |
| Sodium | 0.8.15 NeoForge jar | Checked only that it calls NeoForge's `getModelData` and `getRenderTypes` (it does) |
| Chipped | 4.0.2 jar | Blockstates of our 5,341 parents |

**Licenses:** Create's *code* is MIT, "Copyright (c) The Create Team / The Creators of Create". Its *assets* are All Rights Reserved, and we use none of them. Athena is a dependency only; this design copies none of its code.

---

## 2. How the pieces work today

### 2.1 Athena (connected textures)

- Chipped puts an `athena:loader` key in a parent's **blockstate** file. Athena then replaces that block's model with an `AthenaBakedModel`.
- When a chunk is built, the game calls `model.getModelData(level, pos, state, ...)`. Athena's version works out the connected-texture quads for all six faces at that moment, reading neighbors from `level`, and stores them in the `ModelData`. Then `getQuads(..., data, ...)` just turns them into real quads.
- **Without model data** (an item in the inventory, Distant Horizons), `getQuads` returns "default" quads, the unconnected texture. So the parent model always has something to draw.
- Each connected face is made of **four quarter quads** (0.5 × 0.5), each chosen from its two edge neighbors and its corner neighbor. When every neighbor connects, it uses one full quad instead.

Our 5,341 parents use these Athena model types (counted from Chipped's blockstates):

| Type | Parents | What it reads from the world |
|---|---|---|
| none (plain model) | 4,072 | nothing |
| `athena:ctm` | 896 | the 8 in-plane neighbors, plus the neighbor in front of the face |
| `athena:pillar` | 248 | its own `axis` (through appearance), plus the 2 neighbors along the axis |
| `athena:giant` | 108 | **position only** (a large texture spread over several blocks); no neighbors |
| `athena:limited_pillar` | 17 | the neighbors above, below and in front |

The 1,269 total matches CLAUDE.md. Giant parents need no connection rules at all: cut down to our shape, the texture lines up with the world grid.

### 2.2 How Athena decides two blocks connect (`CtmUtils`, `CtmState`)

Every check goes through NeoForge's `state.getAppearance(level, pos, side, queryState, queryPos)`. Athena makes two kinds of check:

1. **The "hide this face" check (`checkRelative`).** Our block is at `pos` and is drawing its face `d`, so the neighbor is at `pos + d`. Athena asks our appearance with `side = d`, and the neighbor's with `side = -d`. **If the two match, Athena returns no quads at all for that face.** It's an optimization: on two full blocks that face is hidden anyway.
2. **The "connect" check (`CtmState`).** It looks at the 8 neighbors around the face in the same plane, asking each one's appearance with `side = d` and `query = our block`. By default a neighbor connects if its appearance is the **same state** as ours (`connect_to` absent → `STATE` predicate; none of Chipped's blockstates set `connect_to`). An appearance of **air** never connects.

So for a variant block, `getAppearance()` is called in two different situations. **We can tell them apart from the positions:** if `queryPos - pos` points along `side`, it's a hide check; if it's sideways, it's a connect check.

### 2.3 Which block state goes where

When the wrapper calls the parent's model, there are three calls:

| Call | State to pass | Why |
|---|---|---|
| `getRenderTypes` | **parent** state | Athena only knows its render type if Chipped's blockstate sets one; otherwise it falls back to `ItemBlockRenderTypes.getRenderLayers(state)`, the map Chipped writes, keyed by the parent. This lets us delete the temporary copy in `ChippedVariantsClient`. |
| `getQuads` | **parent** state | Plain models ignore it; multipart or weighted models would need the parent's own states. |
| `getModelData` | **variant** state | Athena calls `state.getAppearance(...)` on *this* state for the block itself. With the parent's state that's always "parent", and the hide check in 2.2 deletes our non-flush faces. With the variant's state, our override (section 3) gets to answer. |

The third row **corrects CLAUDE.md**, which says to pass the parent's state to "the parent model's `getRenderTypes` and model-data calls". That's right for render types and wrong for model data.

### 2.4 How Create's copycats do it (and why we differ)

- `CopycatBlock.getAppearance()` returns the material, unless `isIgnoredConnectivitySide(...)` says the side shouldn't connect.
- `CopycatModel` asks the material's model for model data through a `FilteredBlockAndTintGetter`, a level wrapper that shows as **air** every neighbor the copycat shouldn't connect toward.
- `CopycatStepModel` builds the shape from 4 pieces, using `cropAndMove` to clip each quad to a box and shift it.
- Create's copycat steps connect **only to other copycat steps**, never to full blocks of the material (`canConnectTexturesToward` returns false when the neighbor isn't the same block). We want more: slabs that connect to their parent blocks.

**Why not copy the filtered-level approach:** it hides a whole *block position*, but the right answer depends on which face is asking. For a bottom slab, the block to its north is an in-plane neighbor of both its top face and its east face, and those two faces need different answers. The appearance approach in section 3 gets the face (`side`) in every call, so it can answer per face. Create's `cropAndMove` is still the right reference for the quad clipping (section 4).

---

## 3. Variant blocks: `getAppearance()`

This goes in `VariantSlabBlock` and `VariantStairBlock`, later the vertical slab too, with the shared logic in one helper (say `variant/Appearance.java`). It's **common code**: it runs on the server too, and only uses vanilla shape classes, never Athena.

### 3.1 Two measurements of a shape, per direction

For a block state and a direction `d`, take its shape (`getShape`):

- **`faceFull(d)`:** the shape fills the whole face of the block cell on side `d`. A bottom slab: down yes, up no, sides no. Vanilla has a helper: `Block.isFaceFull(shape.getFaceShape(d), d)`.
- **`depth(d)`:** how far the shape reaches toward `d`, from 0 to 1. A bottom slab: up 0.5, everything else 1. A full block: 1 everywhere. `shape.max(axis)` or `1 - shape.min(axis)`.

**Memory:** don't store these per block state. There are about 460,000 variant states, and a small array each would cost tens of MB, the thing the Phase 1 benchmark warned about. Vanilla's `SlabBlock` and `StairBlock` share the same few `VoxelShape` objects across every slab and stair in the game, so cache by **shape object** (`IdentityHashMap`, a few dozen entries in total).

### 3.2 The rule

```
getAppearance(state, level, pos, side, queryState, queryPos):
    parentLook = parent.defaultBlockState()
    if queryPos is null: return parentLook                 // a general question, not Athena's

    offset = queryPos - pos
    if offset points along side (hide check):
        return faceFull(side) ? parentLook : AIR
    else (connect check, in-plane neighbor):
        other = level.getBlockState(queryPos)              // read it; don't trust queryState
        return depth(this, side) == depth(other, side) ? parentLook : AIR
        // depth(other) = 1 for any block that isn't a variant
```

What this does in the cases from the CLAUDE.md checks:

| Situation | Result |
|---|---|
| Bottom slab with a parent block on top | Slab's up face: hide check, not full → AIR → **face kept** (this is the bug the rule fixes) |
| Parent block on top of a bottom slab | Parent's down face: the slab answers for its up side → AIR → kept (correct: the slab doesn't cover it) |
| Bottom slab on a parent block | Slab's down face is full → parent → both hidden, same as vanilla culling |
| Two bottom slabs side by side | Top faces both have depth 0.5 → **connect**. Side faces: depth 1 = 1 → connect |
| Bottom slab next to a parent block | Side faces connect (both depth 1). Top faces don't (0.5 ≠ 1) |
| Double slab | Full cube, so it acts exactly like the parent block. This fixes "double slabs don't connect to parents" from Phase 1 |
| Bottom slab next to a top slab, same variant | Hide check: both faces not full → AIR → **neither face is wrongly hidden** (see 3.3 for why the answer is AIR) |

### 3.3 Why "AIR" for "don't connect"

Create returns the block's own state for sides that shouldn't connect. That breaks one case for us: a bottom slab next to a top slab of the same variant. Each would answer "myself" for the hide check, the two answers match, and Athena would delete the bottom slab's side face even though half of it is visible. Athena treats **air as "never matches"** in both checks (`!stateAppearance.isAir()` and `if (query.appearance().isAir()) return false`), so AIR is safe for Athena.

**Risk:** other mods might read `getAppearance()` for something else and treat air as "empty". I haven't found any in the pack (Athena is the only reader I know of), but I didn't scan the pack's jars. **Decided (Dec 18): use AIR.** If a mod misbehaves next to our variants (e.g. treats them as empty for culling or connections), suspect this first. **Scanned Dec 19** (277 jars, nested ones included): besides Athena, only AE2's glass and facades and Create's connected textures ask for it, and from their code air only means "don't connect" to them.

### 3.4 Known limits of this rule (to see in game, not to fix up front)

- **Half-height edges.** A bottom slab next to a full parent block: the block's side face connects toward the slab along its *whole* edge, but the slab only covers the lower half. The block's upper quarter then has no border line where it meets air. The other choice (don't connect) puts a seam on the lower half instead. Athena keeps one yes/no per edge, so one of the two looks off. I picked "connect"; judge it in game.
- **Stair risers.** A stair's inner step face (the riser at depth 0.5) reuses its direction's connection result, which was worked out for the outer face. The riser may connect upward when it shouldn't. Same as copycats; check how bad it looks.
- **Pillar parents** always show their default orientation, as noted in CLAUDE.md. The appearance is the parent's default state (axis=y), so variants of a pillar connect to *vertical* parent pillars only.

### 3.5 The top of pillar variants (found in step 1, solved in step 4)

Athena's `PillarBlockModel` reads the pillar's axis from *our own* appearance, asked with the neighbor in front of the face as the query. That looks like a hide check, so the rule in 3.2 answers AIR for a bottom slab's top. AIR has no axis, and Athena then draws the side texture there instead of the end texture. The pillar model has no hide check at all, so answering "the parent" would be safe for it. **Solved:** parents with an `axis` property always answer "the parent" to this question. Exactly the 248 `athena:pillar` parents have one; the other Athena parents don't.

---

## 4. The wrapper model: octants

### 4.1 The idea

Split the block cell into 8 **octants** (0.5 × 0.5 × 0.5 cubes). Every shape this mod makes is a set of filled octants:

- slab: 4 (bottom or top), double slab: 8;
- vanilla stairs: 6 straight, 5 outer corner, 7 inner corner (its shapes are built from octants in vanilla's own code);
- Quark vertical slab: 4, a half along a horizontal axis.

For each filled octant and each of the 6 directions:

1. If the octant next to it in that direction is **also filled**, skip it: that face is inside the shape.
2. Otherwise take the parent's quads for that direction and **clip them** to this octant's 0.5 × 0.5 square.
3. If the octant face lies **on the block's outer face**, keep the piece where it is and put it in that direction's list, so vanilla and Sodium can hide it when a neighbor covers it.
4. If it lies **inside the cell** (a slab's top at y = 0.5), **move it** 0.5 inward and put it in the "never hidden" list (`side == null`).

Because Athena already builds faces from quarters, step 2 usually keeps exactly one Athena quarter as it is. Clipping a full-face quad (plain models, the "all connected" case, giant and pillar textures) gives the right part of the texture.

**Why octants instead of the `getShape().toAabbs()` idea in CLAUDE.md:** boxes from `toAabbs()` overlap or touch, so faces between them would need extra logic to remove. With octants, "is the neighbor octant filled?" removes them for free, and there's no special case per shape.

### 4.2 Getting the octants for a state

When a state is first drawn, test each octant's center against the state's shape, and cache the result as an 8-bit number **per shape object**, the same trick as 3.1. The wrapper never needs to know if it's a slab or a stair. Vertical slabs in Phase 3 should work with no wrapper changes.

### 4.3 Clipping quads

Adapt Create's `BakedModelHelper.cropAndMove` plus the small vertex helpers from `BakedQuadHelper` (MIT; keep their copyright line in the file header and credit Create in the README). It works on the raw vertex array:

- it clamps each corner position into the box;
- it shifts the texture coordinates by the same amount, so the texture isn't stretched;
- it moves the result by an offset.

It handles quads with rotated UVs (the `uScale == 0` branch), which pillar textures use.

### 4.4 Wrapper behavior, method by method

The class would be something like `client/model/VariantBakedModel implements IDynamicBakedModel`:

| Method | Does |
|---|---|
| `getModelData(level, pos, state, data)` | `parentModel().getModelData(level, pos, state /* variant! */, data)` and stores the result under our own `ModelProperty` |
| `getQuads(state, side, rand, data, renderType)` | Reads the octants of `state` (default state if null, e.g. items), asks the parent model for each direction with **parent state** and the stored data, clips as in 4.1, returns the pieces for `side` |
| `getRenderTypes(state, rand, data)` | Parent model, **parent state** |
| `getRenderTypes(ItemStack, fabulous)` | Parent model with a parent `ItemStack`. **Without this, glass variant items render opaque**: vanilla's item path looks up the variant in vanilla's own render-type map, which doesn't have it |
| `getParticleIcon(data)` | Parent model's, so break particles look right |
| `useAmbientOcclusion` etc. | Parent model's |

**Finding the parent model:** the parent's baked model may not exist yet when ours is baked (bake order isn't guaranteed). Look it up when first used, as Create does, with `Minecraft.getInstance().getBlockRenderer().getBlockModel(parentState)`. Then keep it in a field. A resource reload rebakes our model, so the field never goes stale.

**Threads:** `getQuads` runs on chunk-building threads and on Distant Horizons' threads. No shared mutable state, except the per-shape octant cache, which must be thread-safe (or filled once at load).

### 4.5 Performance

- Quads per block go up. A bottom slab becomes about 16 quarter quads instead of 6. Merging pieces is a possible later optimization; don't start there.
- For the 4,072 parents without Athena, results only depend on the state, so they could be cached. Also later, only if needed.

---

## 5. Model files and datagen

### 5.1 New JSON

**Blockstate**, one entry for every state:
```json
{ "variants": { "": { "model": "chipped_variants:block/<id>" } } }
```

**Block model:**
```json
{ "parent": "minecraft:block/block", "loader": "chipped_variants:variant", "parent_block": "chipped:<parent>" }
```

**Item model:** `{ "parent": "chipped_variants:block/<id>" }`

The model loader (`client/model/VariantModelLoader implements IGeometryLoader`) reads `parent_block` and is registered in `ModelEvent.RegisterGeometryLoaders` from `ChippedVariantsClient`. The model reads its shape from the block state at draw time, so the JSON doesn't name a shape. For an item it uses the block's default state.

### 5.2 Things to check while doing it

- **Item display angles.** Vanilla's stairs item model has its own display settings. With `block/block` as the parent, the stair item icon may face differently than before. Compare with Phase 1 in step 1; if it looks wrong, give stairs a different `parent` just for the display settings.
- **Unused datagen.** `ParentModels` and the slab/stair templates in `VariantModelProvider` become unused. Keep `ParentModels` until step 1 works, then delete it in its own commit.

### 5.3 Generated file count

Generated files go from 76,733 to about 60,700. Each variant gets one block model instead of 2 (slab) or 3 (stairs), 16,023 fewer files in all (counted from `src/generated` today). That's just under the classic zip limit of 65,535, which Phase 3's vertical slabs will cross again, so keep `zip64 = true`. That's still a lot of churn in `src/generated`, so that commit should change nothing else.

### 5.4 Possible memory win (a hypothesis)

Today every variant has 3 models, and stair states use many rotations, so the game bakes dozens of model objects per stair block. With one model and no rotations, each block gets one baked model. Some of Phase 1's +228 MB client heap may come from those baked models. **Measure it in step 1:** same benchmark, same mods.

---

## 6. Distant Horizons 3.3.3 (read from bytecode)

How DH picks a block's LOD color (`ClientBlockStateColorCache`):

1. **Slab states are swapped to `type=double`** first (it checks `instanceof SlabBlock`). Our slabs extend `SlabBlock`, so DH sees a double slab, which our wrapper draws as a full parent cube.
2. It calls `model.getQuads(state, direction, random)`, the 3-argument version, which means **no level, no model data, no render type**. It goes through directions in a fixed order and takes the first non-empty list, then the unculled (`null`) list, then the particle texture.
3. It takes the **first quad's texture** and averages its pixels. If the quad is tinted, it multiplies by `BlockColors.getColor(variantState, ...)`.

What this means for us:

- With no model data, Athena gives its default quads, so DH gets a real texture. That's why the wrapper can't go magenta like copycats did.
- With no render type, the wrapper must return quads for **every** layer, not an empty list.
- **Tint:** DH asks `BlockColors` for the *variant*. In Chipped, only some vine models (not our parents) use `tintindex`, and Chipped registers no block colors in code, so no parent is tinted today. No work needed; note it for Phase 3, where `VerticalSlabBlock`'s Zeta-only colors come up.
- Stairs aren't swapped to a full block, so their first direction's quads must not be empty. With octants, every stair state has outer faces in every direction except where the step is, and the fallback lists cover the rest.

**Untested:** DH 3.4.x "block model rendering" probably calls the model with more context. Still test it in step 6, as CLAUDE.md already says.

---

## 7. Glass faces between variants

Vanilla glass hides the face between two glass blocks with `skipRendering(state, neighbor, dir)` (`HalfTransparentBlock`: hide if the neighbor is the same block). Glass doesn't block light or view (`noOcclusion`), so normal face culling doesn't apply, and two glass slabs side by side show the face between them, as seen in Phase 1.

**Proposal:** glass variants override `skipRendering`. Hide our face toward `dir` if the neighbor is the parent or a variant of the same parent, **and** the neighbor's opposite face covers our face (compare the two face shapes). Example: a bottom glass slab next to a top glass slab hides nothing, because they don't overlap. It's small and separate, so it gets its own step.

---

## 8. Risks and open questions

1. **AIR as the "don't connect" answer** (3.3). **Accepted.** Watch for it: if a mod misbehaves next to our variants, suspect this first. Scan the pack's jars in Phase 5.
2. **Half-height edges and stair risers** (3.4). **Accepted, pending in-game review** in step 4.
3. **Sodium.** Sodium calls NeoForge's `getModelData` and `getRenderTypes`, and Athena already works under it in the pack, so the same path should work for us. Test with and without Iris.
4. **Iris shader packs** look up blocks by ID, so our variants count as "unknown block" for shader effects (e.g. no waving or special glass effects). This is expected, not a bug.
5. **Emissive blocks.** Create copies emissive rendering for copycats. Chipped's lamps are filtered out; if some glowing full block slipped through, check its variant in game.
6. **The hotkey menu (Phase 4)** draws item icons through the same item model path. Nothing extra expected.

---

## 9. Proposed commit plan

Each step is one commit that you review, with its own check, in the spirit of CLAUDE.md section 9. Every step also runs `./gradlew build` (CLAUDE.md, zip64 note).

| # | Change | In-game check |
|---|---|---|
| 1 | Model loader + octant wrapper, **without model data yet** (connected textures stay off). Datagen switches to the new JSON. Delete the temporary render-type copy. | Everything looks like Phase 1: shapes, textures, glass/ice translucent (block *and* item), stair item icons, break particles. DH LOD colors. Note memory/startup against the Phase 1 numbers. |
| 2 | Delete `ParentModels` and the old templates (cleanup only). | `runData` gives identical output to step 1. |
| 3 | Pass model data through (variant state), **without** `getAppearance()`. | Expect connected textures, *and* the missing slab-top bug from 0. Seeing the bug proves the diagnosis before we fix it. **Local test only, never committed** (decided Dec 18): the model-data pass-through is committed together with step 4. |
| 4 | `getAppearance()` rule (section 3) + shape cache. | The table in 3.2, in a test area: slab next to block, slab on block, block on slab, two slabs, bottom next to top, double slab next to block, stairs in a row, a pillar parent, a giant parent. |
| 5 | Glass `skipRendering` (section 7). | Glass slabs and stairs side by side and stacked; bottom slab next to top slab still shows faces. |
| 6 | Testing only, no code: Iris on/off, DH 3.3.3, then DH 3.4.x in a throwaway instance. | CLAUDE.md Phase 2 check list. |

---

## 10. Changes made to CLAUDE.md (Dec 18, after review)

- Section 4.2 and the "Phase 2 starting points": the parent state goes to `getRenderTypes` / `getQuads`; the **variant** state goes to `getModelData` (2.3).
- Section 4.2, point 1: `getAppearance()` returns the parent only for flush faces and matching depths, not always (3.2). Without that, Athena deletes non-flush faces.
- Swap the `toAabbs()` idea for octants (4.1).

---

## 11. What step 1 changed from this note (Dec 18)

- **Clipping (4.3):** our own math, not an adaptation of `cropAndMove`. Create rounds the texture scale to a whole number, which is wrong for a face that shows only part of a texture. We interpolate from the quad's corners instead, which also covers rotated textures.
- **Merged pieces (4.5):** neighboring quarters are cut as one bigger piece, so a slab has 6 quads (plain parents), not about 16.
- **Parent model lookup (4.4):** looked up on every use, not kept in a field. It's only a map lookup, and a field could remember the "missing" model if asked too early.
- **Items (4.4, 5.1):** drawn from the parent's *item* model. Stair items use the east-facing stair and `minecraft:block/stairs` display angles, like vanilla. The model JSON has a `shape` field for this.
- **Athena without model data (2.1):** giant, pillar and limited-pillar models return all six sides' quads for any requested side, so the wrapper filters by the quad's direction.
- **Memory (5.4):** confirmed. Client heap went from 1,108 MB to 652 MB.
- **Random models:** none of our 5,341 parents use them, so the wrapper doesn't handle them specially.

---

## 12. What steps 3 and 4 changed from this note (Dec 18)

- **Where the missing-face bug shows (0, 2.3, 9):** this note expected a slab's top to vanish under a *parent block* once model data was passed. It doesn't: without our rule, a slab's appearance is itself, which never matches the parent. The faces vanish between two slabs of the *same* variant (stacked, or a bottom slab beside a top slab). The rule in 3.2 is still right, and would be needed under parent blocks as soon as slabs answer "the parent".
- **Extra condition (3.2):** for the connect check, both shapes must also reach the edge they share. Without it, a block half a block above a bottom slab would connect down to it.
- **No property of our own (4.4):** the wrapper returns the parent's model data as it is, and gets it back in `getQuads`.
- **Accepted limits (3.4):** reviewed in game, and they look fine.

---

## 13. What step 5 added to this note (Dec 18)

- Section 7 only covered `skipRendering`, which hides *our* faces. The full glass block beside a variant is Chipped's class, so its face is hidden through NeoForge's `hidesNeighborFace` on our block.
- The rule doesn't test for a glass class. It asks whether the parent hides faces between two of itself, so variants always match their parent (Chipped's ice doesn't).
- A face is hidden completely or not at all: a full block beside a bottom slab keeps its whole side face.
