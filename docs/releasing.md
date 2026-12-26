# Releasing an update

How 1.0.1 went out (Dec 21, 2026), written so the next release can repeat it. The pack repo (SchmoeCraft) is the developer's own learning project: they make the pack changes themselves, and the AI only reads and checks it.

Every released block ID and stored value is permanent (CLAUDE.md, section 7). A fix is always a new version; a released jar is never replaced.

---

## 1. In this repo

0. **Merge the feature branch into `main`.** For 1.1.0 that's `tidy-keys`, which contains `plain-variants`.
1. **Bump `mod_version`** in `gradle.properties`, and update the README's status line. Without the bump the jar gets the old version's name and number.
2. **Update the docs in the same commit:** a `docs/history.md` entry (what changed, test results), and CLAUDE.md section 10. The tag fixes this commit forever, so its docs should be right.
3. **Pull before pushing.** The developer sometimes fixes small things on GitHub's website (1.0.1: a README typo). If the push is rejected, `git fetch`, look at what's new, then `git rebase origin/main` for unpushed commits. Never force-push.
4. **Push `main`** and wait for GitHub's 4 jobs: jar build, tests with and without Create, generated files up to date. Without the `gh` tool, the public API shows them: `https://api.github.com/repos/Joey-Schmoe/chipped-variants/actions/runs?branch=main`.
5. **Build and test locally, one Gradle run at a time:** `./gradlew build`, `./gradlew runGameTestServer`, `./gradlew runGameTestServer -PwithoutCreate`. Check the jar itself: its version (`META-INF/neoforge.mods.toml`) and its size and SHA-256.
6. **Tag** the tested commit as `vX.Y.Z` (a lightweight tag, like `v1.0.0` and `v1.0.1`) and push the tag.
7. **GitHub release** (the developer, on the website, as long as `gh` isn't installed): pick the tag, upload the jar from `build/libs` (not an older one from the same folder), paste the release notes.
8. **Bump `mod_version` again before the next build.** Every build overwrites the jar with the current version's name. After 1.0.1 this happened: the `chipped_variants-1.0.1.jar` left in `build/libs` is not the released file (43,583,325 bytes instead of 43,583,304). For a released jar, always download it from GitHub.

## 2. The pack branch (the developer)

1. In the pack repo, a branch such as `variants-1.0.1-update`. `packwiz url add` with the release jar's download link, then `packwiz refresh`.
   - `packwiz url add` takes the mod's display name from the command: 1.0.1 changed it from "Chipped Variants" to "chipped-variants". Harmless; fix the `name =` line by hand if wanted.
2. Commit and push the branch: the test server and test client install from GitHub, not from the local folder.

**Checks the AI can do without changing the pack repo:** `hash` in `mods/chipped-variants.pw.toml` equals the jar's SHA-256; `index.toml` holds the `.pw.toml`'s hash and `pack.toml` holds `index.toml`'s (`sha256sum`); the download link answers with the jar's size; the branch's `pack.toml` is reachable at `https://raw.githubusercontent.com/Joey-Schmoe/SchmoeCraft/<branch>/pack.toml`.

## 3. Test server with a copy of the world

The developer stops the live server and saves a copy of the world folder (1.0.1: a `.7z` of `schmoecraft/` on the Desktop). Test that archive with `7z t` before relying on it. Everything else goes in a temporary folder and is deleted afterwards.

1. **NeoForge server** at the pack's version (`[versions] neoforge` in `pack.toml`; 21.1.265 for 1.0.1): download `neoforge-<version>-installer.jar` from `https://maven.neoforged.net/releases/net/neoforged/neoforge/<version>/` and run `java -jar <installer> --install-server .` in the server folder. Java 21: `C:/Program Files/Java/jdk-21.0.12.1/bin/java`.
2. **The pack's server side:** copy `packwiz-installer-bootstrap.jar` and `packwiz-installer.jar` from the test instance (below), then in the server folder: `java -jar packwiz-installer-bootstrap.jar -g -s server <branch pack.toml URL>`. 1.0.1: 98 mods.
3. **Memory: 12 GB** (decided by the developer). Add `-Xmx12G` on its own line in `user_jvm_args.txt`. **The file has no line break at its end:** appending with `>>` glues the setting onto the last comment line, where Java ignores it. Check the real limit while it runs: `jcmd <pid> VM.flags`, look for `MaxHeapSize=12884901888`.
4. **The world:** unpack a copy into the server folder (`7z x <archive> -o<server folder>`); never work in the archive itself.
5. **`server.properties`:** `level-name=schmoecraft` (the folder's name), `online-mode=true`, port 25565. The game fills in the rest with defaults, so difficulty is "easy" here, possibly unlike the live server. Only the copy is affected.
6. **`eula.txt`:** `eula=true` only after the developer accepts Minecraft's EULA for that server.
7. **Start it so that it can be stopped cleanly:** run Java directly, not `run.bat` (it ends in `pause`), with its console fed from a file:
   `tail -f console-in.txt | java @user_jvm_args.txt @libraries/net/neoforged/neoforge/<version>/win_args.txt nogui > console-out.log`
   `echo stop >> console-in.txt` saves and stops it; one more line into the file lets `tail` exit. Use a new file for the next start.

**Test client:** Prism's instance "SchmoeCraft - Test" (`%APPDATA%/PrismLauncher/instances/SchmoeCraft - Test/minecraft`, 8 GB). Update it, with Prism closed: in that folder, `java -jar packwiz-installer-bootstrap.jar -g -s client <branch pack.toml URL>`. It replaces any config whose pack copy changed since its last update. The developer joins `localhost`.

## 4. What to check

**In the server log, every start:**
- "Registering 17245 variant blocks" (1.0.1 had 16770);
- "Registered 140 vertical slab variants" (Vertical Slabs Everywhere): if it goes down, placed slabs were deleted;
- "All 17245 variant loot tables are loaded" (1.0.1 had 16770);
- no "is corrupted", and no WARN or ERROR line from `chippedvariants`.

**Known errors from other mods, harmless** (19 ERROR lines with 1.0.1, the same on every start). Anything beyond these deserves a look:
- an unknown block `copycats:copycat_slab` (a leftover of Copycats+, removed Dec 17; the game uses air in its place);
- 16 loot tables of Create: Connected's dye depot items, and one Create Deco recipe (`placard`);
- one `RuntimeDistCleaner` error: some mod tried to load client code (`ClientLevel`) on the server and was blocked. Not ours: the game-test server, which runs our mod without the rest of the pack, has none.

**In game (the developer):** existing variants from the live world look right; the new feature works; place sample blocks. Then `stop`, start again, check the log lines again, and the developer checks that the samples survived.

**Extra for 1.1.0:**
- **Memory,** on the server and in the full pack: 475 more blocks, and 69,120 more block states for the turnable stairs. So far only the states were measured, on a client at the title screen (17 MB).
- Glazed terracotta and concrete stairs that were placed with 1.0.x look the same as before.
- Shift+V and Alt+V while connected to the server, in the inventory and in a chest. So far they were only tried in a single-player world.

## 5. Go-live

1. Back up the live world with the server stopped (1.0.1: the archive from step 3, kept on a second backup server).
2. The developer merges the pack branch into `main` and pushes. **Pushing is the go-live:** the server and players follow GitHub's `main`.
   - The pack repo has `merge.ff=false`, so a merge always makes a merge commit and opens an editor for its message. `git merge <branch> -m "..."` skips the editor.
3. After the live server starts: the same log checks as in section 4.
4. In this repo: the go-live commit (CLAUDE.md section 10 and section 7, `docs/history.md`).
5. Delete the temporary test server.
