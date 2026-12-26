# Design: the tidy keys (convert back to plain)

Written Dec 21, 2026. **Status: finished on the branch `tidy-keys`, which starts from `plain-variants`; not released yet. Section 8 says what was built, and wins where the plan in section 6 differs.** It's option B of `clutter-control.md`. The Chipped Chisel is a separate feature and isn't needed for this one.

"From code" means read in the source or the compiled jar at the pack's versions, not tried in game.

---

## 1. What it does

Two keys turn Chipped blocks and our variants in your inventory back into their plain form:

| Key | Where | Effect |
|---|---|---|
| **Shift+V** | Same as V: the stack under the mouse in a screen, the held stack while playing | Converts that one stack |
| **Alt+V** | In screens and while playing | Converts everything in the main inventory and hotbar, or everything in a chest if the mouse is over its slots (section 8, step 3b) |

- **Always 1:1, and the shape never changes.** 40 slabs stay 40 slabs. It only does what Chipped's workbench already allows, so nothing is gained or lost, and V can change a stack again afterwards.
- **Converted stacks join stacks of the same item,** so five part stacks of patterned stone slabs become one stack of stone slabs.
- **With a toolbox:** Alt+V, then Create's own "Return items to toolbox". From code, that button goes through all 36 inventory slots and stores what matches a compartment, so plain stacks go in without any change to Create.
- The keys themselves add no blocks or items and save nothing in worlds. They can be changed or removed later without risk to the world.

## 2. What "plain" is

Full blocks turn into the vanilla block. Slabs, stairs and vertical slabs turn into the plain one of the same shape: vanilla's or Quark's if there is one, otherwise ours.

158 materials have no plain slab, stairs or vertical slab today, and smooth stone has no stairs. **Decided Dec 21: add them** (475 blocks, `plain-variants-design.md`), because the developer wants to build with them too.

Rejected:
- **A "home pattern"** standing in for plain: not needed with real plain variants.
- **Folding slabs and stairs into full blocks:** it breaks the toolbox workflow, which stores each shape, and crafted stairs lose material (1.5 blocks in, 1 back).

## 3. Finding the plain form

For each group in the loaded `chipped:workbench` recipes, Chipped's and ours:

- An item is plain if it's from neither `chipped` nor `chipped_variants`, or if it's our variant of a parent that isn't Chipped's.
- Exactly one plain item in the group: that's the target. None, or more than one: no target from this group.

Checked against all 277 groups of Chipped 4.0.2 (full blocks and other items; our shapes follow once the plain variants exist):
- **No item has two different targets.** Plain bricks are in two groups, but every item leads to the same plain one.
- Two groups, `special_lantern` and `special_soul_lantern`, have no plain item. Their 8 lanterns are also in the normal lantern groups, which do.
- 85 groups have no variants: doors, trapdoors, carpets, panes, leaves, lanterns, barrels and so on. The same rule works for them.

If a data pack ever gives an item two targets, leave that item alone.

**Not using `PatternGroups` from the branch `chipped-chisel`.** It skips groups without variants and merges lists for the palette. This lookup is smaller, and copying from a paused branch would tie the two features together. Only the server needs it.

**No cache.** The lookup runs at every key press and only looks at groups that contain a wanted item. That takes 1 to 4 ms for 36 different stacks, and about 33 ms the first time after a start (measured Dec 26 on the dev machine). Remembering the answers would risk converting into the wrong item after `/reload`.

## 4. Converting safely (server side)

The client only sends which key was pressed, the open menu's number and, for Shift+V, the slot, as `WorkbenchNetwork.Open` does. The server checks and does everything.

For each selected slot (0 to 35):
1. **Skip** it if there's no target, it's already plain, or the stack has extra data such as a custom name or a barrel's contents.
2. **Skip** it if the target's stack limit is below the stack's count.
3. **Replace the stack in its own slot,** with the same count. This never needs a free slot, so a full inventory works and nothing drops on the ground.

**Alt+V only:** then move the converted stacks into other stacks of the same item, up to the stack limit, lowest slot first (the hotbar is 0 to 8). Stacks that weren't converted may be filled up, but never move. The held stack never moves either; it's filled up first. **With Shift+V every stack stays in its slot** (developer, Dec 26, after trying it: a stack that jumps out of your hand is jarring).

**Refused:**
- Spectators, wrong slot numbers, and messages about a menu that's no longer open.

**In Chipped's workbench** both keys work, but the selected stack is left alone, so the preview and the patterns on screen stay right (developer, Dec 26). It may still be filled up if it's plain. This note first said that the keys must be refused there, because crafting could then overwrite an unrelated stack. That was wrong: converting only ever leaves the plain form or an empty slot behind.

**Left alone:** armor, offhand, the cursor, the 2x2 grid, and the contents of backpacks, toolboxes and machines, because every mod has its own slot rules. Chests and the like can be converted since step 3b (section 8).

**No undo.** Alt+V also converts a patterned stack you wanted to keep. V brings it back, one stack at a time.

**Feedback:** a short sound and a line such as "Converted 7 stacks", only if something changed.

## 5. Keys

- **Two new entries in the controls menu,** both rebindable, also to a mouse button. No binding in the "1.21.1" and "SchmoeCraft - Test" Prism instances uses V with Shift or Alt (read from their `options.txt`).
- **Check the new keys before plain V in screens.** From code: V is registered as "works everywhere" and without a modifier, and NeoForge then also accepts it with Shift or Alt held. Unhandled, Shift+V would open the workbench too.
- **Shift+V aims exactly like V** (decided Dec 21). While playing, that means the main-hand stack.
- **Side effect:** Shift is also sneaking. Sneaking + V opens the workbench today and will convert the held stack instead. It can be rebound.
- **From a toolbox, backpack or machine slot,** Shift+V does what V does: a normal shift-click into your inventory, then it converts the stack that arrived. In a chest, the stack is converted in its slot (section 8, step 3b). Output slots are ignored. Reuse `WorkbenchNetwork.moveToInventory`.
- **Alt, not Ctrl, for "everything".** Ctrl is the default sprint key, so pressing V while sprinting would convert the whole inventory.
- Text fields keep their typing, with the same check `WorkbenchHotkey` uses.
- The creative inventory: Shift+V finds the slot by the stack itself, as `WorkbenchHotkey.inventorySlot` does.

## 6. Plan

Small: two or three new classes, two keys, one message. No mixins, no Create code, no generated files except the language file.

| # | Step | Check |
|---|---|---|
| 0 | Plain variants (`plain-variants-design.md`) | |
| 1 | `tidy/PlainForms`: the lookup. | Test: every Chipped item and every variant in the workbench has exactly one target, of the same shape, and targets have none themselves. Compare with groups read directly from the recipes, not through `PlainForms` |
| 2 | `tidy/Tidy` (converting and merging) and `tidy/TidyNetwork` (the message) | Tests below |
| 3 | `client/tidy/TidyKeys`, names in `VariantLangProvider`, `runData` | **First try in game:** both keys, then with a toolbox |
| 4 | Planted bugs, `./gradlew build`, `runGameTestServer` with and without Create, README | |
| 5 | Release as 1.1.0, together with the plain variants, with `docs/releasing.md` | On the server **and** every client: both sides must know the new message |

**Tests for step 2,** built on the scene in `HotkeyTests`, each through the real network code. Compare the number of items per group and shape before and after:
- one stack, from the inventory, from a chest and from the hand; everything; a completely full inventory; nothing to convert;
- several patterns merging, also across the limit of 64, and into a stack that was already plain;
- one of each shape, checking that shapes never mix;
- renamed stacks, and a barrel with contents;
- items on the cursor, in the 2x2 grid, in the offhand and in an open chest stay the same;
- workbench open, spectator, wrong slots, an old menu number.

**Planted bugs,** one per run: lose the rest when merging past 64; merge a stack into itself; ignore extra data; allow it in the workbench; swap slab and stairs targets; include the offhand.

**Only testable in game:** the keys themselves, also while sneaking, the creative inventory, Alt+V followed by "Return items", and backpack screens.

**Later, only if play shows a need:** running the same code from Create's "Return items" button (option A), keeping chosen slots out of Alt+V.

## 7. Decisions (developer, Dec 21)

1. **Shift+V** converts one stack, aimed the same way as V.
2. **Alt+V** converts everything Chipped, doors, trapdoors, carpets and lanterns included.

## 8. Progress

**Step 1: built (Dec 26, 2026).** `tidy/PlainForms`, not connected to any key yet. Tests in `TidyTests`:
- `plainForms` compares all 23,730 patterned items in the workbench with their base block in `variants.json` and what that block is crafted into, or with Chipped's own groups for doors, carpets and the like. Every one has exactly one plain form, of the same shape.
- `plainFormsUnclear` uses made-up groups, because Chipped has no item with two different plain forms.

**Step 2: built (Dec 26, 2026).** `tidy/Tidy` converts and joins stacks, `tidy/TidyNetwork` has the two messages. No key sends them yet, and their texts get their names in step 3. Details that weren't in the design:
- **From a chest,** a stack is only moved if it can be converted. If it arrives in several stacks, all of them are converted, also the part that was already in your inventory.
- Every message about a menu that isn't open anymore is refused, also for your own inventory.
- Tests in `TidyInventoryTests`: 42 cases that say exactly what must be in every slot afterwards, and 500 random inventories. The simulated player moved to `Scene`, shared with `HotkeyTests`.
- `moveToInventory`, which the live V key uses, now returns all slots a stack arrived in. V still uses the one that received the most; that has its own test case now.

**Step 3: built and tried in game by the developer (Dec 26, 2026).** All three keys are in `client/Hotkeys`; `WorkbenchHotkey` only selects the stack in the workbench now.
- **Good in game:** both keys in the inventory, from a chest and in the hand; V as before; the creative inventory; swapped key bindings.
- **Changed afterwards,** and tried in game together with step 3b: stacks that stay in place, and the keys in the workbench (both in section 4).
- **Creative mode:** with an item tab open, the client ignores normal updates for the main inventory. The server sends creative players those slots directly.
- **Most specific key first:** in screens, a key without a modifier also counts as pressed while Shift is held. `Hotkeys.find` prefers the key that asks for the modifier.
- **Known limits, accepted by the developer:** the message is drawn under an open screen. Left Alt is also Create's "Access Nearby Toolboxes", so near a toolbox Left Alt+V opens Create's wheel instead. From code, it works with Right Alt or with the inventory open.
- **Easier testing:** a command block that gives a chest with test items (`tools/test-kit.txt`). EMI finds the variants with "Index Source: Creative + Registered".

**Step 3b: converting inside chests, built and tried in game by the developer (Dec 26, 2026).** They expected it when trying step 3 and want it in 1.1.0.
- **Good in game:** both keys in a chest, double chest, barrel and shulker box; still plain after reopening the world; the held stack; the workbench's preview and patterns; both keys with a toolbox open. Ender chests are only covered by the menu check, not tried.
- **Alt+V with the mouse over a chest's slots** converts the chest's contents, and they stay in the chest. Anywhere else it converts your own inventory. Never both, so a chest isn't changed by accident.
- **Shift+V on a chest stack** converts it in its slot, so it also works with a full inventory.
- **Where:** chests, double chests, barrels, ender chests and shulker boxes, and other mods' chests that use the game's own chest menu. `TidyNetwork.isChest` accepts exactly the two vanilla menu classes: Quark's shulker box opened inside the inventory builds on one of them, but is stored in an item.
- **Everything else** (machines, backpacks, toolboxes) keeps the old behavior: Shift+V brings the stack to you first, and Alt+V converts your own inventory.
- Tests: `tidyChest`, with a double chest and a real barrel that must be marked for saving; half of the random rounds use a chest.
- **On a server,** anyone who can open a chest can convert its contents. There's no undo.

**Step 4: checks and documentation, done (Dec 26, 2026).**
- All 46 tests pass, with and without Create, and the jar builds.
- **Planted bugs, 15 of 15 caught** (`tools/planted-bugs.mjs`, runs 4 to 6). Two counted as missed at first: they shared a run with too many others, and a test only shows 8 examples. Regrouped and run again.
- **Tried on a dedicated server by the developer (Dec 26),** with the full pack: both keys in the inventory, a chest, an ender chest and the hand.
- **Not tried in game:** other mods' chests, and Right Alt near a toolbox.
