package kitpvp;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

final class Extras {
    private final KitPvp plugin;
    UUID crown;
    private int crownLeft;
    private final BossBar crownBar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
    final Set<UUID> powered = new HashSet<>();
    private final Map<UUID, PlayerProfile> originals = new HashMap<>();
    private final Map<UUID, String> disguised = new HashMap<>();
    private final Map<UUID, int[]> playing = new HashMap<>(); // track index, seconds left
    private final Map<UUID, Long> orbitalReady = new HashMap<>();

    Extras(KitPvp plugin) { this.plugin = plugin; }

    void tick() {
        tickCrown();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (powered.contains(p.getUniqueId())) {
                effect(p, PotionEffectType.STRENGTH, plugin.getConfig().getInt("op-powers.strength"));
                effect(p, PotionEffectType.SPEED, plugin.getConfig().getInt("op-powers.speed"));
                effect(p, PotionEffectType.RESISTANCE, plugin.getConfig().getInt("op-powers.resistance"));
                effect(p, PotionEffectType.FIRE_RESISTANCE, 1);
            }
            int[] state = playing.get(p.getUniqueId());
            if (state != null && --state[1] <= 0) play(p, state[0] + 1);
        }
    }

    private static void effect(Player p, PotionEffectType type, int level) {
        if (level > 0) p.addPotionEffect(new PotionEffect(type, 60, level - 1, true, false, true));
    }

    // ---------- crown ----------

    private void tickCrown() {
        List<Player> fighters = plugin.arenas.fighters();
        Player holder = crown == null ? null : Bukkit.getPlayer(crown);
        if (holder == null || !fighters.contains(holder)) {
            holder = null;
            crown = null;
            if (fighters.size() >= plugin.getConfig().getInt("crown-min-players")) passCrown(null);
        } else if (--crownLeft <= 0) {
            passCrown(null);
        }
        holder = crown == null ? null : Bukkit.getPlayer(crown);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (holder != null && plugin.arenas.isArena(p.getWorld())) p.showBossBar(crownBar); else p.hideBossBar(crownBar);
        }
        if (holder == null) return;
        effect(holder, PotionEffectType.RESISTANCE, 3);
        effect(holder, PotionEffectType.SPEED, 3);
        holder.getWorld().spawnParticle(Particle.DUST, holder.getLocation().add(0, 2.4, 0), 20, 0.3, 0.1, 0.3,
                new Particle.DustOptions(Color.YELLOW, 1.3f));
        int total = plugin.getConfig().getInt("crown-minutes") * 60;
        crownBar.name(KitPvp.mm("<gold>Crown: <yellow>" + holder.getName() + "</yellow> (" + crownLeft / 60 + ":" + String.format("%02d", crownLeft % 60) + ")"));
        crownBar.progress(Math.max(0f, Math.min(1f, (float) crownLeft / total)));
    }

    /** Gives the crown to 'next', or to a random other fighter. */
    void passCrown(Player next) {
        Player old = crown == null ? null : Bukkit.getPlayer(crown);
        if (next == null) {
            List<Player> options = new ArrayList<>(plugin.arenas.fighters());
            options.remove(old);
            if (options.isEmpty()) options = new ArrayList<>(plugin.arenas.fighters());
            if (options.isEmpty()) { crown = null; return; }
            next = options.get(ThreadLocalRandom.current().nextInt(options.size()));
        }
        if (old != null) {
            old.setGlowing(false);
            old.removePotionEffect(PotionEffectType.RESISTANCE);
            old.removePotionEffect(PotionEffectType.SPEED);
        }
        crown = next.getUniqueId();
        crownLeft = plugin.getConfig().getInt("crown-minutes") * 60;
        next.setGlowing(true);
        Bukkit.broadcast(KitPvp.mm("<gold><bold>\u265B " + next.getName() + " now holds the crown!"));
    }

    void dropCrown(Player p) {
        p.setGlowing(false);
        if (p.getUniqueId().equals(crown)) crown = null;
    }

    // ---------- nick and skin ----------

    void disguise(Player p, Kits.Kit kit) {
        String skin = kit.skin;
        if (!skin.matches("[A-Za-z0-9_]{3,16}")) return;
        Kits.Choice expected = plugin.kits.chosen.get(p.getUniqueId());
        originals.putIfAbsent(p.getUniqueId(), p.getPlayerProfile());
        String realName = originals.get(p.getUniqueId()).getName();
        PlayerProfile lookup = Bukkit.createProfile(skin);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean ok = lookup.complete();
            Bukkit.getScheduler().runTask(plugin, () -> {
                // the player may have left or switched kits while we were looking the skin up
                if (!p.isOnline() || p.isDead() || plugin.kits.chosen.get(p.getUniqueId()) != expected) return;
                ProfileProperty textures = lookup.getProperties().stream().filter(x -> x.getName().equals("textures")).findFirst().orElse(null);
                if (!ok || textures == null) {
                    KitPvp.msg(p, "<red>Could not find the skin '" + skin + "'. An operator can fix it with /kitadmin skin.");
                    return;
                }
                boolean taken = Bukkit.getOnlinePlayers().stream().anyMatch(o -> o != p && o.getName().equalsIgnoreCase(skin));
                PlayerProfile look = Bukkit.createProfile(p.getUniqueId(), taken ? realName : skin);
                look.setProperty(textures);
                p.setPlayerProfile(look);
                // chat and tab keep the real name visible so nobody is fooled
                Component shown = Component.text(skin + " (" + realName + ")");
                p.displayName(shown);
                p.playerListName(shown);
                disguised.put(p.getUniqueId(), skin);
            });
        });
    }

    void undisguise(Player p) {
        if (disguised.remove(p.getUniqueId()) == null || p.isDead()) return;
        p.setPlayerProfile(originals.get(p.getUniqueId()));
        p.displayName(null);
        p.playerListName(null);
    }

    void forget(Player p) {
        originals.remove(p.getUniqueId());
        disguised.remove(p.getUniqueId());
        playing.remove(p.getUniqueId());
        powered.remove(p.getUniqueId());
    }

    // ---------- music ----------

    boolean musicOn(Player p) { return plugin.data.getBoolean(plugin.path(p.getUniqueId(), "music"), true); }

    void setMusic(Player p, boolean on) {
        plugin.data.set(plugin.path(p.getUniqueId(), "music"), on);
        plugin.changed();
        stop(p);
        if (on) play(p, ThreadLocalRandom.current().nextInt(100));
        KitPvp.msg(p, on ? "<green>Music on." : "<red>Music off.");
    }

    void play(Player p, int index) {
        List<Map<?, ?>> tracks = plugin.getConfig().getMapList("music");
        if (tracks.isEmpty() || !musicOn(p)) return;
        stop(p);
        int i = Math.floorMod(index, tracks.size());
        Map<?, ?> track = tracks.get(i);
        p.playSound(p, "kitpvp:music." + track.get("id"), SoundCategory.RECORDS, 0.6f, 1f);
        int seconds = track.get("seconds") instanceof Number n ? n.intValue() : 180;
        playing.put(p.getUniqueId(), new int[]{i, seconds});
        p.sendActionBar(KitPvp.mm("<light_purple>\u266B " + track.get("name")));
    }

    void skip(Player p) {
        int[] state = playing.get(p.getUniqueId());
        play(p, state == null ? 0 : state[0] + 1);
    }

    private void stop(Player p) {
        int[] state = playing.remove(p.getUniqueId());
        List<Map<?, ?>> tracks = plugin.getConfig().getMapList("music");
        if (state != null && state[0] < tracks.size()) p.stopSound("kitpvp:music." + tracks.get(state[0]).get("id"), SoundCategory.RECORDS);
    }

    // ---------- operator powers and orbital strike ----------

    void setPowers(Player p, boolean on) {
        if (on) powered.add(p.getUniqueId()); else powered.remove(p.getUniqueId());
        double reach = plugin.getConfig().getDouble("op-powers.reach");
        reach(p, Attribute.BLOCK_INTERACTION_RANGE, on ? reach : -1);
        reach(p, Attribute.ENTITY_INTERACTION_RANGE, on ? reach : -1);
        if (!on) {
            for (PotionEffectType t : List.of(PotionEffectType.STRENGTH, PotionEffectType.SPEED, PotionEffectType.RESISTANCE, PotionEffectType.FIRE_RESISTANCE))
                p.removePotionEffect(t);
        }
    }

    private static void reach(Player p, Attribute attribute, double value) {
        AttributeInstance a = p.getAttribute(attribute);
        if (a != null) a.setBaseValue(value < 0 ? a.getDefaultValue() : value);
    }

    ItemStack cannon() {
        return plugin.tagged(KitPvp.item(Material.FISHING_ROD, "<red><bold>Orbital Strike Cannon",
                "<gray>Right-click where the nuke should land", "<dark_gray>Operators only"), "orbital");
    }

    void strike(Player p) {
        if (!p.isOp()) return;
        if (p.getWorld().equals(plugin.arenas.lobby)) { KitPvp.msg(p, "<red>Not in the lobby."); return; }
        long now = System.currentTimeMillis(), ready = orbitalReady.getOrDefault(p.getUniqueId(), 0L);
        if (now < ready) { KitPvp.msg(p, "<red>Recharging: " + ((ready - now) / 1000 + 1) + "s"); return; }
        RayTraceResult hit = p.rayTraceBlocks(200);
        if (hit == null) { KitPvp.msg(p, "<red>Aim at a block."); return; }
        orbitalReady.put(p.getUniqueId(), now + plugin.getConfig().getInt("orbital.cooldown-seconds") * 1000L);
        Location target = hit.getHitPosition().toLocation(p.getWorld());
        target.setY(Math.min(target.getY() + 30, 316));
        int rings = plugin.getConfig().getInt("orbital.rings"), spacing = plugin.getConfig().getInt("orbital.ring-spacing");
        Bukkit.broadcast(KitPvp.mm("<red><bold>\u2622 ORBITAL STRIKE INCOMING"));
        for (int ring = 0; ring <= rings; ring++) {
            int radius = ring * spacing;
            int count = ring == 0 ? 1 : radius * 2;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                for (int i = 0; i < count; i++) {
                    double a = Math.PI * 2 * i / count;
                    Location at = target.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
                    at.getWorld().spawn(at, TNTPrimed.class, t -> {
                        t.setFuseTicks(60);
                        t.setSource(p);
                        t.setVelocity(new Vector(0, -0.2, 0));
                    });
                }
            }, ring * 4L);
        }
    }

    void shutdown() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (powered.contains(p.getUniqueId())) setPowers(p, false);
            undisguise(p);
            p.hideBossBar(crownBar);
            p.setGlowing(false);
        }
    }
}
