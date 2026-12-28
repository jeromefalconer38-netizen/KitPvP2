package kitpvp;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.*;

final class Commands implements TabExecutor {
    private final KitPvp plugin;

    Commands(KitPvp plugin) { this.plugin = plugin; }

    private static String join(String[] a, int from, int to) { return String.join(" ", Arrays.copyOfRange(a, from, to)); }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Run this in game.");
            return true;
        }
        switch (command.getName()) {
            case "kit" -> {
                if (args.length == 0) plugin.menus.kits(p, 0);
                else {
                    Kits.Kit kit = plugin.kits.find(join(args, 0, args.length));
                    if (kit == null) KitPvp.msg(p, "<red>No such kit."); else plugin.menus.choose(p, kit);
                }
            }
            case "mykit" -> plugin.menus.myKits(p);
            case "play" -> {
                if (plugin.arenas.isArena(p.getWorld())) KitPvp.msg(p, "You are already fighting.");
                else plugin.arenas.enter(p);
            }
            case "lobby" -> {
                if (plugin.arenas.isArena(p.getWorld()) && !p.isOp() && plugin.listeners.recentAttacker(p) != null) KitPvp.msg(p, "<red>You are in combat.");
                else { plugin.extras.dropCrown(p); plugin.arenas.toLobby(p); }
            }
            case "music" -> {
                String a = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
                if (a.equals("skip")) plugin.extras.skip(p);
                else plugin.extras.setMusic(p, a.equals("on") || (!a.equals("off") && !plugin.extras.musicOn(p)));
            }
            case "nickskin" -> {
                String a = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "ask";
                if (!List.of("on", "off", "ask").contains(a)) return false;
                plugin.menus.setNickPref(p, a);
                if (a.equals("off")) plugin.extras.undisguise(p);
                KitPvp.msg(p, "Nick & skin: <yellow>" + a);
            }
            case "stats" -> KitPvp.msg(p, "Player kills: <yellow>" + plugin.kills(p.getUniqueId()));
            case "announce" -> plugin.menus.announce(p, "chat");
            case "oppower" -> {
                boolean on = !plugin.extras.powered.contains(p.getUniqueId());
                plugin.extras.setPowers(p, on);
                if (on) p.getInventory().addItem(plugin.extras.cannon());
                KitPvp.msg(p, on ? "<green>Operator powers on." : "<red>Operator powers off.");
            }
            case "orbital" -> p.getInventory().addItem(plugin.extras.cannon());
            case "kitadmin" -> { return kitAdmin(p, args); }
            case "kitpvp" -> { return serverAdmin(p, args); }
            default -> { return false; }
        }
        return true;
    }

    private boolean kitAdmin(Player p, String[] args) {
        if (args.length == 0) return false;
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("list")) {
            for (Kits.Kit k : plugin.kits.all.values()) {
                KitPvp.msg(p, "<yellow>" + k.name + "</yellow> items=" + k.items.size() + " lock=" + k.lock + " skin=" + (k.skin.isEmpty() ? "-" : k.skin));
            }
            return true;
        }
        if (args.length < 2) return false;
        if (sub.equals("add")) {
            String name = join(args, 1, args.length);
            if (!name.matches("[A-Za-z0-9 _]{1,24}") || Kits.norm(name).isEmpty()) KitPvp.msg(p, "<red>Use up to 24 letters, numbers and spaces.");
            else if (plugin.kits.find(name) != null) KitPvp.msg(p, "<red>That kit already exists.");
            else { plugin.kits.create(name); KitPvp.msg(p, "<green>Added. Fill your inventory, then /kitadmin save " + name); }
            return true;
        }
        boolean hasValue = sub.equals("lock") || sub.equals("skin");
        if (hasValue && args.length < 3) return false;
        Kits.Kit kit = plugin.kits.find(join(args, 1, hasValue ? args.length - 1 : args.length));
        if (kit == null) { KitPvp.msg(p, "<red>No such kit. See /kitadmin list"); return true; }
        String value = args[args.length - 1];
        switch (sub) {
            case "save" -> {
                Map<Integer, org.bukkit.inventory.ItemStack> items = plugin.kits.snapshot(p);
                if (items.isEmpty()) { KitPvp.msg(p, "<red>Your inventory is empty."); return true; }
                kit.items.clear();
                kit.items.putAll(items);
                KitPvp.msg(p, "<green>Saved " + items.size() + " slots to " + kit.name + (kit.mace() ? " (mace arena)" : " (sword arena)"));
            }
            case "load" -> {
                p.getInventory().clear();
                kit.items.forEach((slot, stack) -> p.getInventory().setItem(slot, stack.clone()));
                KitPvp.msg(p, "Loaded " + kit.name + ". Change it, then /kitadmin save " + kit.name);
            }
            case "delete" -> { plugin.kits.all.remove(kit.id); KitPvp.msg(p, "<red>Deleted " + kit.name); }
            case "icon" -> {
                Material held = p.getInventory().getItemInMainHand().getType();
                if (held.isAir()) { KitPvp.msg(p, "<red>Hold the item you want as the icon."); return true; }
                kit.icon = held;
                KitPvp.msg(p, "<green>Icon updated.");
            }
            case "lock" -> {
                try { kit.lock = Math.max(0, Integer.parseInt(value)); }
                catch (NumberFormatException e) { return false; }
                KitPvp.msg(p, kit.name + " now needs " + kit.lock + " kills.");
            }
            case "skin" -> {
                kit.skin = value.equalsIgnoreCase("none") ? "" : value;
                KitPvp.msg(p, kit.name + " skin: " + (kit.skin.isEmpty() ? "none" : kit.skin));
            }
            default -> { return false; }
        }
        plugin.kits.save();
        return true;
    }

    private boolean serverAdmin(Player p, String[] args) {
        if (args.length == 0) return false;
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "nextmap" -> plugin.arenas.nextMap();
            case "cleanup" -> plugin.arenas.cleanNow();
            case "crown" -> {
                Player target = args.length > 1 ? org.bukkit.Bukkit.getPlayerExact(args[1]) : p;
                if (target == null || !plugin.arenas.isArena(target.getWorld())) KitPvp.msg(p, "<red>That player must be in an arena.");
                else plugin.extras.passCrown(target);
            }
            case "addspawn" -> {
                Arenas.ArenaMap map = plugin.arenas.mapOf(p.getWorld());
                if (map == null) { KitPvp.msg(p, "<red>Stand in an arena first."); return true; }
                Location l = p.getLocation();
                List<String> list = new ArrayList<>(plugin.data.getStringList("spawns." + map.id));
                list.add(l.getX() + "," + l.getY() + "," + l.getZ());
                plugin.data.set("spawns." + map.id, list);
                plugin.changed();
                KitPvp.msg(p, "<green>Spawn " + list.size() + " added for " + map.title);
            }
            case "clearspawns" -> {
                Arenas.ArenaMap map = plugin.arenas.mapOf(p.getWorld());
                if (map == null) { KitPvp.msg(p, "<red>Stand in an arena first."); return true; }
                plugin.data.set("spawns." + map.id, null);
                plugin.changed();
                KitPvp.msg(p, "Spawns cleared for " + map.title);
            }
            case "status" -> KitPvp.msg(p, plugin.arenas.status());
            default -> { return false; }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        switch (command.getName()) {
            case "kit" -> plugin.kits.all.values().forEach(k -> options.add(k.name.replace(" ", "")));
            case "music" -> options.addAll(List.of("on", "off", "skip"));
            case "nickskin" -> options.addAll(List.of("on", "off", "ask"));
            case "kitadmin" -> {
                if (args.length == 1) options.addAll(List.of("save", "add", "delete", "load", "icon", "lock", "skin", "list"));
                else if (args.length == 2) plugin.kits.all.values().forEach(k -> options.add(k.name.replace(" ", "")));
            }
            case "kitpvp" -> { if (args.length == 1) options.addAll(List.of("nextmap", "cleanup", "crown", "addspawn", "clearspawns", "status")); }
            default -> {}
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }
}
