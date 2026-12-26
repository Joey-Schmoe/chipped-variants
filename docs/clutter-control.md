# Inventory clutter: the options that were compared

Written Dec 21, 2026, from a brainstorming session; cleaned up on Dec 23 (the unedited session text is in git: `git show 526429b36:docs/clutter-control.md`). **Outcome: option B, the tidy keys (`tidy-design.md`), after adding plain variants (`plain-variants-design.md`).** Both were built by Dec 26 and will be released as 1.1.0; the keys also convert inside chests. This file records why, and what the other options would cost.

"From code" means read in Create 6.0.10's or our own code, not tried in game. Sizes are estimates.

---

## 1. The problem

The developer's way of building (Dec 20-21, on the live server):

- The hotbar holds a stack of each shape (block, slab, vertical slab, stairs) of one vanilla block, and V changes the pattern as needed.
- Afterwards the inventory holds a dozen or more small stacks of different patterns. Turning each one back takes three clicks in different parts of the screen.
- Keeping the plain shapes in one of Create's toolboxes helps while building, but not with the cleanup, which is most of the work.
- Odd slabs of different patterns can't be combined. Building with a full hotbar of different blocks, also with the Shuffle workflow (a random hotbar block per placement), makes it worse.

## 2. Facts that shaped the choice

1. **Most materials have no plain slab or stairs to go back to.** Every one of the 192 groups has exactly one plain full block, but only 34 have a plain slab and vertical slab, and 33 plain stairs. The other 158 (amethyst, ice, concrete, wool...) have none. That's why the plain variants come first.
2. **A toolbox holds 2 materials, not 1** (from code): 8 compartments with one item type each, up to 4 stacks. With 4 shapes per material that's 2 materials. "Return items" reaches the 8 nearest toolboxes within 10 blocks, and only takes items that match a compartment.
3. **The toolbox and V don't work together** (from code): a hotbar slot linked to a compartment is refilled to half a stack. When V changes that stack's pattern, Create sees that it no longer matches and drops the link (`ToolboxBlockEntity.tickPlayers`). Refilling therefore stops at the first conversion.

## 3. The options

| Option | Fixes cleanup | Fixes refilling | Changes Create's code | Size | Risk |
|---|---|---|---|---|---|
| A. Convert inside Create's "Return items" | Yes, 1 action | No | 1 small patch | Small, once B exists | Low to medium |
| **B. Tidy keys (chosen)** | Yes, 2 actions | No | None | Small to medium | Low |
| C. A toolbox that understands patterns | Yes | Yes | About 4 deep patches | Medium | High |
| D. Washing recipes for Create's fans | At base only | No | None, data files | Small | Low |
| E. Our own toolbox-like item | Yes | Yes | None | Large | High: an item that stores items must never lose or duplicate them |
| Chisel, offhand version | Avoids clutter | Avoids the problem | None | Small to medium | Low to medium |
| Chisel, palette without preview | Avoids clutter | Avoids the problem | None | Medium | Medium |

**A. Hook into "Return items to toolbox"** (the developer's idea). A mixin at the start of `ToolboxDisposeAllPacket.handle` converts everything first, then Create puts it away as usual.
- For: one action that's already in use; about 50 lines; testable, because the test server loads Create.
- Against: it breaks if Create changes that method; it needs an exception to the rule that only `compat/CreateCompat` uses Create's code; it only works near a placed toolbox.
- **Can still be added on top of B later:** it would use the same conversion code.

**B. Tidy keys.** One key for the stack under the mouse, one for the whole inventory. Create's own "Return items" then works unchanged, because the items are plain.
- For: no link to Create; works anywhere; it's the conversion code that A needs anyway.
- Against: two actions instead of one.

**C. Refilling that understands patterns.** Closest to the wish for a "toolbox-like item". It needs patches in about four places, one of them a comparison that every item entering a toolbox goes through, so a mistake could lose or duplicate items. Not recommended unless A and B turn out not to be enough.

**D. Washing recipes.** About 770 recipes, one per group and shape. It needs a build at base, doesn't help while building, and adds 770 entries to EMI. A mechanical saw is no option: it would cut plain blocks into random patterns.

**E. Our own toolbox-like item.** At first strongly preferred by the developer (Dec 20): it stores the vanilla block, hands out variants from a radial menu, and takes everything back. Groups have up to 79 patterns, and a wheel was judged too crowded at 21, so choosing a pattern is the same unsolved problem as in the Chisel. Reconsider only if play with the tidy keys shows what's still missing.

**Other ideas, not worked out:** topping up the held variant from vanilla blocks in the inventory; Create basin recipes; a recycler block, which would be permanent in the world.

## 4. The Chisel as an answer to clutter

Placing only plain blocks and adding patterns afterwards means the hotbar never holds patterns: refilling keeps working and cleanup is just "Return items". The cost is a different way of building.

- **Dropping the preview** saves about a quarter to a third of the remaining work and most of the risk. The preview changes blocks only on the player's own screen, and every way out must put the real ones back. The scrolling palette and the outline stay, so it's still a medium-sized feature.
- **The offhand version** is much smaller: hold a block with the wanted pattern in the other hand and right-click a placed block; sneak for connected blocks. No palette, preview or outline, and most of its server code exists. It's the cheapest way to try this style of building.
- State of the branch and what to do first: "Before continuing" in `docs/swapper-design.md` on the branch `chipped-chisel`.
