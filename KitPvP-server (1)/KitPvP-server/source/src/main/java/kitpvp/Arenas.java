package kitpvp;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BiomeSearchResult;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;

final class Arenas {
    static final class ArenaMap {
        final String id, title;
        int minX, maxX, minZ, maxZ, top;
        World sword, mace;
        ArenaMap(String id, String title) { this.id = id; this.title = title; }
    }

    private static final class Void_ extends ChunkGenerator {}

    private final KitPvp plugin;
    final List<ArenaMap> maps = new ArrayList<>();
    private final Map<World, Map<Block, BlockData>> placed = new HashMap<>();
    World lobby;
    private int current, rotateIn, cleanIn;

    Arenas(KitPvp plugin) { this.plugin = plugin; }

    void load() {
        lobby = new WorldCreator("kitpvp_lobby").generator(new Void_()).createWorld();
        if (!plugin.data.getBoolean("lobby-built")) {
            Lobby.build(lobby);
            plugin.data.set("lobby-built", true);
            plugin.changed();
        }
        loadSchematicMap("lawhq", "Law HQ");
        loadSchematicMap("nullbase", "Null Base");
        loadSchematicMap("northern", "Parrot's Northern Council");
        loadPlains();
        current = Math.floorMod(plugin.data.getInt("map"), maps.size());
        rotateIn = plugin.getConfig().getInt("map-rotation-minutes") * 60;
        cleanIn = plugin.getConfig().getInt("cleanup-minutes") * 60;
    }

    private void loadSchematicMap(String id, String title) {
        File source = new File(Bukkit.getWorldContainer(), "arena-maps/" + id);
        File info = new File(source, "arena.yml");
        if (!info.exists()) {
            plugin.getLogger().severe("Missing " + source + " - copy the arena-maps folder next to your server jar.");
            return;
        }
        YamlConfiguration y = YamlConfiguration.loadConfiguration(info);
        ArenaMap map = new ArenaMap(id, title);
        map.minX = y.getInt("min-x");
        map.maxX = y.getInt("max-x");
        map.minZ = y.getInt("min-z");
        map.maxZ = y.getInt("max-z");
        map.top = Math.min(318, y.getInt("height") + 1);
        map.sword = copyAndLoad(source.toPath(), "arena_" + id + "_sword");
        map.mace = copyAndLoad(source.toPath(), "arena_" + id + "_mace");
        maps.add(map);
    }

    private World copyAndLoad(Path source, String name) {
        Path target = new File(Bukkit.getWorldContainer(), name).toPath();
        if (!Files.exists(target.resolve("region"))) {
            plugin.getLogger().info("Creating " + name + " (first start only)...");
            try (Stream<Path> paths = Files.walk(source)) {
                for (Path from : paths.toList()) {
                    Path to = target.resolve(source.relativize(from));
                    if (Files.isDirectory(from)) Files.createDirectories(to);
                    else Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                throw new IllegalStateException("Could not copy arena map " + name, e);
            }
        }
        return new WorldCreator(name).generator(new Void_()).createWorld();
    }

    private void loadPlains() {
        ArenaMap map = new ArenaMap("plains", "Vanilla Plains");
        map.sword = new WorldCreator("arena_plains_sword").seed(1337L).createWorld();
        map.mace = new WorldCreator("arena_plains_mace").seed(1337L).createWorld();
        int x = plugin.data.getInt("plains.x"), z = plugin.data.getInt("plains.z");
        if (!plugin.data.contains("plains")) {
            BiomeSearchResult found = map.sword.locateNearestBiome(new Location(map.sword, 0, 80, 0), 6400, org.bukkit.block.Biome.PLAINS);
            if (found != null) {
                x = found.getLocation().getBlockX();
                z = found.getLocation().getBlockZ();
            }
        }
        map.minX = x - 100;
        map.maxX = x + 100;
        map.minZ = z - 100;
        map.maxZ = z + 100;
        map.top = 200;
        if (!plugin.data.contains("plains")) {
            wall(map, map.sword);
            wall(map, map.mace);
            plugin.data.set("plains.x", x);
            plugin.data.set("plains.z", z);
            plugin.changed();
        }
        maps.add(map);
    }

    private void wall(ArenaMap map, World w) {
        int x0 = map.minX - 1, x1 = map.maxX + 1, z0 = map.minZ - 1, z1 = map.maxZ + 1;
        for (int y = 0; y <= map.top; y++) {
            for (int x = x0; x <= x1; x++) {
                w.getBlockAt(x, y, z0).setType(Material.BARRIER, false);
                w.getBlockAt(x, y, z1).setType(Material.BARRIER, false);
            }
            for (int z = z0; z <= z1; z++) {
                w.getBlockAt(x0, y, z).setType(Material.BARRIER, false);
                w.getBlockAt(x1, y, z).setType(Material.BARRIER, false);
            }
        }
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) w.getBlockAt(x, map.top, z).setType(Material.BARRIER, false);
    }

    int secondsToRotate() { return rotateIn; }

    ArenaMap current() { return maps.get(current); }

    ArenaMap mapOf(World w) {
        for (ArenaMap m : maps) if (w.equals(m.sword) || w.equals(m.mace)) return m;
        return null;
    }

    boolean isArena(World w) { return mapOf(w) != null; }

    boolean outside(Location l) {
        ArenaMap m = mapOf(l.getWorld());
        return m != null && (l.getX() < m.minX || l.getX() > m.maxX + 1 || l.getZ() < m.minZ || l.getZ() > m.maxZ + 1 || l.getY() > m.top);
    }

    List<Player> fighters() {
        return new ArrayList<Player>(Bukkit.getOnlinePlayers()).stream()
                .filter(p -> isArena(p.getWorld()) && p.getGameMode() != GameMode.SPECTATOR && !p.isDead()).toList();
    }

    Location lobbySpawn() { return new Location(lobby, 0.5, 101, 12.5, 180f, 0f); }

    void toLobby(Player p) {
        plugin.kits.chosen.remove(p.getUniqueId());
        plugin.extras.undisguise(p);
        p.teleport(lobbySpawn());
        Kits.reset(p);
        if (p.getGameMode() != GameMode.CREATIVE) p.setGameMode(GameMode.ADVENTURE);
        p.setLevel(30);
        p.getInventory().setItem(0, plugin.tagged(KitPvp.item(Material.MUSIC_DISC_PIGSTEP, "<light_purple>Music on / off"), "music"));
        p.getInventory().setItem(4, plugin.tagged(KitPvp.item(Material.COMPASS, "<gold><bold>Choose your kit"), "kits"));
        p.getInventory().setItem(8, plugin.tagged(Lobby.guide(), "guide"));
    }

    void enter(Player p) {
        Kits.Choice choice = plugin.kits.chosen.get(p.getUniqueId());
        if (choice == null) {
            KitPvp.msg(p, "<red>Choose a kit first (compass or /kit).");
            return;
        }
        ArenaMap map = current();
        World world = choice.mace() ? map.mace : map.sword;
        p.teleport(randomSpawn(map, world));
        p.setLevel(0);
        p.setFallDistance(0);
        if (p.getGameMode() != GameMode.CREATIVE) p.setGameMode(GameMode.SURVIVAL);
        p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 80, 4));
        KitPvp.msg(p, "Fighting on <yellow>" + map.title + "</yellow>. 4 seconds of spawn protection.");
    }

    private Location randomSpawn(ArenaMap map, World w) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        List<String> saved = plugin.data.getStringList("spawns." + map.id);
        if (!saved.isEmpty()) {
            String[] s = saved.get(r.nextInt(saved.size())).split(",");
            return new Location(w, Double.parseDouble(s[0]), Double.parseDouble(s[1]), Double.parseDouble(s[2]));
        }
        int radius = plugin.getConfig().getInt("random-spawn-radius");
        int cx = (map.minX + map.maxX) / 2, cz = (map.minZ + map.maxZ) / 2;
        for (int attempt = 0; attempt < 60; attempt++) {
            int x = cx + r.nextInt(-radius, radius + 1), z = cz + r.nextInt(-radius, radius + 1);
            for (int y = map.top - 3; y > -10; y--) {
                Block b = w.getBlockAt(x, y, z);
                if (b.getType().isSolid() && b.getType() != Material.BARRIER
                        && b.getRelative(0, 1, 0).getType().isAir() && b.getRelative(0, 2, 0).getType().isAir()) {
                    return new Location(w, x + 0.5, y + 1, z + 0.5);
                }
            }
        }
        return new Location(w, cx + 0.5, map.top - 3, cz + 0.5);
    }

    /** Remembers what was there before a player changed a block. */
    void track(Block b, BlockData before) {
        if (isArena(b.getWorld())) placed.computeIfAbsent(b.getWorld(), k -> new LinkedHashMap<>()).putIfAbsent(b, before);
    }

    boolean wasPlaced(Block b) {
        Map<Block, BlockData> m = placed.get(b.getWorld());
        return m != null && m.containsKey(b);
    }

    private void clean(World w) {
        Map<Block, BlockData> m = placed.remove(w);
        if (m != null) m.forEach((block, before) -> block.setBlockData(before, false));
        for (Entity e : w.getEntities()) {
            if (e instanceof Item || e instanceof Projectile || e instanceof Minecart || e instanceof Boat || e instanceof EnderCrystal
                    || e instanceof TNTPrimed || e instanceof AreaEffectCloud || e instanceof ExperienceOrb || e instanceof FallingBlock) e.remove();
        }
    }

    void cleanAll() { for (ArenaMap m : maps) { clean(m.sword); clean(m.mace); } }

    void nextMap() {
        List<Player> moving = fighters();
        ArenaMap old = current();
        current = (current + 1) % maps.size();
        plugin.data.set("map", current);
        plugin.changed();
        for (Player p : moving) {
            Kits.Choice c = plugin.kits.chosen.get(p.getUniqueId());
            p.leaveVehicle();
            p.teleport(randomSpawn(current(), c != null && c.mace() ? current().mace : current().sword));
            p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 80, 4));
        }
        clean(old.sword);
        clean(old.mace);
        rotateIn = plugin.getConfig().getInt("map-rotation-minutes") * 60;
        Bukkit.broadcast(KitPvp.mm("<gold><bold>Map changed!</bold> <yellow>Now fighting on " + current().title));
    }

    void cleanNow() {
        cleanAll();
        cleanIn = plugin.getConfig().getInt("cleanup-minutes") * 60;
        Bukkit.broadcast(KitPvp.mm("<gray>The arenas have been cleared of placed PvP items."));
    }

    void tick() {
        rotateIn--;
        cleanIn--;
        if (rotateIn == 60 || rotateIn == 10) Bukkit.broadcast(KitPvp.mm("<yellow>Map changes in " + rotateIn + " seconds."));
        if (cleanIn == 30) Bukkit.broadcast(KitPvp.mm("<gray>Arena cleanup in 30 seconds."));
        if (rotateIn <= 0) nextMap();
        if (cleanIn <= 0) cleanNow();
        lobby.setTime(18000);
        for (ArenaMap m : maps) for (World w : new World[]{m.sword, m.mace}) {
            w.setTime(6000);
            w.setStorm(false);
        }
        for (Player p : fighters()) {
            boolean fellOut = !mapOf(p.getWorld()).id.equals("plains") && p.getLocation().getY() < -20;
            if (fellOut && p.getGameMode() != GameMode.CREATIVE) p.setHealth(0);
        }
    }

    String status() {
        return "Map: " + current().title + " | next map in " + rotateIn / 60 + "m | cleanup in " + cleanIn / 60 + "m";
    }
}
