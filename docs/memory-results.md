# Memory cost of the mod, by part

**Measured before the version 1 features** (5,341 parents, no stored direction). The split between the parts still holds roughly; for current totals see CLAUDE.md, Phase 5.

Measured Dec 19, 2026, overnight. Dev setup at pack versions with Distant Horizons (DH), EMI, Sodium, FerriteCore and ModernFix, our **built jar**, a dedicated server on a flat world and one client. Four versions of the jar, two runs each. No run failed.

## Memory, average of two runs (MB)

| | Server, nobody online | Client, title screen | Client, in a world |
|---|---|---|---|
| Full mod | 492 | 676 | 852 |
| Without stairs → block recipes | 484 | 673 | 839 |
| Without any of our recipes | 437 | 659 | 764 |
| Without our blocks and recipes | 252 | 395 | 487 |

Large number arrays are left out: they're mostly DH's and vary by tens of MB between runs. About 4-6 MB of them are ours, so the totals below are slightly low.

## What each part costs (MB)

| | Server | Client, in a world |
|---|---|---|
| **Whole mod** | **241** | **365** |
| Blocks, items, models, loot, tags, names | 185 | 277 |
| All our recipes, with EMI's copies | 56 | 88 |
| of which stairs → block | 9 | 13 |

- Repeat runs differ by at most 1 MB on the idle server, 2 MB at the title screen, and 10 MB in a world.
- Server readings with a player online are left out of the table. Without our mod, the two runs differed by 34 MB.

## EMI

| | Until EMI says it's loaded | Second round of work after that |
|---|---|---|
| Full mod | 22 and 28 s | 28 and 30 s |
| Without stairs → block | 18 and 18 s | 21 and 25 s |
| Without any of our recipes | 2 and 2 s | 0.2 s |

## What this means

- **Blocks are the main cost, not recipes:** about three quarters, on both sides.
- **Cutting stairs → block saves little memory** (13 MB client, 9 MB server). Its main benefit is EMI being ready several seconds sooner.
- **Recipes are what make EMI slow:** nearly all of its loading time here comes from ours.
- **Block states** (every combination of a block's properties) take about 74 MB on each side, counting only the three object types that clearly belong to them. Stairs are 83% of our states, so about 61 MB of that.

## Not explained

The full pack showed +620 MB in singleplayer (one run each). These numbers can't simply be added up to compare: singleplayer holds the blocks once, not twice. The 620 also includes the number arrays left out here, and other pack mods that may keep data per block or recipe. Only a test in the full pack can split it.

## Estimate for steps (not measured)

Steps were dropped on Dec 19, 2026. Kept for the record.

5,341 blocks with 24 states each, and about 14,300 recipes if they follow the vertical slab pattern: roughly **+100 MB on a client in a world and +30 MB on the server**, with EMI loading slower in proportion to the recipes. Based on the vertical slab measurement in `phase3-design.md`, plus the extra states and EMI's share from this test.

## How it was done

A small separate test project loads the built jar; a driver mod joins the server, waits for EMI's log line "Baked recipes after reload", and closes the game. Memory is the total of `jcmd <pid> GC.class_histogram`, repeated until two readings agree within 1%. Every wait has a time limit, and each game ends itself after 20 minutes. DH's update screen appeared as the first screen in some runs and not in others, so never wait for the title screen.
