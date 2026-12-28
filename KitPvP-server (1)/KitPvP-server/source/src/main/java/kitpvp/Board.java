package kitpvp;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.util.*;

/** The sidebar scoreboard. Each player gets their own, updated once a second. */
final class Board {
    private final KitPvp plugin;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();

    Board(KitPvp plugin) { this.plugin = plugin; }

    void tick() { Bukkit.getOnlinePlayers().forEach(this::update); }

    void remove(Player p) { boards.remove(p.getUniqueId()); }

    private void update(Player p) {
        Scoreboard board = boards.computeIfAbsent(p.getUniqueId(), id -> {
            Scoreboard fresh = Bukkit.getScoreboardManager().getNewScoreboard();
            Objective o = fresh.registerNewObjective("unstable", Criteria.DUMMY,
                    KitPvp.mm("<gradient:#ff2d55:#ffb300><bold>UNSTABLE FFA</bold></gradient>"));
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            o.numberFormat(NumberFormat.blank());
            return fresh;
        });
        if (p.getScoreboard() != board) p.setScoreboard(board);

        UUID id = p.getUniqueId();
        int kills = plugin.kills(id);
        int deaths = plugin.data.getInt(plugin.path(id, "deaths"));
        String ratio = String.format(Locale.ROOT, "%.2f", (double) kills / Math.max(1, deaths));
        Kits.Choice kit = plugin.kits.chosen.get(id);
        Player crown = plugin.extras.crown == null ? null : Bukkit.getPlayer(plugin.extras.crown);
        int next = plugin.arenas.secondsToRotate();
        int unlock = plugin.kits.all.values().stream().mapToInt(k -> k.lock).filter(lock -> lock > kills).min().orElse(0);

        String[] lines = {
                "<dark_gray><strikethrough>                    ",
                "<gray>Kills: <green>" + kills,
                "<gray>Deaths: <red>" + deaths,
                "<gray>K/D: <yellow>" + ratio,
                "<gray>Next unlock: <aqua>" + (unlock == 0 ? "all done" : kills + "/" + unlock),
                " ",
                "<gray>Kit: <white>" + (kit == null ? "none" : kit.name()),
                "<gold>\u265B <gray>Crown: <yellow>" + (crown == null ? "nobody" : crown.getName()),
                "  ",
                "<gray>Map: <light_purple>" + plugin.arenas.current().title,
                "<gray>Next map: <white>" + next / 60 + ":" + String.format("%02d", next % 60),
                "<gray>Online: <green>" + Bukkit.getOnlinePlayers().size(),
                "<dark_gray><strikethrough>                    "
        };
        Objective o = board.getObjective("unstable");
        for (int i = 0; i < lines.length; i++) {
            Score score = o.getScore("line" + i);
            score.setScore(lines.length - i);
            score.customName(KitPvp.mm(lines[i]));
        }
    }
}
