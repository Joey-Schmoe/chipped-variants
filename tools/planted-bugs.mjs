// Checks the automatic tests: plants bugs in a copy of the project and looks whether the tests notice.
//
//   node tools/planted-bugs.mjs <folder for the copy> [number of the run]
//
// Works on a copy, never on the project itself, and makes it if it isn't there yet. The copy includes changes
// that aren't committed; run "git add -N <file>" first for a new file. One test server at a time.
//
// Each run has several bugs at once, because starting the game takes longer than the tests. That's only fair if
// they can't hide each other, so a bug counts as caught only if the test meant for it fails AND the message names
// it. A test shows 8 examples of what it found: bugs that make one test find more than that need separate runs.
//
// When to add one: when a rule or its test is new or changed. Pick the mistake that would hurt most if it went
// unnoticed (a block lost from worlds, items made from nothing, a live block changing), not as many as possible.
// Bugs that stop applying to the code make the script stop, so remove or update them.

import { execFileSync, spawnSync } from 'node:child_process';
import { existsSync, mkdirSync, readFileSync, writeFileSync, rmSync } from 'node:fs';
import path from 'node:path';

const JAVA = 'src/main/java/io/github/joeyschmoe/chippedvariants/';
const DATA = 'src/generated/resources/data/';
const OURS = DATA + 'chipped_variants/';

const project = path.resolve(import.meta.dirname, '..');
const copy = process.argv[2] && path.resolve(process.argv[2]);
const marker = copy && path.join(copy, '.git', 'planted-bugs-copy');

const read = file => readFileSync(path.join(copy, file), 'utf8');
const write = (file, text) => {
    mkdirSync(path.dirname(path.join(copy, file)), { recursive: true });
    writeFileSync(path.join(copy, file), text);
};
/** Replaces text that must be there exactly once. */
const replace = (file, from, to) => {
    const parts = read(file).replaceAll('\r\n', '\n').split(from);
    if (parts.length !== 2) throw new Error(`${file} has "${from}" ${parts.length - 1} times, not once`);
    write(file, parts.join(to));
};
const editJson = (file, change) => {
    const json = JSON.parse(read(file));
    change(json);
    write(file, JSON.stringify(json, null, 2));
};
const silkTouchOnly = { condition: 'minecraft:match_tool', predicate: { predicates: {
    'minecraft:enchantments': [{ enchantments: 'minecraft:silk_touch', levels: { min: 1 } }] } } };

// name, what to change, and per test that must fail: a text its message must contain.
const RUNS = [
    [
        ['Glass stairs drop without Silk Touch',
            () => editJson(OURS + 'loot_table/blocks/minecraft_glass_stairs.json', t => delete t.pools[0].conditions),
            { drops: 'minecraft_glass_stairs' }],
        ['Patterned glass, live on the server, suddenly needs Silk Touch',
            () => editJson(OURS + 'loot_table/blocks/chipped_arched_blue_stained_glass_pillar_stairs.json', t => { t.pools[0].conditions = [silkTouchOnly]; }),
            { drops: 'chipped_arched_blue_stained_glass_pillar_stairs' }],
        ['Double vertical slab drops one',
            () => editJson(OURS + 'loot_table/blocks/minecraft_dirt_vertical_slab.json', t => { t.pools[0].entries[0].functions.shift(); }),
            { drops: 'minecraft_dirt_vertical_slab', schematiccost: 'minecraft_dirt_vertical_slab' }],
        ['Piglins ignore gold stairs',
            () => editJson(DATA + 'minecraft/tags/block/guarded_by_piglins.json', t => { t.values = t.values.filter(v => !v.endsWith('gold_block_stairs') || v.includes('raw')); }),
            { tags: 'minecraft_gold_block_stairs as a block' }],
        ['A log slab counts as a log: 4 planks from half a log',
            () => write(DATA + 'minecraft/tags/item/logs.json', '{"values": ["chipped_variants:minecraft_oak_log_slab"]}'),
            { tags: 'minecraft_oak_log_slab as an item', fuel: 'minecraft_oak_log_slab' }],
        ['Snow slabs take over the recipe of snow layers',
            () => write(OURS + 'recipe/minecraft_snow_block_slab_row.json', JSON.stringify({ type: 'minecraft:crafting_shaped', category: 'building',
                key: { '#': { item: 'minecraft:snow_block' } }, pattern: ['###'], result: { count: 6, id: 'chipped_variants:minecraft_snow_block_slab' } })),
            { crafting: '### of minecraft:snow_block' }],
        ['The stonecutter makes two stairs from one block',
            () => editJson(OURS + 'recipe/minecraft_amethyst_block_stairs_from_amethyst_block_stonecutting.json', r => { r.result.count = 2; }),
            { stonecutter: 'minecraft_amethyst_block_stairs' }],
        ['A second plain item in a workbench group',
            () => editJson(OURS + 'recipe/workbench/slab.json', r => { r.ingredients[0].push({ item: 'minecraft:oak_slab' }); }),
            { workbenchgroups: 'has plain items' }],
        ['Faces between ice variants stay visible',
            () => replace(JAVA + 'variant/FaceHiding.java', 'if (parent != parentOf(neighbor)) return false;',
                'if (parent != parentOf(neighbor) || parent == net.minecraft.world.level.block.Blocks.ICE) return false;'),
            { hiddenfaces: 'minecraft_ice_' }],
        ['Magma stairs don\'t hurt',
            () => replace(JAVA + 'variant/VariantStairBlock.java', 'parent.stepOn(level, pos, parent.defaultBlockState(), entity);', ''),
            { behaveslikefullblock: 'minecraft_magma_block_stairs' }],
    ],
    [
        ['A block disappears from the list',
            () => replace('src/discovery/resources/chipped_variants/variants.json', '"minecraft:clay": ["slab", "stairs", "vertical_slab"]', '"minecraft:clay": ["slab", "vertical_slab"]'),
            { releasedblocksstillexist: 'gone: chipped_variants:minecraft_clay_stairs', registration: 'naming scheme' }],
        ['A second smooth stone slab, next to vanilla\'s',
            () => replace('src/discovery/resources/chipped_variants/variants.json', '"minecraft:smooth_stone": ["stairs"]', '"minecraft:smooth_stone": ["slab", "stairs"]'),
            { releasedblocksstillexist: 'Not in released_ids.txt: minecraft_smooth_stone_slab' }],
        // Not in run 1: there the 3-in-a-row recipe is back, and with it Quark's way back to a block.
        ['Snow slabs can\'t become a block again',
            () => rmSync(path.join(copy, OURS + 'recipe/minecraft_snow_block_slab_revert.json')),
            { crafting: '#/# of chipped_variants:minecraft_snow_block_slab' }],
        ['Patterned magma, live on the server, suddenly hurts',
            () => replace(JAVA + 'variant/VariantSlabBlock.java', 'parent.stepOn(level, pos, parent.defaultBlockState(), entity);',
                '(parent.toString().contains("magma") ? net.minecraft.world.level.block.Blocks.MAGMA_BLOCK : parent).stepOn(level, pos, parent.defaultBlockState(), entity);'),
            { behaveslikefullblock: 'chipped_' }],
    ],
    [
        ['Stairs placed before 1.1.0 turn their pattern when the world loads',
            () => replace(JAVA + 'variant/PatternState.java', 'state = state.setValue(TURN, 0);', 'state = state.setValue(TURN, 1);'),
            { patterninoldstairs: 'Saved ', patternproperties: 'has a turned pattern' }],
        ['Sneaking turns the pattern to the wrong side',
            () => replace(JAVA + 'variant/PatternState.java', 'if (distance <= -WallZones.FIN_FROM) return 1;', 'if (distance <= -WallZones.FIN_FROM) return 3;'),
            { patternturnedstairs: 'while sneaking the pattern looks' }],
        ['A mirrored schematic keeps the turn as it was',
            () => replace(JAVA + 'variant/PatternState.java', '(4 - state.getValue(TURN)) % 4', 'state.getValue(TURN)'),
            { patternturning: ' mirrored ' }],
        ['The part of a glass face behind a slab stays visible',
            () => replace(JAVA + 'variant/FaceHiding.java', 'return isFullBlock(neighbor) && isSameGlass', 'return !isFullBlock(neighbor) && isSameGlass'),
            { hiddenfaces: 'glass' }],
    ],
    [
        ['Tidying turns patterned amethyst slabs into full blocks',
            () => editJson(OURS + 'recipe/workbench/slab.json', r => {
                for (const group of r.ingredients) for (const entry of group) {
                    if (entry.item === 'chipped_variants:minecraft_amethyst_block_slab') entry.item = 'minecraft:amethyst_block';
                }
            }),
            { plainforms: 'becomes minecraft:amethyst_block, not chipped_variants:minecraft_amethyst_block_slab', workbenchgroups: 'amethyst' }],
        ['Tidying picks one of two different plain forms',
            () => replace(JAVA + 'tidy/PlainForms.java', 'plainForms.keySet().removeAll(unclear);', ''),
            { plainformsunclear: 'has one clear plain form' }],
        ['Tidying makes stacks that are too big',
            () => replace(JAVA + 'tidy/Tidy.java', '\n                && stack.getCount() <= new ItemStack(plain).getMaxStackSize()', ''),
            { tidyrefused: 'plain form with smaller stacks' }],
    ],
    [
        ['Tidying empties barrels and removes names',
            () => replace(JAVA + 'tidy/Tidy.java', ' && stack.isComponentsPatchEmpty()', ''),
            { tidyeverything: 'extra data', tidyrefused: 'chest, renamed' }],
        ['Tidying changes the stack that is selected in Chipped\'s workbench',
            () => replace(JAVA + 'tidy/TidyNetwork.java', 'getItem(slot) == menu.selectedStack()', 'getItem(slot) == null'),
            { tidyworkbench: 'selected, that stack' }],
        ['In creative mode the screen keeps showing the old stacks',
            () => replace(JAVA + 'tidy/TidyNetwork.java', 'player.isCreative()', 'player.isSpectator()'),
            { tidycreative: 'inventory afterwards' }],
        ['Tidying reaches armor and offhand',
            () => replace(JAVA + 'tidy/Tidy.java', '? Inventory.INVENTORY_SIZE :', '? Inventory.SLOT_OFFHAND + 1 :'),
            { tidyrefused: 'wrong slot 40' }],
        ['Tidying a chest stack converts only part of it',
            () => replace(JAVA + 'tidy/TidyNetwork.java', 'WorkbenchNetwork.moveToInventory(player, message.slot())', 'WorkbenchNetwork.moveToInventory(player, message.slot()).stream().limit(1).toList()'),
            { tidystack: 'arrives in two stacks' }],
        ['A chest loses items when stacks join',
            () => replace(JAVA + 'tidy/Tidy.java', 'container.setItem(to, target);', 'if (!(container instanceof Inventory)) target.shrink(moved);'),
            { tidychest: 'The barrel holds' }],
    ],
    [
        ['Joining stacks loses what doesn\'t fit',
            () => replace(JAVA + 'tidy/Tidy.java', 'stack.shrink(moved);', 'stack.setCount(0);'),
            { tidyeverything: 'two patterns, over 64', tidyrandom: 'items before' }],
        ['Tidying everything takes the stack out of the player\'s hand',
            () => replace(JAVA + 'tidy/Tidy.java', 'if (slot == held) continue;', ''),
            { tidyeverything: 'the held stack stays and is filled first' }],
        ['The workbench opens with the smaller part of a chest stack',
            () => replace(JAVA + 'workbench/WorkbenchNetwork.java', '-gained[i]', 'gained[i]'),
            { hotkey: 'arrives in two stacks' }],
        ['Tidying changes a chest that is too far away',
            () => replace(JAVA + 'tidy/TidyNetwork.java', 'if (!player.containerMenu.stillValid(player)) return;', ''),
            { tidyrefused: 'chest, too far away' }],
        ['Tidying changes the contents of machines and other mods\' storage',
            () => replace(JAVA + 'tidy/TidyNetwork.java', 'return menu.getClass() == ChestMenu.class', 'return menu instanceof net.minecraft.world.inventory.DispenserMenu || menu.getClass() == ChestMenu.class'),
            { tidyrefused: 'everything in a dispenser' }],
    ],
];

const git = (folder, ...args) => execFileSync('git', ['-C', folder, ...args], { encoding: 'utf8', maxBuffer: 1 << 30, stdio: ['ignore', 'pipe', 'ignore'] });

function prepareCopy() {
    if (!existsSync(copy)) {
        execFileSync('git', ['clone', '-q', '--local', '-c', 'core.longpaths=true', project, copy]);
        writeFileSync(marker, 'Made by tools/planted-bugs.mjs. It resets everything in this folder.\n');
    }
    // This throws changes away, so never do it in a folder that this script didn't make.
    if (!existsSync(marker)) throw new Error(copy + ' was not made by this script');
    git(copy, 'fetch', '-q', 'origin');
    git(copy, 'reset', '-q', '--hard', git(project, 'rev-parse', 'HEAD').trim());
    git(copy, 'clean', '-fdq', 'src');
    const changes = git(project, 'diff', '--binary', 'HEAD', '--', 'src', 'build.gradle', 'gradle.properties');
    if (changes) execFileSync('git', ['-C', copy, 'apply', '--whitespace=nowarn', '-'], { input: changes, maxBuffer: 1 << 30 });
}

if (!copy) throw new Error('Say where the copy should go');
let missed = 0;
for (const [i, bugs] of RUNS.entries()) {
    if (process.argv[3] && Number(process.argv[3]) !== i + 1) continue;
    prepareCopy();
    for (const [, plant] of bugs) plant();
    const gradle = process.platform === 'win32' ? '.\\gradlew.bat' : './gradlew';
    const result = spawnSync(gradle + ' runGameTestServer --console=plain', { cwd: copy, shell: true, encoding: 'utf8', maxBuffer: 1 << 30 });
    const log = result.stdout + result.stderr;
    mkdirSync(path.join(copy, 'build'), { recursive: true });
    writeFileSync(path.join(copy, 'build', `planted-bugs-${i + 1}.log`), log);
    const failures = new Map([...log.matchAll(/LogTestReporter\]: (\S+) failed at [^!]*! (.*)/g)].map(m => [m[1], m[2]]));
    const ran = log.includes('GAME TESTS COMPLETE');
    console.log(`Run ${i + 1}: ${ran ? failures.size + ' tests failed: ' + [...failures.keys()].join(', ') : 'THE TESTS DID NOT RUN, see the log'}`);
    const expected = new Set();
    for (const [name, , tests] of bugs) {
        for (const [test, text] of Object.entries(tests)) {
            expected.add(test);
            const caught = failures.get(test)?.includes(text) ?? false;
            if (!caught) missed++;
            console.log(`  ${caught ? 'caught' : 'MISSED'}  ${name} (${test})${caught ? '' : ': ' + (failures.get(test) ?? 'passed').slice(0, 600)}`);
        }
    }
    const others = [...failures.keys()].filter(test => !expected.has(test));
    if (others.length) console.log('  also failed: ' + others.map(test => test + ': ' + failures.get(test).slice(0, 200)).join('\n    '));
}
console.log(missed ? missed + ' MISSED' : 'All caught');
process.exit(missed ? 1 : 0);
