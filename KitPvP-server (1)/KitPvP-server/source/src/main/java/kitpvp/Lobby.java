package kitpvp;

import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

final class Lobby {
    private static void set(World w, int x, int y, int z, Material m) { w.getBlockAt(x, y, z).setType(m, false); }

    static void build(World w) {
        int r = 26;
        for (int x = -r - 1; x <= r + 1; x++) for (int z = -r - 1; z <= r + 1; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d > r + 0.5) continue;
            Material floor = d < 4 ? Material.GILDED_BLACKSTONE
                    : d < 5 ? Material.GOLD_BLOCK
                    : (int) d % 7 == 0 ? Material.SEA_LANTERN
                    : (int) d % 7 < 3 ? Material.POLISHED_DEEPSLATE : Material.POLISHED_BLACKSTONE_BRICKS;
            if (x == 0 || z == 0) floor = d < 4 ? floor : Material.QUARTZ_BRICKS;
            set(w, x, 100, z, floor);
            set(w, x, 99, z, Material.DEEPSLATE_TILES);
            if (d < r - 6) set(w, x, 98, z, Material.BLACKSTONE);
            if (d < r - 14) set(w, x, 97, z, Material.BLACKSTONE);
            if (d > r - 0.8) {
                set(w, x, 101, z, Material.POLISHED_BLACKSTONE_BRICK_WALL);
                for (int y = 102; y <= 112; y++) set(w, x, y, z, Material.BARRIER);
            }
        }
        // ring of pillars with soul lanterns
        for (int i = 0; i < 12; i++) {
            int x = (int) Math.round(Math.cos(i * Math.PI / 6 + Math.PI / 12) * 22);
            int z = (int) Math.round(Math.sin(i * Math.PI / 6 + Math.PI / 12) * 22);
            set(w, x, 101, z, Material.CHISELED_POLISHED_BLACKSTONE);
            for (int y = 102; y <= 106; y++) set(w, x, y, z, Material.QUARTZ_PILLAR);
            set(w, x, 107, z, Material.CRYING_OBSIDIAN);
            set(w, x, 108, z, Material.SOUL_LANTERN);
        }
        // crown monument
        set(w, 0, 101, 0, Material.GILDED_BLACKSTONE);
        set(w, 0, 102, 0, Material.GOLD_BLOCK);
        for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            set(w, o[0], 103, o[1], Material.GOLD_BLOCK);
            set(w, o[0], 104, o[1], Material.LANTERN);
        }
        set(w, 0, 103, 0, Material.EMERALD_BLOCK);
        // portal arch
        for (int x = -4; x <= 4; x++) for (int y = 101; y <= 107; y++) {
            if (Math.abs(x) >= 3 || y >= 106) set(w, x, y, -20, Math.abs(x) == 3 || y == 106 ? Material.CRYING_OBSIDIAN : Material.PURPUR_PILLAR);
        }
        set(w, -2, 105, -20, Material.AMETHYST_BLOCK);
        set(w, 2, 105, -20, Material.AMETHYST_BLOCK);
        // two workshops
        for (int cx : new int[]{-13, 13}) {
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                set(w, cx + dx, 100, dz, Material.DARK_OAK_PLANKS);
                set(w, cx + dx, 105, dz, Math.abs(dx) == 2 || Math.abs(dz) == 2 ? Material.DARK_OAK_SLAB : Material.OCHRE_FROGLIGHT);
                if (Math.abs(dx) == 2 && Math.abs(dz) == 2) for (int y = 101; y <= 104; y++) set(w, cx + dx, y, dz, Material.DARK_OAK_FENCE);
            }
        }
        set(w, -13, 101, 0, Material.SMITHING_TABLE);
        set(w, -13, 101, -1, Material.BLAST_FURNACE);
        set(w, 13, 101, 0, Material.ANVIL);
        set(w, 13, 101, -1, Material.GRINDSTONE);
        // planters
        for (int[] c : new int[][]{{-9, 14}, {9, 14}, {-14, -12}, {14, -12}}) {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(w, c[0] + dx, 101, c[1] + dz, Material.MOSS_BLOCK);
            for (int y = 102; y <= 104; y++) set(w, c[0], y, c[1], Material.CHERRY_LOG);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int y = 104; y <= 106; y++) {
                if (Math.abs(dx) + Math.abs(dz) + (y - 104) > 3 || (dx == 0 && dz == 0 && y == 104)) continue;
                Leaves leaves = (Leaves) Material.CHERRY_LEAVES.createBlockData();
                leaves.setPersistent(true);
                w.getBlockAt(c[0] + dx, y, c[1] + dz).setBlockData(leaves, false);
            }
        }
        label(w, 0.5, 106.5, 0.5, "<gradient:#ffd700:#ff6a00><bold>UNSTABLE FFA</bold></gradient>\n<gray>Hold the crown. Earn your kits.");
        label(w, 0.5, 108.5, -19.5, "<light_purple><bold>FIGHT</bold>\n<gray>Pick a kit, then walk through");
        label(w, -12.5, 103, 0.5, "<aqua><bold>Armor Trims</bold>\n<gray>Right-click the smithing table");
        label(w, 13.5, 103, 0.5, "<yellow><bold>Name Your Gear</bold>\n<gray>Right-click the anvil");
    }

    private static void label(World w, double x, double y, double z, String text) {
        w.spawn(new Location(w, x, y, z), TextDisplay.class, t -> {
            t.text(KitPvp.mm(text));
            t.setBillboard(Display.Billboard.CENTER);
        });
    }

    static ItemStack guide() {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta meta = (BookMeta) book.getItemMeta();
        meta.setTitle("Unstable FFA Guide");
        meta.setAuthor("Unstable FFA");
        String[] pages = {
            "<gold><bold>Unstable FFA</bold></gold><black>\n\n1. Use the compass or /kit\n2. Trim and name your gear\n3. Walk through the portal or /play\n\n/lobby to come back",
            "<dark_red><bold>Unlocks</bold></dark_red><black> (player kills)\n\nFlameFragsCart: 100\nTheobaldthebird: 100\nShoebilly: 200\nNullCommander: 200\nWemmbu: 300\n\n/stats shows yours",
            "<dark_purple><bold>Arenas</bold></dark_purple><black>\n\nMace kits and sword kits fight in separate arenas.\n\nThe map changes every hour. Placed blocks are cleared every 20 minutes.",
            "<gold><bold>The Crown</bold></gold><black>\n\nThe holder gets Speed III, Resistance III and harder crits.\n\nIt moves every 20 minutes, or when the holder dies.",
            "<dark_blue><bold>Your own kits</bold></dark_blue><black>\n\n/mykit\n\nNo mace. 2 egaps, 2 totems, 48 pearls, 128 gapples, 128 webs, 4 carts, 1 spear (not with carts).",
            "<dark_green><bold>Extras</bold></dark_green><black>\n\n/music on, off, skip\n/nickskin on, off, ask\n\nTNT carts do at most 4.5 hearts.",
            "<black><bold>Map credits</bold>\n\nVia abfielder.\nNull Base: pawaaz\nLaw HQ: Itz_HuskyYT\nNorthern Council: Lifeless_Guard, credit to kst"
        };
        for (String page : pages) meta.addPages((Component) KitPvp.mm(page));
        book.setItemMeta(meta);
        return book;
    }
}
