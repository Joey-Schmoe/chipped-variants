# THIS MOD WAS WRITTEN ENTIRELY BY AI

I just needed stair and slab variants for Chipped blocks that played nice with LOD mods.

# Chipped Variants

A NeoForge 1.21.1 mod that adds slab, stair and vertical-slab variants of
[Chipped](https://modrinth.com/mod/chipped) blocks, with working Athena connected
textures and Distant Horizons LODs. It also adds a hotkey that opens a crafting
menu for the item under the mouse cursor.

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
- Vertical slabs place like Quark's, plus one addition: click near the left or right edge of a
  wall to place the slab on that side, sticking out from the wall.
- Sneak while placing a log or pillar variant to turn its grain lengthwise along the piece.
- Press V (rebindable) over an item in an inventory, or with it in your hand, to open Chipped's
  workbench for it and change its pattern.
- Recipes: the crafting table for every shape, and the stonecutter for stone-like blocks.

**Status:** version 1.0.1. Removing the mod from a world deletes every block it
added.

## Requirements

- Minecraft 1.21.1 with NeoForge 21.1.265 or newer.
- Chipped 4.0.2 with Resourceful Lib, and Athena on the client.
- Quark 4.1-490 or newer, with Zeta.
- Create 6.0.10 is optional. With it, double vertical slabs cost the right number of items in schematics.

The server and every client need the mod. Turn off Quark's "Automatic Recipe Unlock": with this
mod's 39,400 recipes it makes every player's save file several megabytes larger.

## Credits

- [ChippedExtras](https://github.com/puredoom/ChippedExtras) by puredoom:
  design reference for discovering Chipped blocks and generating variants.
- [Create](https://github.com/Creators-of-Create/Create) (MIT): the
  wrapper-model and appearance approach is adapted from Create's copycat blocks.
- Chipped and Athena by Terrarium Earth. Used as dependencies only; no code or
  assets are copied.

## License

MIT, see [LICENSE](LICENSE).
