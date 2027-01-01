# THIS MOD WAS WRITTEN ENTIRELY BY AI

I just needed stair and slab variants for Chipped blocks that played nice with LOD mods.

# Chipped Variants

A NeoForge 1.21.1 mod that adds slab, stair and vertical-slab variants of
[Chipped](https://modrinth.com/mod/chipped) blocks, with working Athena connected
textures and Distant Horizons LODs. It also adds hotkeys that open a crafting menu
for the item under the mouse cursor, or turn patterned blocks back into plain ones.

> **Personal, unsupported project.** Made for the SchmoeCraft modpack. It is
> not affiliated with Chipped, ChippedExtras or their authors. It is not
> published on CurseForge or Modrinth, and there's no support or issue
> tracking for other users.

## All code in this project was written by AI

**Every line of code in this mod was written by an AI: Claude, made by Anthropic, used through
Claude Code.** That includes the mod itself, the code that generates its data files, the build
setup and the automatic tests. The documentation, this README included, was also written by AI.

- **No independent code review:** no experienced programmer has checked the code. It has been
  checked with automatic tests, which the AI also wrote, and by play-testing.

Keep this in mind before you use the mod in a world you care about, or reuse its code.

## What it does

- Adds a slab, stairs and a vertical slab for 5,590 Chipped blocks. They connect to their full
  blocks and keep the direction of turned patterns, such as logs.
- Adds the same shapes for the plain vanilla blocks behind them, where neither vanilla nor Quark
  has them: 475 slabs, stairs and vertical slabs, for example of amethyst, concrete, wool and logs.
- Vertical slabs place like Quark's, plus one addition: click near the left or right edge of a
  wall to place the slab on that side, sticking out from the wall. A separate mod,
  [Vertical Slab Zones](https://github.com/Joey-Schmoe/vertical-slab-zones), does the same for
  Quark's own.
- Sneak while placing a log or pillar variant to turn its grain lengthwise along the piece.
- Sneak while placing glazed terracotta or concrete stairs to turn their pattern. Clicking near
  the left or right edge, or in the middle, chooses the direction.
- Recipes: the crafting table for every shape, and the stonecutter for stone-like blocks.

### Keys

V and Shift+V work on the item under the mouse in an inventory, or on the one in your hand. All three
keys can be changed in the controls menu.

| Key | What it does |
|---|---|
| V | Opens Chipped's workbench for the item, to change its pattern |
| Shift+V | Turns that stack into its plain form, for example patterned stone slabs into stone slabs |
| Alt+V | Does that with your whole inventory, or with everything in a chest, barrel or shulker box if the mouse is over its slots |

- Turning into plain is always 1:1 and keeps the shape. There's no undo. Items with a custom name or
  contents are left alone.
- With Create, holding Left Alt near a toolbox opens Create's toolbox wheel, and Alt+V does nothing.
  Open your inventory first.

**Status:** version 1.1.0. Removing the mod from a world deletes every block it
added.

## Requirements

- Minecraft 1.21.1 with NeoForge 21.1.265 or newer.
- Chipped 4.0.2 with Resourceful Lib, and Athena on the client.
- Quark 4.1-490 or newer, with Zeta.
- Create 6.0.10 is optional. With it, double vertical slabs cost the right number of items in schematics.

The server and every client need the mod. Turn off Quark's "Automatic Recipe Unlock": with this
mod's 40,400 recipes it makes every player's save file several megabytes larger.

## Credits

- [ChippedExtras](https://github.com/puredoom/ChippedExtras) by puredoom:
  design reference for discovering Chipped blocks and generating variants.
- [Create](https://github.com/Creators-of-Create/Create) (MIT): the
  wrapper-model and appearance approach is adapted from Create's copycat blocks.
- Chipped and Athena by Terrarium Earth. Used as dependencies only; no code or
  assets are copied.

## License

MIT, see [LICENSE](LICENSE).
