package kitpvp;

import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

import java.util.*;
import java.util.function.Consumer;

final class Menus implements Listener {
    private static final class Menu implements InventoryHolder {
        final Inventory inv;
        final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();
        Menu(int rows, String title) { inv = Bukkit.createInventory(this, rows * 9, KitPvp.mm(title)); }
        @Override public Inventory getInventory() { return inv; }
        void set(int slot, ItemStack item, Consumer<InventoryClickEvent> action) {
            inv.setItem(slot, item);
            if (action == null) actions.remove(slot); else actions.put(slot, action);
        }
        void frame() {
            Material[] colors = {Material.ORANGE_STAINED_GLASS_PANE, Material.YELLOW_STAINED_GLASS_PANE, Material.BLACK_STAINED_GLASS_PANE};
            int size = inv.getSize();
            for (int i = 0; i < size; i++) {
                boolean edge = i < 9 || i >= size - 9 || i % 9 == 0 || i % 9 == 8;
                if (edge) set(i, KitPvp.item(colors[(i / 9 + i % 9) % colors.length], " "), null);
            }
        }
        void open(Player p) {
            p.openInventory(inv);
            p.playSound(p, Sound.UI_BUTTON_CLICK, 0.4f, 1.4f);
        }
    }

    private static final String[] PATTERNS = {"sentry", "dune", "coast", "wild", "ward", "eye", "vex", "tide", "snout", "rib",
            "spire", "wayfinder", "shaper", "silence", "raiser", "host", "flow", "bolt"};
    private static final Map<String, Material> TRIM_ORES = new LinkedHashMap<>();
    static {
        TRIM_ORES.put("quartz", Material.QUARTZ);
        TRIM_ORES.put("iron", Material.IRON_INGOT);
        TRIM_ORES.put("netherite", Material.NETHERITE_INGOT);
        TRIM_ORES.put("redstone", Material.REDSTONE);
        TRIM_ORES.put("copper", Material.COPPER_INGOT);
        TRIM_ORES.put("gold", Material.GOLD_INGOT);
        TRIM_ORES.put("emerald", Material.EMERALD);
        TRIM_ORES.put("diamond", Material.DIAMOND);
        TRIM_ORES.put("lapis", Material.LAPIS_LAZULI);
        TRIM_ORES.put("amethyst", Material.AMETHYST_SHARD);
        TRIM_ORES.put("resin", Material.RESIN_BRICK);
    }

    private final KitPvp plugin;
    private final Map<UUID, String> typingAnnouncement = new HashMap<>();

    Menus(KitPvp plugin) { this.plugin = plugin; }

    @EventHandler
    public void click(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        e.setCancelled(true);
        Consumer<InventoryClickEvent> action = menu.actions.get(e.getRawSlot());
        // run next tick: opening another inventory inside the click event is unsafe
        if (action != null) Bukkit.getScheduler().runTask(plugin, () -> action.accept(e));
    }

    @EventHandler
    public void drag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    // ---------- kit selector ----------

    void kits(Player p, int page) {
        Menu m = new Menu(6, "<gradient:#ff8a00:#e52e71><bold>Choose Your Kit");
        m.frame();
        List<Kits.Kit> list = new ArrayList<>(plugin.kits.all.values());
        int kills = plugin.kills(p.getUniqueId());
        for (int i = 0; i < 21 && page * 21 + i < list.size(); i++) {
            Kits.Kit kit = list.get(page * 21 + i);
            boolean open = plugin.kits.unlocked(p, kit);
            List<String> lore = new ArrayList<>();
            lore.add(kit.mace() ? "<light_purple>\u2692 Mace arena" : "<aqua>\u2694 Sword arena");
            if (kit.items.isEmpty()) lore.add("<red>Not set up yet");
            if (kit.lock > 0) {
                int bars = Math.min(20, kills * 20 / kit.lock);
                lore.add("<gray>Unlock: " + kit.lock + " player kills");
                lore.add("<green>" + "|".repeat(bars) + "<dark_gray>" + "|".repeat(20 - bars) + " <gray>" + kills + "/" + kit.lock);
            }
            lore.add("");
            lore.add(open ? "<yellow>Left-click to equip" : "<red>LOCKED");
            lore.add("<gray>Right-click to preview");
            ItemStack icon = KitPvp.item(open ? kit.icon : Material.BARRIER, (open ? "<gold><bold>" : "<red><bold>") + kit.name, lore.toArray(String[]::new));
            ItemMeta meta = icon.getItemMeta();
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.values());
            if (open && kit.lock > 0) meta.setEnchantmentGlintOverride(true);
            icon.setItemMeta(meta);
            int slot = 10 + i / 7 * 9 + i % 7;
            m.set(slot, icon, e -> {
                if (e.isRightClick()) preview(p, kit);
                else choose(p, kit);
            });
        }
        if (page > 0) m.set(45, KitPvp.item(Material.ARROW, "<yellow>Previous page"), e -> kits(p, page - 1));
        if ((page + 1) * 21 < list.size()) m.set(53, KitPvp.item(Material.ARROW, "<yellow>Next page"), e -> kits(p, page + 1));
        m.set(47, KitPvp.item(Material.PLAYER_HEAD, "<aqua>Nick & skin: " + nickPref(p), "<gray>Click to change"), e -> {
            String next = switch (nickPref(p)) { case "ask" -> "on"; case "on" -> "off"; default -> "ask"; };
            setNickPref(p, next);
            kits(p, page);
        });
        m.set(49, KitPvp.item(Material.CRAFTING_TABLE, "<green><bold>My Kits", "<gray>Build your own"), e -> myKits(p));
        m.set(51, KitPvp.item(Material.JUKEBOX, "<light_purple>Music: " + (plugin.extras.musicOn(p) ? "on" : "off")), e -> {
            plugin.extras.setMusic(p, !plugin.extras.musicOn(p));
            kits(p, page);
        });
        m.open(p);
    }

    String nickPref(Player p) { return plugin.data.getString(plugin.path(p.getUniqueId(), "nick"), "ask"); }

    void setNickPref(Player p, String value) {
        plugin.data.set(plugin.path(p.getUniqueId(), "nick"), value);
        plugin.changed();
    }

    void choose(Player p, Kits.Kit kit) {
        if (!p.getWorld().equals(plugin.arenas.lobby)) { KitPvp.msg(p, "<red>Go to the /lobby to switch kits."); return; }
        if (!plugin.kits.unlocked(p, kit)) { KitPvp.msg(p, "<red>Locked: you need " + kit.lock + " player kills."); return; }
        if (kit.items.isEmpty()) { KitPvp.msg(p, "<red>This kit has no items yet. An operator must /kitadmin save " + kit.name); return; }
        p.closeInventory();
        plugin.extras.undisguise(p);
        plugin.kits.equip(p, kit.name, kit.items);
        if (kit.skin.isEmpty()) return;
        switch (nickPref(p)) {
            case "on" -> plugin.extras.disguise(p, kit);
            case "off" -> {}
            default -> nickPrompt(p, kit);
        }
    }

    private void nickPrompt(Player p, Kits.Kit kit) {
        Menu m = new Menu(3, "<dark_aqua>Look like " + kit.skin + "?");
        m.frame();
        m.set(10, KitPvp.item(Material.LIME_DYE, "<green><bold>Yes, this time"), e -> { p.closeInventory(); plugin.extras.disguise(p, kit); });
        m.set(12, KitPvp.item(Material.GRAY_DYE, "<red><bold>No, keep my look"), e -> p.closeInventory());
        m.set(14, KitPvp.item(Material.EMERALD_BLOCK, "<green>Always yes"), e -> { setNickPref(p, "on"); p.closeInventory(); plugin.extras.disguise(p, kit); });
        m.set(16, KitPvp.item(Material.REDSTONE_BLOCK, "<red>Always no"), e -> { setNickPref(p, "off"); p.closeInventory(); });
        m.open(p);
    }

    private void preview(Player p, Kits.Kit kit) {
        Menu m = new Menu(6, "<gold>Preview: " + kit.name);
        kit.items.forEach((slot, stack) -> m.set(slot, stack.clone(), null));
        m.set(49, KitPvp.item(Material.ARROW, "<yellow>Back"), e -> kits(p, 0));
        m.open(p);
    }

    // ---------- player-made kits ----------

    private Map<Integer, ItemStack> customKit(Player p, int n) {
        return Kits.readItems(plugin.data.getConfigurationSection(plugin.path(p.getUniqueId(), "custom." + n)));
    }

    void myKits(Player p) {
        Menu m = new Menu(3, "<green><bold>My Kits");
        m.frame();
        int slots = Math.min(7, plugin.getConfig().getInt("custom-kit-slots"));
        for (int i = 1; i <= slots; i++) {
            int n = i;
            boolean empty = customKit(p, n).isEmpty();
            m.set(9 + n, KitPvp.item(empty ? Material.PAPER : Material.CHEST, "<gold>Kit " + n,
                    empty ? "<gray>Click to build" : "<yellow>Left-click to equip", "<gray>Right-click to edit"), e -> {
                if (empty || e.isRightClick()) { builder(p, n, customKit(p, n)); return; }
                if (!p.getWorld().equals(plugin.arenas.lobby)) { KitPvp.msg(p, "<red>Go to the /lobby first."); return; }
                Map<Integer, ItemStack> items = customKit(p, n);
                String problem = Kits.problem(items);
                if (problem != null) { KitPvp.msg(p, "<red>" + problem); return; }
                p.closeInventory();
                plugin.extras.undisguise(p);
                plugin.kits.equip(p, "My Kit " + n, items);
            });
        }
        m.open(p);
    }

    private void builder(Player p, int n, Map<Integer, ItemStack> draft) {
        Menu m = new Menu(6, "<dark_green>Kit " + n + ": rows 1=hotbar");
        for (int i = 0; i <= 40; i++) {
            int slot = i;
            ItemStack stack = draft.get(slot);
            if (stack != null) {
                m.set(slot, stack.clone(), e -> editItem(p, n, draft, slot));
            } else {
                String hint = switch (slot) { case 36 -> "Boots"; case 37 -> "Leggings"; case 38 -> "Chestplate"; case 39 -> "Helmet"; case 40 -> "Offhand"; default -> null; };
                ItemStack blank = hint == null ? null : KitPvp.item(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "<gray>" + hint + " (click)");
                m.set(slot, blank, e -> catalog(p, n, draft, slot));
            }
        }
        for (int i = 41; i < 54; i++) m.set(i, KitPvp.item(Material.BLACK_STAINED_GLASS_PANE, " "), null);
        m.set(47, KitPvp.item(Material.LAVA_BUCKET, "<red>Clear kit"), e -> { draft.clear(); builder(p, n, draft); });
        m.set(49, KitPvp.item(Material.LIME_CONCRETE, "<green><bold>Save kit", "<gray>Click empty slots to add items", "<gray>Click items to enchant"), e -> {
            String problem = Kits.problem(draft);
            if (problem != null) { KitPvp.msg(p, "<red>" + problem); return; }
            String base = plugin.path(p.getUniqueId(), "custom." + n);
            plugin.data.set(base, null);
            draft.forEach((slot, stack) -> plugin.data.set(base + "." + slot, stack));
            plugin.changed();
            KitPvp.msg(p, "<green>Saved.");
            myKits(p);
        });
        m.set(51, KitPvp.item(Material.ARROW, "<yellow>Back without saving"), e -> myKits(p));
        m.open(p);
    }

    private static ItemStack potion(Material type, PotionType base) {
        ItemStack s = new ItemStack(type);
        PotionMeta meta = (PotionMeta) s.getItemMeta();
        meta.setBasePotionType(base);
        s.setItemMeta(meta);
        return s;
    }

    private static List<ItemStack> catalogItems() {
        List<ItemStack> list = new ArrayList<>();
        for (Material m : new Material[]{Material.NETHERITE_SWORD, Material.NETHERITE_AXE, Material.NETHERITE_SPEAR, Material.BOW, Material.CROSSBOW,
                Material.TRIDENT, Material.SHIELD, Material.NETHERITE_PICKAXE,
                Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE, Material.NETHERITE_LEGGINGS, Material.NETHERITE_BOOTS,
                Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, Material.ELYTRA,
                Material.ENDER_PEARL, Material.GOLDEN_APPLE, Material.ENCHANTED_GOLDEN_APPLE, Material.TOTEM_OF_UNDYING, Material.COBWEB,
                Material.TNT_MINECART, Material.RAIL, Material.FLINT_AND_STEEL, Material.WATER_BUCKET, Material.LAVA_BUCKET, Material.WIND_CHARGE,
                Material.END_CRYSTAL, Material.OBSIDIAN, Material.RESPAWN_ANCHOR, Material.GLOWSTONE, Material.ARROW, Material.SPECTRAL_ARROW,
                Material.FIREWORK_ROCKET, Material.GOLDEN_CARROT, Material.COOKED_BEEF, Material.EXPERIENCE_BOTTLE, Material.COBBLESTONE, Material.OAK_PLANKS}) {
            list.add(new ItemStack(m));
        }
        list.add(potion(Material.SPLASH_POTION, PotionType.STRONG_STRENGTH));
        list.add(potion(Material.SPLASH_POTION, PotionType.STRONG_SWIFTNESS));
        list.add(potion(Material.SPLASH_POTION, PotionType.STRONG_HEALING));
        list.add(potion(Material.SPLASH_POTION, PotionType.LONG_FIRE_RESISTANCE));
        return list;
    }

    private static boolean fits(ItemStack s, int slot) {
        if (slot < 36 || slot == 40) return true;
        EquipmentSlot wanted = switch (slot) { case 36 -> EquipmentSlot.FEET; case 37 -> EquipmentSlot.LEGS; case 38 -> EquipmentSlot.CHEST; default -> EquipmentSlot.HEAD; };
        return s.getType().getEquipmentSlot() == wanted;
    }

    private void catalog(Player p, int n, Map<Integer, ItemStack> draft, int slot) {
        Menu m = new Menu(6, "<dark_green>Pick an item");
        int i = 0;
        for (ItemStack option : catalogItems()) {
            if (!fits(option, slot)) continue;
            m.set(i++, option.clone(), e -> {
                ItemStack chosen = option.clone();
                chosen.setAmount(chosen.getMaxStackSize());
                draft.put(slot, chosen);
                // shrink the stack until the kit is within limits
                while (Kits.problem(draft) != null && chosen.getAmount() > 1) chosen.setAmount(chosen.getAmount() - 1);
                String problem = Kits.problem(draft);
                if (problem != null) { draft.remove(slot); KitPvp.msg(p, "<red>" + problem); }
                builder(p, n, draft);
            });
        }
        m.set(53, KitPvp.item(Material.ARROW, "<yellow>Back"), e -> builder(p, n, draft));
        m.open(p);
    }

    private void editItem(Player p, int n, Map<Integer, ItemStack> draft, int slot) {
        ItemStack stack = draft.get(slot);
        Menu m = new Menu(6, "<dark_purple>Edit item");
        m.set(4, stack.clone(), null);
        int i = 9;
        for (Enchantment ench : RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT)) {
            if (!ench.canEnchantItem(stack) || i >= 45) continue;
            int level = stack.getEnchantmentLevel(ench);
            ItemStack button = KitPvp.item(level > 0 ? Material.ENCHANTED_BOOK : Material.BOOK, "<light_purple>" + ench.getKey().getKey().replace('_', ' '),
                    "<gray>Level " + level + " / " + ench.getMaxLevel(), "<yellow>Click to cycle");
            m.set(i++, button, e -> {
                int next = level >= ench.getMaxLevel() ? 0 : level + 1;
                stack.removeEnchantment(ench);
                if (next > 0) {
                    for (Enchantment other : new ArrayList<>(stack.getEnchantments().keySet())) {
                        if (ench.conflictsWith(other)) stack.removeEnchantment(other);
                    }
                    stack.addUnsafeEnchantment(ench, next);
                }
                editItem(p, n, draft, slot);
            });
        }
        m.set(46, KitPvp.item(Material.RED_DYE, "<red>-1"), e -> {
            if (stack.getAmount() > 1) stack.setAmount(stack.getAmount() - 1);
            editItem(p, n, draft, slot);
        });
        m.set(47, KitPvp.item(Material.LIME_DYE, "<green>+1"), e -> {
            if (stack.getAmount() < stack.getMaxStackSize()) {
                stack.setAmount(stack.getAmount() + 1);
                String problem = Kits.problem(draft);
                if (problem != null) { stack.setAmount(stack.getAmount() - 1); KitPvp.msg(p, "<red>" + problem); }
            }
            editItem(p, n, draft, slot);
        });
        m.set(49, KitPvp.item(Material.BARRIER, "<red>Remove item"), e -> { draft.remove(slot); builder(p, n, draft); });
        m.set(53, KitPvp.item(Material.ARROW, "<yellow>Done"), e -> builder(p, n, draft));
        m.open(p);
    }

    // ---------- armor trims ----------

    void trimPieces(Player p) {
        Menu m = new Menu(3, "<aqua><bold>Armor Trims: pick a piece");
        m.frame();
        ItemStack[] armor = {p.getInventory().getHelmet(), p.getInventory().getChestplate(), p.getInventory().getLeggings(), p.getInventory().getBoots()};
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        boolean any = false;
        for (int i = 0; i < 4; i++) {
            ItemStack piece = armor[i];
            EquipmentSlot slot = slots[i];
            if (piece == null || !(piece.getItemMeta() instanceof ArmorMeta)) continue;
            any = true;
            m.set(10 + i * 2, piece.clone(), e -> trimPatterns(p, slot));
        }
        if (!any) { KitPvp.msg(p, "<red>Equip a kit first, then trim its armor."); return; }
        m.open(p);
    }

    private void trimPatterns(Player p, EquipmentSlot slot) {
        Menu m = new Menu(4, "<aqua>Pick a trim");
        for (int i = 0; i < PATTERNS.length; i++) {
            String pattern = PATTERNS[i];
            Material icon = Material.matchMaterial(pattern.toUpperCase(Locale.ROOT) + "_ARMOR_TRIM_SMITHING_TEMPLATE");
            m.set(i, KitPvp.item(icon == null ? Material.PAPER : icon, "<yellow>" + pattern), e -> trimOres(p, slot, pattern));
        }
        m.set(27, KitPvp.item(Material.BARRIER, "<red>Remove trim"), e -> applyTrim(p, slot, null, null));
        m.set(35, KitPvp.item(Material.ARROW, "<yellow>Back"), e -> trimPieces(p));
        m.open(p);
    }

    private void trimOres(Player p, EquipmentSlot slot, String pattern) {
        Menu m = new Menu(3, "<aqua>Pick the ore");
        int i = 0;
        for (var ore : TRIM_ORES.entrySet()) {
            m.set(i++, KitPvp.item(ore.getValue(), "<yellow>" + ore.getKey()), e -> applyTrim(p, slot, pattern, ore.getKey()));
        }
        m.set(26, KitPvp.item(Material.ARROW, "<yellow>Back"), e -> trimPatterns(p, slot));
        m.open(p);
    }

    private void applyTrim(Player p, EquipmentSlot slot, String pattern, String ore) {
        ItemStack piece = p.getInventory().getItem(slot);
        if (piece == null || !(piece.getItemMeta() instanceof ArmorMeta meta)) return;
        meta.setTrim(pattern == null ? null : Kits.trim(pattern, ore));
        piece.setItemMeta(meta);
        p.getInventory().setItem(slot, piece);
        plugin.data.set(plugin.path(p.getUniqueId(), "trims." + Kits.piece(piece.getType())), pattern == null ? null : pattern + "," + ore);
        plugin.changed();
        p.playSound(p, Sound.BLOCK_SMITHING_TABLE_USE, 1f, 1f);
        trimPieces(p);
    }

    // ---------- announcements ----------

    void announce(Player p, String style) {
        Menu m = new Menu(3, "<red><bold>Announcements");
        m.frame();
        String[] presets = {"A tournament is starting soon!", "Server restarting in 5 minutes.", "Fight fair and have fun!", "Everyone to the arena!", "Event: hunt the crown holder!"};
        Material[] icons = {Material.GOLDEN_SWORD, Material.CLOCK, Material.OAK_SIGN, Material.BELL, Material.GOLDEN_HELMET};
        for (int i = 0; i < presets.length; i++) {
            String text = presets[i];
            m.set(10 + i, KitPvp.item(icons[i], "<yellow>" + text, "<gray>Click to send"), e -> { send(style, text); p.closeInventory(); });
        }
        m.set(16, KitPvp.item(Material.WRITABLE_BOOK, "<green><bold>Write your own", "<gray>Then type it in chat"), e -> {
            typingAnnouncement.put(p.getUniqueId(), style);
            p.closeInventory();
            KitPvp.msg(p, "Type your announcement in chat, or <red>cancel</red>.");
        });
        m.set(22, KitPvp.item(Material.COMPARATOR, "<aqua>Style: " + style, "<gray>chat / title / actionbar / bossbar"), e -> {
            String next = switch (style) { case "chat" -> "title"; case "title" -> "actionbar"; case "actionbar" -> "bossbar"; default -> "chat"; };
            announce(p, next);
        });
        m.open(p);
    }

    private void send(String style, String text) {
        Component body = Component.text(text, net.kyori.adventure.text.format.NamedTextColor.YELLOW);
        for (Player o : Bukkit.getOnlinePlayers()) {
            switch (style) {
                case "title" -> o.showTitle(Title.title(KitPvp.mm("<red><bold>ANNOUNCEMENT"), body));
                case "actionbar" -> o.sendActionBar(body);
                case "bossbar" -> {
                    BossBar bar = BossBar.bossBar(body, 1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
                    o.showBossBar(bar);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> o.hideBossBar(bar), 200L);
                }
                default -> o.sendMessage(KitPvp.mm("<red><bold>[ANNOUNCEMENT] ").append(body));
            }
            o.playSound(o, Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1f);
        }
    }

    @EventHandler
    public void chat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        String text = Kits.plain(e.message());
        // the map is only touched on the main thread
        boolean waiting;
        try {
            waiting = Bukkit.getScheduler().callSyncMethod(plugin, () -> typingAnnouncement.containsKey(p.getUniqueId())).get();
        } catch (Exception ex) {
            return;
        }
        if (!waiting) return;
        e.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> {
            String style = typingAnnouncement.remove(p.getUniqueId());
            if (style != null && !text.equalsIgnoreCase("cancel")) send(style, text);
        });
    }
}
