package kitpvp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public final class KitPvp extends JavaPlugin {
    Kits kits;
    Arenas arenas;
    Extras extras;
    Menus menus;
    Board board;
    Listeners listeners;
    YamlConfiguration data;
    private File dataFile;
    private boolean dirty;
    private NamespacedKey tagKey;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        tagKey = new NamespacedKey(this, "item");
        dataFile = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        kits = new Kits(this);
        arenas = new Arenas(this);
        extras = new Extras(this);
        menus = new Menus(this);
        board = new Board(this);
        arenas.load();

        listeners = new Listeners(this);
        getServer().getPluginManager().registerEvents(listeners, this);
        getServer().getPluginManager().registerEvents(menus, this);
        Commands commands = new Commands(this);
        for (String name : getDescription().getCommands().keySet()) {
            getCommand(name).setExecutor(commands);
            getCommand(name).setTabCompleter(commands);
        }
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            arenas.tick();
            extras.tick();
            board.tick();
        }, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, this::flush, 600L, 600L);
    }

    @Override
    public void onDisable() {
        if (arenas != null) arenas.cleanAll();
        if (extras != null) extras.shutdown();
        flush();
    }

    void changed() { dirty = true; }

    void flush() {
        if (!dirty) return;
        try { data.save(dataFile); dirty = false; }
        catch (IOException e) { getLogger().severe("Could not save data.yml: " + e.getMessage()); }
    }

    String path(UUID id, String key) { return "players." + id + "." + key; }
    int kills(UUID id) { return data.getInt(path(id, "kills")); }

    static Component mm(String text) {
        return MiniMessage.miniMessage().deserialize(text).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    static void msg(Player p, String text) { p.sendMessage(mm("<dark_gray>[<gold>Unstable FFA<dark_gray>] <gray>" + text)); }

    static ItemStack item(Material type, String name, String... lore) {
        ItemStack stack = new ItemStack(type);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        meta.displayName(mm(name));
        List<Component> lines = Arrays.stream(lore).map(KitPvp::mm).toList();
        meta.lore(lines);
        stack.setItemMeta(meta);
        return stack;
    }

    ItemStack tagged(ItemStack stack, String tag) {
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().set(tagKey, PersistentDataType.STRING, tag);
        stack.setItemMeta(meta);
        return stack;
    }

    String tag(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return null;
        return stack.getItemMeta().getPersistentDataContainer().get(tagKey, PersistentDataType.STRING);
    }
}
