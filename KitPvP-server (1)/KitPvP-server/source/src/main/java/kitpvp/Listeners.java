package kitpvp;

import com.destroystokyo.paper.event.block.AnvilDamagedEvent;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.entity.*;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;

import java.util.*;

final class Listeners implements Listener {
    private record Hit(UUID attacker, long time) {}

    private final KitPvp plugin;
    private final Map<UUID, Hit> lastHit = new HashMap<>();

    Listeners(KitPvp plugin) { this.plugin = plugin; }

    private Arenas arenas() { return plugin.arenas; }
    private boolean builder(Player p) { return p.isOp() && p.getGameMode() == GameMode.CREATIVE; }
    private boolean inLobby(Entity e) { return e.getWorld().equals(arenas().lobby); }

    Player recentAttacker(Player victim) {
        Hit h = lastHit.get(victim.getUniqueId());
        return h != null && System.currentTimeMillis() - h.time < 10_000 ? Bukkit.getPlayer(h.attacker) : null;
    }

    @EventHandler
    public void motd(org.bukkit.event.server.ServerListPingEvent e) {
        e.motd(KitPvp.mm("<gradient:#ff2d55:#ffb300><bold>Unstable FFA</bold></gradient>\n<gray>Pick a kit. Take the crown."));
    }

    // ---------- players ----------

    @EventHandler
    public void join(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        plugin.extras.setPowers(p, false);
        p.setGlowing(false);
        arenas().toLobby(p);
        KitPvp.msg(p, "Welcome to Unstable FFA! Read the book, then pick a kit with the compass.");
        String url = plugin.getConfig().getString("resource-pack.url", "");
        if (url.isEmpty()) {
            plugin.extras.play(p, 0);
        } else {
            String sha = plugin.getConfig().getString("resource-pack.sha1", "");
            p.setResourcePack(url, sha.length() == 40 ? HexFormat.of().parseHex(sha) : null);
        }
    }

    @EventHandler
    public void pack(PlayerResourcePackStatusEvent e) {
        if (e.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) plugin.extras.play(e.getPlayer(), 0);
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        Player attacker = recentAttacker(p);
        if (arenas().isArena(p.getWorld()) && attacker != null) {
            credit(attacker);
            witherSound();
        }
        lastHit.remove(p.getUniqueId());
        plugin.extras.dropCrown(p);
        plugin.kits.chosen.remove(p.getUniqueId());
        plugin.extras.setPowers(p, false);
        plugin.extras.undisguise(p);
        plugin.extras.forget(p);
        plugin.board.remove(p);
        p.getInventory().clear();
    }

    private void credit(Player killer) {
        int kills = plugin.kills(killer.getUniqueId()) + 1;
        plugin.data.set(plugin.path(killer.getUniqueId(), "kills"), kills);
        plugin.changed();
        for (Kits.Kit kit : plugin.kits.all.values()) {
            if (kit.lock == kills) {
                KitPvp.msg(killer, "<green><bold>Unlocked the " + kit.name + " kit!");
                killer.playSound(killer, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            }
        }
    }

    private void witherSound() {
        for (Player o : Bukkit.getOnlinePlayers()) o.playSound(o, Sound.ENTITY_WITHER_SPAWN, 0.7f, 1f);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void death(PlayerDeathEvent e) {
        Player victim = e.getPlayer();
        Player killer = victim.getKiller() != null ? victim.getKiller() : recentAttacker(victim);
        e.getDrops().clear();
        e.setDroppedExp(0);
        String deaths = plugin.path(victim.getUniqueId(), "deaths");
        plugin.data.set(deaths, plugin.data.getInt(deaths) + 1);
        plugin.changed();
        if (killer != null && killer != victim) credit(killer);
        witherSound();
        if (victim.getUniqueId().equals(plugin.extras.crown)) {
            victim.setGlowing(false);
            plugin.extras.passCrown(killer != null && killer != victim && arenas().isArena(killer.getWorld()) ? killer : null);
        }
        lastHit.remove(victim.getUniqueId());
        plugin.kits.chosen.remove(victim.getUniqueId());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (victim.isOnline() && victim.isDead()) victim.spigot().respawn();
        }, 2L);
    }

    @EventHandler
    public void respawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        e.setRespawnLocation(arenas().lobbySpawn());
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            arenas().toLobby(p);
            if (plugin.extras.powered.contains(p.getUniqueId())) plugin.extras.setPowers(p, true);
        });
    }

    @EventHandler
    public void move(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        Location to = e.getTo();
        if (inLobby(p)) {
            if (to.getY() < 80) { p.teleport(arenas().lobbySpawn()); return; }
            if (to.getZ() < -19 && to.getZ() > -21 && Math.abs(to.getX() - 0.5) < 3 && to.getY() < 106) {
                if (plugin.kits.chosen.containsKey(p.getUniqueId())) {
                    Bukkit.getScheduler().runTask(plugin, () -> { if (p.isOnline() && inLobby(p)) arenas().enter(p); });
                } else {
                    e.setTo(e.getFrom().clone().add(0, 0, 1.5));
                    KitPvp.msg(p, "<red>Choose a kit first.");
                }
            }
        } else if (!builder(p) && arenas().outside(to)) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void teleport(PlayerTeleportEvent e) {
        boolean pearl = e.getCause() == PlayerTeleportEvent.TeleportCause.ENDER_PEARL;
        if (pearl && e.getTo() != null && arenas().outside(e.getTo())) e.setCancelled(true);
    }

    @EventHandler
    public void interact(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        boolean right = e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK;
        if (!right) return;
        String tag = plugin.tag(e.getItem());
        if ("kits".equals(tag)) { e.setCancelled(true); plugin.menus.kits(p, 0); return; }
        if ("music".equals(tag)) { e.setCancelled(true); plugin.extras.setMusic(p, !plugin.extras.musicOn(p)); return; }
        if ("orbital".equals(tag)) { e.setCancelled(true); plugin.extras.strike(p); return; }
        Block b = e.getClickedBlock();
        if (b == null || builder(p)) return;
        if (inLobby(p)) {
            if (b.getType() == Material.SMITHING_TABLE) { e.setCancelled(true); plugin.menus.trimPieces(p); }
            else if (!b.getType().name().endsWith("ANVIL")) e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        } else if (arenas().isArena(p.getWorld()) && (b.getState() instanceof Container || b.getType() == Material.ENDER_CHEST)) {
            // the builds contain chests; nobody may loot or stash items there
            e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        }
    }

    @EventHandler
    public void drop(PlayerDropItemEvent e) {
        if (inLobby(e.getPlayer()) && !builder(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void click(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (plugin.tag(e.getCurrentItem()) != null && !p.isOp()) e.setCancelled(true);
        if (inLobby(p) && e.getView().getTopInventory() instanceof AnvilInventory && e.getRawSlot() == 2 && e.getCurrentItem() != null) {
            ItemStack result = e.getCurrentItem();
            if (result.hasItemMeta() && result.getItemMeta().hasDisplayName()) {
                plugin.data.set(plugin.path(p.getUniqueId(), "names." + result.getType().name()), Kits.plain(result.getItemMeta().displayName()));
                plugin.changed();
            }
        }
    }

    @EventHandler
    public void anvil(PrepareAnvilEvent e) {
        if (inLobby(e.getView().getPlayer())) e.getView().setRepairCost(1);
    }

    @EventHandler
    public void anvilWear(AnvilDamagedEvent e) { e.setCancelled(true); }

    @EventHandler
    public void hunger(FoodLevelChangeEvent e) {
        if (inLobby(e.getEntity())) e.setCancelled(true);
    }

    // ---------- damage ----------

    @EventHandler(ignoreCancelled = true)
    public void lobbyDamage(EntityDamageEvent e) {
        if (inLobby(e.getEntity())) e.setCancelled(true);
    }

    /** Sets the damage that gets through armor, still letting absorption hearts soak it. */
    @SuppressWarnings("deprecation")
    private static void setFinal(EntityDamageEvent e, Player victim, double amount) {
        double absorbed = Math.min(victim.getAbsorptionAmount(), amount);
        for (EntityDamageEvent.DamageModifier m : EntityDamageEvent.DamageModifier.values()) {
            if (m != EntityDamageEvent.DamageModifier.BASE && e.isApplicable(m)) e.setDamage(m, 0);
        }
        e.setDamage(EntityDamageEvent.DamageModifier.BASE, amount);
        if (e.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION)) e.setDamage(EntityDamageEvent.DamageModifier.ABSORPTION, -absorbed);
    }

    @SuppressWarnings("deprecation")
    private static double total(EntityDamageEvent e) {
        double absorbed = e.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION) ? -e.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION) : 0;
        return e.getFinalDamage() + absorbed;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void damage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        if (e.getDamageSource().getCausingEntity() instanceof Player attacker && attacker != victim) {
            lastHit.put(victim.getUniqueId(), new Hit(attacker.getUniqueId(), System.currentTimeMillis()));
        }
        if (e.getDamageSource().getDirectEntity() instanceof ExplosiveMinecart) {
            double cap = plugin.getConfig().getDouble("cart-max-damage");
            if (total(e) > cap) setFinal(e, victim, cap);
        } else if (e instanceof EntityDamageByEntityEvent hit && hit.getDamager() instanceof Player attacker
                && attacker.getUniqueId().equals(plugin.extras.crown) && hit.isCritical()
                && attacker.getInventory().getItemInMainHand().getType().name().endsWith("_SWORD")) {
            double floor = plugin.getConfig().getDouble("crown-crit-damage");
            if (total(e) > 0 && total(e) < floor) setFinal(e, victim, floor);
        }
    }

    // ---------- the maps ----------

    @EventHandler
    public void explode(EntityExplodeEvent e) { e.blockList().clear(); }

    @EventHandler
    public void explode(BlockExplodeEvent e) { e.blockList().clear(); }

    @EventHandler
    public void hanging(HangingBreakEvent e) { if (arenas().isArena(e.getEntity().getWorld()) || inLobby(e.getEntity())) e.setCancelled(true); }

    @EventHandler
    public void armorStand(PlayerArmorStandManipulateEvent e) { if (!builder(e.getPlayer())) e.setCancelled(true); }

    @EventHandler
    public void decorDamage(EntityDamageByEntityEvent e) {
        Entity v = e.getEntity();
        if (v instanceof ArmorStand || v instanceof ItemFrame) e.setCancelled(true);
    }

    @EventHandler
    public void frame(PlayerInteractEntityEvent e) {
        if (e.getRightClicked() instanceof ItemFrame && !builder(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void place(BlockPlaceEvent e) {
        if (builder(e.getPlayer())) return;
        if (inLobby(e.getPlayer()) || arenas().outside(e.getBlock().getLocation())) { e.setCancelled(true); return; }
        arenas().track(e.getBlock(), e.getBlockReplacedState().getBlockData());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void breaking(BlockBreakEvent e) {
        if (builder(e.getPlayer())) return;
        if (inLobby(e.getPlayer()) || (arenas().isArena(e.getBlock().getWorld()) && !arenas().wasPlaced(e.getBlock()))) e.setCancelled(true);
        else e.setDropItems(false);
    }

    @EventHandler(ignoreCancelled = true)
    public void bucket(PlayerBucketEmptyEvent e) {
        if (arenas().outside(e.getBlock().getLocation())) e.setCancelled(true);
        else arenas().track(e.getBlock(), e.getBlock().getBlockData());
    }

    @EventHandler(ignoreCancelled = true)
    public void scoop(PlayerBucketFillEvent e) {
        if (!builder(e.getPlayer()) && !arenas().wasPlaced(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void flow(BlockFromToEvent e) {
        // only player-placed liquids may spread
        if (arenas().isArena(e.getBlock().getWorld()) && !arenas().wasPlaced(e.getBlock())) e.setCancelled(true);
        else arenas().track(e.getToBlock(), e.getToBlock().getBlockData());
    }

    @EventHandler(ignoreCancelled = true)
    public void form(BlockFormEvent e) { arenas().track(e.getBlock(), e.getBlock().getBlockData()); }

    @EventHandler
    public void burn(BlockBurnEvent e) { e.setCancelled(true); }

    @EventHandler
    public void spread(BlockSpreadEvent e) { e.setCancelled(true); }

    @EventHandler
    public void fade(BlockFadeEvent e) { if (arenas().isArena(e.getBlock().getWorld())) e.setCancelled(true); }

    @EventHandler
    public void decay(LeavesDecayEvent e) { e.setCancelled(true); }

    @EventHandler
    public void falling(EntityChangeBlockEvent e) {
        if (e.getEntity() instanceof FallingBlock && arenas().isArena(e.getBlock().getWorld()) && !arenas().wasPlaced(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler
    public void mobs(CreatureSpawnEvent e) {
        boolean managed = inLobby(e.getEntity()) || arenas().isArena(e.getEntity().getWorld());
        boolean natural = e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CUSTOM && e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.COMMAND;
        if (managed && natural && !(e.getEntity() instanceof ArmorStand)) e.setCancelled(true);
    }
}
