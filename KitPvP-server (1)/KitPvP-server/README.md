# Unstable FFA (Paper 1.21.11)

## 1. Build the plugin (one time)
The jar is not built yet. Pick one:
- **GitHub (nothing to install):** make a new repository, upload everything inside `source/`
  (include the hidden `.github` folder), open the **Actions** tab, wait for the green tick,
  download `KitPvP-jar`.
- **On your PC:** install Java 21 and Maven, open a terminal in `source/`, run `mvn package`.
  The jar appears in `source/target/`.

## 2. Start the server
1. Download Paper **1.21.11** from papermc.io into this folder.
2. Put `KitPvP.jar` in `plugins/`. Keep `arena-maps/` next to the server jar.
3. `java -Xms4G -Xmx6G -jar <paper jar name>.jar nogui`, set `eula=true` in `eula.txt`, run it again.
4. The first start takes longer (it builds the lobby and copies the maps).
5. In the console: `op YourName`. Recommended in server.properties: `allow-flight=true`, `spawn-protection=0`.

## 3. Fill the kits (operators)
    /gamemode creative
    (put the kit's armor, offhand, hotbar and inventory on yourself)
    /kitadmin save <kit name>

Kit names: FlameFrags, Wemmbu, Parrot, FlameFragsCart, Theobaldthebird, Shoebilly, FerreMC,
ClownPierce, ClownPierceMace, GodOfWar, LettuceK, SpokeIsHere, Null, NullCommander, NullLeader,
Law Soldier, Clown Soldier, CinderCrest Soldier, Antagg, Warrior Soldier, Original

A kit containing a mace automatically goes to the mace arena.

| Command | What it does |
|---|---|
| `/kitadmin save <kit>` | save your inventory as that kit |
| `/kitadmin load <kit>` | put the kit in your inventory to edit it |
| `/kitadmin add <name>` | new kit |
| `/kitadmin delete <kit>` | remove a kit |
| `/kitadmin icon <kit>` | use the item in your hand as its icon |
| `/kitadmin lock <kit> <kills>` | change the kill requirement (0 = open) |
| `/kitadmin skin <kit> <username or none>` | set the Minecraft account whose skin it uses |
| `/kitadmin list` | show all kits |
| `/announce` | announcement menu |
| `/oppower` | strength, speed, resistance, fire resistance, 10 block reach, cannon |
| `/orbital` | just the cannon |
| `/kitpvp nextmap`, `cleanup`, `crown [player]` | force these now |
| `/kitpvp addspawn`, `clearspawns` | set spawn points on the map you are standing on |
| `/kitpvp status` | current map and timers |

**Check the skin names.** They are guesses from the kit names (Parrot's account is probably
different). Fix any with `/kitadmin skin`.

## Player commands
`/kit`, `/mykit`, `/play`, `/lobby`, `/music on|off|skip`, `/nickskin on|off|ask`, `/stats`

## Music
The music files are not included. Get the tracks from Nombra 101 and Azali, with their permission
to use them on your server, save them as `.ogg` into `music-pack/assets/kitpvp/sounds/music/`
(names are listed there). Zip the *contents* of `music-pack/`, then either give the zip to
players as a resource pack, or host it and set `resource-pack.url` and `sha1` in
`plugins/KitPvP/config.yml`. Set each track's `seconds` to its real length.

## Settings
`plugins/KitPvP/config.yml`: timers, crown damage, cart damage, orbital size, op power levels.

## Map credits
Downloaded via abfielder. Null Base: pawaaz. Law HQ: Itz_HuskyYT.
Parrot's Northern Council: Lifeless_Guard, credit to kst.
