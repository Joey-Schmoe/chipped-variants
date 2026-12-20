# Design: the Chipped Chisel (pattern swapper)

Written Dec 19, 2026, updated the same day with the developer's decisions. **Status: paused on Dec 19, 2026, and not part of version 1.** Steps 1 and 2 of section 8 are built on the branch `chipped-chisel`. Read "Before continuing" below first. The item is the **Chipped Chisel**, `chipped_variants:chipped_chisel`. "Swapper" was the working title.

## Before continuing

- **Nothing here can be used in game yet,** and none of it has run on a real client.
- **The tests aren't proven.** All 36 pass, but the cases added last (reach, offhand, dimension, updates to nearby players) were never checked with a planted bug. `docs/chisel-checks/mutants.sh` plants 57 bugs one at a time, 4 of them in the hotkey's code; it has never been run. Expect it to miss `logout-ignored` and `loads-chunks-on-choose`, which have no test.
- **Consider a smaller version first:** hold a block with the wanted pattern in the other hand, and the chisel gives the clicked block that pattern. No palette, messages, preview or outline. It can use `PatternGroups`, `ChiselSwap` and the placing code in `ChiselSelection`. If that's enough, the rest of this design isn't needed.
- **If the palette is built,** try it in game before adding the preview and the outline, the two parts with the most open questions (section 2 and 6, `version1-notes.md` section 7).

---

## 0. Summary

A hand-held tool that changes the pattern of placed Chipped blocks and our variants, without opening a workbench, picking up blocks or pausing the game.

- **Right-click a block:** a palette of its patterns opens at the side of the screen.
- **Hover a pattern** to preview it on the real blocks. **Click** to change them. The palette stays open, so you can keep trying.
- **Hold Shift, at any time,** to include all connected blocks of the same pattern and shape. Outline, preview and click all follow it.
- **An outline** shows which blocks will change.

It adds one item and no blocks. Swaps are always 1:1 and keep the shape, so nothing is taken from or given to the player.

**Decided (Dec 19):** scrolling palette with big flat icons, preview on hover, Shift = connected, connected = same shape only, limit 256, no durability, no undo, the name Chipped Chisel, the rotation rules in section 4 (pending play-testing), a cheap recipe, outline built last but in the first release.

## 1. Palette size

Counted from Chipped 4.0.2's own workbench tags, for the 169 groups that have variants (the plain vanilla block is included). The families added on Dec 19 make it 192 groups and 5,590 parents; the counts in this document are from before:

| Patterns in a group | Groups |
|---|---|
| 7 to 22 | 109 |
| 33 to 44 | 12 |
| 59 to 79 | 48 |

- A wheel, like Create's toolbox, is too crowded at 21 options and unusable at 79.
- 79 icons fit in a 10 x 8 grid (180 x 144, on a screen of 480 x 270 at 1080p and GUI scale 4). Fitting isn't the same as being readable: in the mockup, one big grid was too busy.
- **Decided after a mockup with real textures (Dec 19): bigger icons that scroll.** 5 columns, at most 6 rows (30 patterns), 24-pixel icons in 28-pixel cells, at the right edge, with a scroll bar.
- **Flat icons with the block's side texture,** not 3D cubes: much easier to read at this size. They hide the ends of pillars and logs, which the preview shows.
- All 5,341 parents are in exactly one group (checked), so every Chipped block and variant has one clear list of patterns.
- **Exception: plain vanilla bricks** are in two groups, "bricks" and "borderless bricks", with 66 entries each. The same goes for plain brick slabs, stairs and vertical slabs. **Decided Dec 19: no special layout.** The palette shows both lists as one, 131 patterns. If that turns out too long, add two tabs for this block only. The lookup must allow a block to be in more than one group.

## 2. Controls

| Action | Result |
|---|---|
| Right-click a supported block, sneaking or not | Opens the palette for it |
| Hold sneak while looking at a block | Outlines the connected blocks (section 6) |
| Hover a pattern | Shows its name, and previews it on the targeted blocks |
| Click a pattern | Changes the aimed block. The palette stays open |
| Shift + click a pattern | Changes all connected blocks |
| Hold or release Shift in the palette | Outline and preview switch between connected and single at once |
| Click "Cut faces: Wood / Bark" | Only for variants of logs: switches the aimed block, or with Shift the connected ones (`rotation-design.md` section 4) |
| Mouse wheel | Scrolls the palette |
| Escape, or the inventory key | Closes the palette |

While the palette is open the mouse belongs to it, so you can't look around or walk. The world keeps running, in singleplayer too.

**Why one rule for Shift:** in the first mockup, only the click that opened the palette decided between one block and connected ones, and shift-clicking a pattern did nothing special. That felt wrong, and Chipped's own workbench also uses Shift + Craft for "all of them".

**Two keys:** outside the palette this is the sneak key, which players can rebind. Screens don't receive sneaking, so inside the palette it's Shift itself, as in Chipped's workbench.

### Preview

Only the hovering player sees it. The server isn't told, and nothing changes until the click. Showing the pattern in the client's own copy of the world gives correct connected textures and shapes, but every way out must put the real blocks back: moving the mouse off, releasing Shift, closing, disconnecting, or the server changing one of those blocks. The alternative is drawing the blocks over the world without changing anything, but then Athena can't connect them to their neighbors. Try the first one.

Dropped: applying the last pattern directly with sneak + right-click, the connected switch in the palette, and restoring the original.

## 3. Supported blocks

- Full Chipped blocks, our slabs, stairs and vertical slabs, and the plain vanilla or Quark version where a group has one.
- **Not** doors, lanterns, panes or anything with a block entity.
- **Finding a block's pattern:** our variants know their parent. For plain slabs and stairs we need the reverse of `plainShape` in `VariantRecipeProvider`, or the lookup can use the workbench groups directly, since each shape has its own group file.
- **Where the groups come from:** the loaded workbench recipes, which both client and server have. No new data files. This makes the swapper depend on our three workbench recipe files, which must not be cut if recipes are reduced.
- A pattern without the block's shape is left out of the palette.

## 4. Changing a block, and rotation

Copy every block state property that the old and new block share: slab type, stair direction and half, water, pillar axis, facing, bark or wood. Change blocks without a neighbor update, so torches and similar attachments stay. Test this.

### Where rotation can get lost

- **Full blocks, and our variants once they store a direction** (`rotation-design.md`). The shape's own properties, such as slab type and stair direction, are never lost.
- **Only in 81 of the 169 groups,** which mix rotatable and fixed patterns (counted before the new families were added):

| Groups | Contents | Rotation |
|---|---|---|
| 67 | Only fixed patterns | Nothing to lose |
| 21 | Only pillars (the log groups and bone block) | Always kept |
| 65 | Mostly fixed, plus a few pillars (typically 4 of 66) | Can get lost |
| 16 (concrete) | 1 pillar, 6 that face a direction, 13 fixed | Can get lost |

- It takes a detour: rotated → fixed → rotatable. A fixed block has nowhere to store a direction.
- Counted from Chipped's blockstate files. 7 more blocks are pillars in code but look the same in every direction.

### Rules (decided Dec 19, pending play-testing)

1. **Keep** the direction whenever the new pattern has the same property.
2. **Remember it while the palette is open.** The server notes each selected block's last axis and facing, and uses them again when you reach a rotatable pattern. Browsing through fixed patterns then loses nothing. This isn't an undo: there's no button, and it's forgotten on closing.
3. **If there's nothing to remember,** pillars stand upright, and facing patterns face the player, as when placed.
4. **Clicking the selected pattern again turns it** (pillar: 3 axes, facing: 4 directions). Not for concrete and glazed terracotta stairs, whose pattern follows the steps. This covers the rest: the detour with the palette closed in between, and a rule 3 result you don't want.

**Fallback if this doesn't feel right in game:** connect only blocks that also share the same rotation (developer's idea). The selection then has one direction, so nothing in it can end up mixed.

Don't use the clicked face for rule 3, as placing a pillar does: clicking the side of a column would lay every pillar down.

## 5. Connected blocks

- **Connected** means touching face to face and being **the same block**. Every shape has its own block ID, so this gives "same pattern, same shape" without extra rules. Differently turned stairs, and bottom, top and double slabs, count as the same.
- **Limit:** 256 blocks, nearest first. If the limit is reached, the palette says so.
- **The connected blocks are worked out once, when the palette opens,** and don't change until it closes. Without this, trying a pattern that the neighboring wall already has would add that wall to the next click. It also means Shift + click always takes the same blocks, even if single clicks gave the aimed block another pattern in between.

## 6. Outline

Built last, but part of the first release. Plan for it from the start: the code that finds connected blocks must be shared, so the client can use it without the palette.

- **Holding sneak:** outline the connected blocks around the aimed block. Recalculate only when the aimed block or its surroundings change, not every frame.
- **Palette open:** outline the aimed block, or with Shift the connected blocks the **server** sent, so it can't show something else than what will change.
- Draw the outer edges of the whole selection, not a box around every block. Follow the real shapes, so a slab's outline is slab-sized.
- NeoForge has events for replacing the block highlight and for drawing in the world. Check the result with Sodium, and with Iris shaders on.

## 7. Server side

The client only asks. The server decides.

1. **Open:** right-clicking with the item tells the server the position, so there is no message for it. The server checks the tool, the distance and the block, works out the connected blocks, remembers them, and sends the positions back.
2. **Choose:** the client sends a pattern, and whether it's for the aimed block or all connected ones. The server checks that:
   - the player still holds the tool and is close enough;
   - the pattern belongs to a group of the aimed block;
   - every block is still what the server last put there. Blocks that someone else changed are skipped;
   - the player may build there, checked **per block**, since connected blocks can reach into a protected area. This includes NeoForge's block-place event, which protection mods listen to.
3. **Close:** the server forgets the selection. It also does so on logout, death or changing dimension.

Unloaded chunks are never loaded for a selection.

## 8. Plan

| # | Step | Check |
|---|---|---|
| 0 | Palette mockup | Done Dec 19: scrolling palette, flat icons |
| 1 | Shared pattern lookup, and the connected-block search | Done Dec 19 |
| 2 | Server side: selection, swapping, rotation, permission checks | Done Dec 19, notes below |
| 3 | The item and the palette, single block | In game |
| 4 | Shift for connected blocks | In game |
| 5 | Preview on hover | In game, also: closing, disconnecting and other players' changes leave no wrong blocks behind |
| 6 | Outline | In game, with Sodium and Iris |

**Where things are:** package `chisel/`. `PatternGroups` and `ConnectedBlocks` (step 1), `ChiselSelection` (the checks and the changes), `ChiselSwap` (what a block becomes), `ChiselNetwork` (messages), `ChiselItem`. Tests: `ChiselTests`, `ChiselSwapTests`.

**Decided while building step 2:**
- **Turning connected blocks** (section 4, rule 4) points them all the same way: the next direction after the aimed block's. They only turn if all of them have the clicked pattern already. Otherwise the click gives it to those that don't.
- **The selection remembers the palette's patterns from when it opened,** because a brick pattern is in only one of the two brick lists.
- **The player may move up to 4 blocks beyond normal reach** while the palette is open, as with a chest.
- **A refused change is never sent to the client.** So if the client is showing a preview of it, step 5 has to put the real block back.

**For step 3:** the item has no texture, name, recipe or creative tab entry yet, and our EMI filter hides every `chipped_variants:` item, so the chisel needs an exception.

**World safety:** the item's ID becomes permanent at the first release, like the block IDs. Removing the item later would delete it from inventories, but not change any placed block.

## 9. Before the release

1. **Recipe:** 1 iron ingot + 1 stick for development. **Revisit before finalizing** (developer, Dec 19), and check it against the pack's recipes.
2. **Item texture:** our own drawing; the developer picks from a few.
3. **Plain bricks:** is one list of 131 comfortable, or are tabs needed?
4. **Rotation rules:** play-test (section 4).

## 10. Ideas for later

- **Carry a pattern to another material:** herringbone oak to herringbone spruce. Names match for many groups, but not all, so it needs its own check.
- **A strip along the bottom** showing 9 patterns, moved with the mouse wheel, with a way to jump between pages. In the mockup it left the view clearest, but was slow for 60+ patterns.
- Favorite or recently used patterns at the top of the palette. [DEV NOTE: include this in the planned features - I want this included, if possible.]
- A text filter, as in Chipped's workbench.
