WINTERCROWN - SOURCE PROJECT
Target: Paper 1.21.11 / Java 21

IMPORTANT
This ZIP contains the plugin source project, not a compiled .jar. The build environment used to prepare this package cannot reach the Paper Maven repository, so it could not compile the jar here. A GitHub Actions workflow is included to build it online.

FEATURES
- One tagged Diamond Helmet Crown with Protection IV and Unbreakable.
- Strength II while the Crown is worn in the helmet slot; removed promptly when unequipped.
- King's Wrath: nearest player within 20 blocks takes 8 damage (4 hearts), a visual lightning strike, and 2 seconds of Slowness. 30-second cooldown.
- Royal Guard: Resistance IV + Slowness VI for 5 seconds. 90-second cooldown.
- King's Vision: privately shows Glowing outlines of all players within 30 blocks to the Crown wearer for 5 seconds. 60-second cooldown.
- Crown normally drops on death; special handling also drops it if keepInventory is enabled.
- Pickup announcement, admin give/remove commands, and current King command.

COMMANDS
/crown give <player>  (OP / wintercrown.admin)
/crown remove         (OP / wintercrown.admin)
/crown king
/crown wrath
/crown guard
/crown vision

BUILD ONLINE WITH GITHUB ACTIONS
1. Create a new GitHub repository.
2. Upload the contents of this ZIP into the repository (the pom.xml must be in the repository root).
3. Open the repository's Actions tab and run "Build WinterCrown" (or push to main).
4. Open the completed workflow run and download the "WinterCrown-jar" artifact.
5. Extract the downloaded artifact; it contains WinterCrown-1.0.0.jar.
6. Upload that jar to the server's plugins folder and restart Paper.

LOCAL BUILD
With Java 21 and Maven installed, open a terminal in this folder and run: mvn package
The jar will be created at target/WinterCrown-1.0.0.jar.

NOTES
- The Crown is currently a diamond helmet with a custom gold name/lore. A custom 3D crown appearance needs a resource pack/model; that is separate from its armor stats and powers.
- Abilities are activated with /crown wrath, /crown guard, and /crown vision. This first version uses commands so it does not need a custom keybind/client mod.
- King's Wrath targets the nearest player within 20 blocks, does 4 hearts of damage, applies 2 seconds of Slowness I, and uses visual-only lightning (no fire/block damage).
- King's Vision uses Paper's viewer-specific fake potion-effect API; it does not apply Glowing to the target server-wide.
- The plugin is separate from LifeStealZ and does not change its heart settings.
- Test on a backup/test server before using it on the live SMP.
