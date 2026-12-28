package kitpvp;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.potion.PotionEffect;

import java.io.File;
import java.io.IOException;
import java.util.*;

final class Kits {
    static final class Kit {
        String id, name, skin = "";
        Material icon = Material.IRON_SWORD;
        int lock;
        final Map<Integer, ItemStack> items = new TreeMap<>();
        boolean mace() { return items.values().stream().anyMatch(i -> i.getType() == Material.MACE); }
    }

    record Choice(String name, boolean mace) {}

    private final KitPvp plugin;
    private final File file;
    final Map<String, Kit> all = new LinkedHashMap<>();
    final Map<UUID, Choice> chosen = new HashMap<>();

    Kits(KitPvp plugin) {
        this.plugin = plugin;
        file = new File(plugin.getDataFolder(), "kits.yml");
        if (file.exists()) load(); else defaults();
    }

    static String norm(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""); }

    Kit find(String name) { return all.get(norm(name)); }

    private void add(String name, Material icon, int lock, String skin) {
        Kit kit = new Kit();
        kit.id = norm(name);
        kit.name = name;
        kit.icon = icon;
        kit.lock = lock;
        kit.skin = skin;
        all.put(kit.id, kit);
    }

    Kit create(String name) {
        add(name, Material.IRON_SWORD, 0, "");
        save();
        return find(name);
    }

    private void defaults() {
        add("FlameFrags", Material.BLAZE_POWDER, 0, "FlameFrags");
        add("Wemmbu", Material.DRAGON_HEAD, 300, "Wemmbu");
        add("Parrot", Material.FEATHER, 0, "Parrot");
        add("FlameFragsCart", Material.TNT_MINECART, 100, "FlameFrags");
        add("Theobaldthebird", Material.EGG, 100, "Theobaldthebird");
        add("Shoebilly", Material.LEATHER_BOOTS, 200, "Shoebilly");
        add("FerreMC", Material.IRON_INGOT, 0, "FerreMC");
        add("ClownPierce", Material.FIREWORK_STAR, 0, "ClownPierce");
        add("ClownPierceMace", Material.MACE, 0, "ClownPierce");
        add("GodOfWar", Material.NETHERITE_AXE, 0, "");
        add("LettuceK", Material.KELP, 0, "LettuceK");
        add("SpokeIsHere", Material.COMPASS, 0, "SpokeIsHere");
        add("Null", Material.ENDER_EYE, 0, "");
        add("NullCommander", Material.WITHER_SKELETON_SKULL, 200, "");
        add("NullLeader", Material.NETHER_STAR, 0, "");
        add("Law Soldier", Material.BOOK, 0, "");
        add("Clown Soldier", Material.RED_DYE, 0, "");
        add("CinderCrest Soldier", Material.FIRE_CHARGE, 0, "");
        add("Antagg", Material.SPIDER_EYE, 0, "Antagg");
        add("Warrior Soldier", Material.STONE_AXE, 0, "");
        add("Original", Material.DIAMOND_SWORD, 0, "");
        save();
    }

    private void load() {
        ConfigurationSection root = YamlConfiguration.loadConfiguration(file).getConfigurationSection("kits");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            Kit kit = new Kit();
            kit.id = id;
            kit.name = s.getString("name", id);
            kit.skin = s.getString("skin", "");
            kit.lock = s.getInt("lock");
            Material icon = Material.matchMaterial(s.getString("icon", "IRON_SWORD"));
            if (icon != null) kit.icon = icon;
            kit.items.putAll(readItems(s.getConfigurationSection("items")));
            all.put(id, kit);
        }
    }

    void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Kit kit : all.values()) {
            String base = "kits." + kit.id + ".";
            y.set(base + "name", kit.name);
            y.set(base + "skin", kit.skin);
            y.set(base + "lock", kit.lock);
            y.set(base + "icon", kit.icon.name());
            kit.items.forEach((slot, stack) -> y.set(base + "items." + slot, stack));
        }
        try { y.save(file); }
        catch (IOException e) { plugin.getLogger().severe("Could not save kits.yml: " + e.getMessage()); }
    }

    static Map<Integer, ItemStack> readItems(ConfigurationSection s) {
        Map<Integer, ItemStack> items = new TreeMap<>();
        if (s != null) for (String key : s.getKeys(false)) {
            ItemStack stack = s.getItemStack(key);
            if (stack != null) items.put(Integer.parseInt(key), stack);
        }
        return items;
    }

    /** Slots 0-35 inventory, 36 boots, 37 legs, 38 chest, 39 helmet, 40 offhand. */
    Map<Integer, ItemStack> snapshot(Player p) {
        Map<Integer, ItemStack> items = new TreeMap<>();
        for (int slot = 0; slot <= 40; slot++) {
            ItemStack stack = p.getInventory().getItem(slot);
            if (stack != null && !stack.getType().isAir() && plugin.tag(stack) == null) items.put(slot, stack.clone());
        }
        return items;
    }

    boolean unlocked(Player p, Kit kit) { return p.isOp() || plugin.kills(p.getUniqueId()) >= kit.lock; }

    static void reset(Player p) {
        p.getInventory().clear();
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.setHealth(p.getAttribute(Attribute.MAX_HEALTH).getValue());
        p.setFoodLevel(20);
        p.setSaturation(20);
        p.setFireTicks(0);
        p.setFallDistance(0);
    }

    void equip(Player p, String name, Map<Integer, ItemStack> items) {
        reset(p);
        items.forEach((slot, stack) -> p.getInventory().setItem(slot, personalise(p, stack.clone())));
        boolean mace = items.values().stream().anyMatch(i -> i.getType() == Material.MACE);
        chosen.put(p.getUniqueId(), new Choice(name, mace));
        if (p.getGameMode() != GameMode.CREATIVE) p.setGameMode(GameMode.ADVENTURE);
        KitPvp.msg(p, "Equipped <yellow>" + name + "</yellow>. Trim or rename if you like, then walk through the portal (or /play). "
                + (mace ? "<light_purple>Mace arena." : "<aqua>Sword arena."));
    }

    /** Re-applies the player's saved trims and item names. */
    private ItemStack personalise(Player p, ItemStack stack) {
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        UUID id = p.getUniqueId();
        String custom = plugin.data.getString(plugin.path(id, "names." + stack.getType().name()));
        if (custom != null) meta.displayName(net.kyori.adventure.text.Component.text(custom));
        String trim = plugin.data.getString(plugin.path(id, "trims." + piece(stack.getType())));
        if (trim != null && meta instanceof ArmorMeta armor) {
            ArmorTrim t = trim(trim.split(",")[0], trim.split(",")[1]);
            if (t != null) armor.setTrim(t);
        }
        stack.setItemMeta(meta);
        return stack;
    }

    static String piece(Material m) {
        String n = m.name();
        return n.substring(n.lastIndexOf('_') + 1);
    }

    static ArmorTrim trim(String pattern, String material) {
        TrimPattern tp = RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_PATTERN).get(NamespacedKey.minecraft(pattern));
        TrimMaterial tm = RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_MATERIAL).get(NamespacedKey.minecraft(material));
        return tp == null || tm == null ? null : new ArmorTrim(tm, tp);
    }

    static String plain(net.kyori.adventure.text.Component c) { return PlainTextComponentSerializer.plainText().serialize(c); }

    /** Limits for player-made kits. Returns null if the kit is allowed. */
    static String problem(Map<Integer, ItemStack> items) {
        Map<Material, Integer> count = new HashMap<>();
        int spears = 0;
        for (ItemStack s : items.values()) {
            count.merge(s.getType(), s.getAmount(), Integer::sum);
            if (s.getType().name().endsWith("_SPEAR")) spears += s.getAmount();
        }
        if (count.containsKey(Material.MACE)) return "No maces in custom kits.";
        if (count.getOrDefault(Material.ENCHANTED_GOLDEN_APPLE, 0) > 2) return "Max 2 enchanted golden apples.";
        if (count.getOrDefault(Material.TOTEM_OF_UNDYING, 0) > 2) return "Max 2 totems.";
        if (count.getOrDefault(Material.ENDER_PEARL, 0) > 48) return "Max 3 stacks (48) of pearls.";
        if (count.getOrDefault(Material.GOLDEN_APPLE, 0) > 128) return "Max 2 stacks of golden apples.";
        if (count.getOrDefault(Material.COBWEB, 0) > 128) return "Max 2 stacks of cobwebs.";
        if (count.getOrDefault(Material.TNT_MINECART, 0) > 4) return "Max 4 TNT minecarts.";
        if (spears > 1) return "Max 1 spear.";
        if (spears > 0 && count.containsKey(Material.TNT_MINECART)) return "A kit with a spear cannot have TNT minecarts.";
        return null;
    }
}
