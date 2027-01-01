package com.micatechnologies.minecraft.sum.essentials;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.micatechnologies.minecraft.sum.jail.JailService;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongFunction;
import java.util.stream.Collectors;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.UsernameCache;

/** Who has played longest, died most and so on, from the statistics the game keeps of every player. */
final class Leaderboard {

    private static final int SHOWN = 10;
    /** The files are read at most this often, as anyone may ask. */
    private static final long FRESH_MS = 60_000L;

    private static final class Board {
        final LongFunction<String> format;
        /** Ends with * for every statistic that ends the same way. */
        final String statistic;

        Board(String statistic, LongFunction<String> format) {
            this.statistic = statistic;
            this.format = format;
        }

        long read(JsonObject stats) {
            if (!statistic.startsWith("*")) return number(stats.get(statistic));
            long sum = 0;
            for (Map.Entry<String, JsonElement> entry : stats.entrySet()) {
                if (entry.getKey().endsWith(statistic.substring(1))) sum += number(entry.getValue());
            }
            return sum;
        }

        /** Some statistics carry more than a number. */
        private static long number(JsonElement value) {
            if (value != null && value.isJsonObject()) value = value.getAsJsonObject().get("value");
            return value == null || !value.isJsonPrimitive() ? 0 : value.getAsLong();
        }
    }

    private static final Map<String, Board> BOARDS = new LinkedHashMap<>();

    static {
        BOARDS.put("playtime", new Board("stat.playOneMinute", ticks -> JailService.formatDuration(ticks / 1200L * 60_000L)));
        BOARDS.put("distance", new Board("*OneCm", cm -> String.format(Locale.US, "%,d blocks", cm / 100L)));
        BOARDS.put("deaths", new Board("stat.deaths", Long::toString));
        BOARDS.put("mobs", new Board("stat.mobKills", Long::toString));
        BOARDS.put("players", new Board("stat.playerKills", Long::toString));
        BOARDS.put("jumps", new Board("stat.jump", Long::toString));
    }

    private static Map<UUID, JsonObject> stats = new HashMap<>();
    private static long readAt;

    private Leaderboard() {}

    static List<String> names() { return new ArrayList<>(BOARDS.keySet()); }

    static void clear() {
        stats = new HashMap<>();
        readAt = 0;
    }

    static void show(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        String name = args.length == 0 ? "playtime" : args[0].toLowerCase(Locale.ROOT);
        Board board = BOARDS.get(name);
        if (board == null || args.length > 1) throw new WrongUsageException("/leaderboard [" + String.join("|", names()) + "]");
        long now = System.currentTimeMillis();
        if (now - readAt > FRESH_MS) {
            server.getPlayerList().getPlayers().forEach(player -> player.getStatFile().saveStatFile());
            stats = read(new File(server.getWorld(0).getSaveHandler().getWorldDirectory(), "stats"));
            readAt = now;
        }
        List<Map.Entry<String, Long>> top = top(board, UsernameCache.getMap());
        EssentialsCommand.good(sender, "Most " + name + ":");
        if (top.isEmpty()) EssentialsCommand.info(sender, "Nobody yet.");
        for (int i = 0; i < top.size(); i++) {
            EssentialsCommand.info(sender, (i + 1) + ". " + top.get(i).getKey() + ": "
                + board.format.apply(top.get(i).getValue()));
        }
    }

    private static List<Map.Entry<String, Long>> top(Board board, Map<UUID, String> names) {
        Map<String, Long> scores = new HashMap<>();
        stats.forEach((id, stat) -> {
            long score = board.read(stat);
            if (score > 0 && names.containsKey(id)) scores.put(names.get(id), score);
        });
        return scores.entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
            .limit(SHOWN).collect(Collectors.toList());
    }

    static long score(String board, JsonObject stats) { return BOARDS.get(board).read(stats); }

    private static Map<UUID, JsonObject> read(File folder) {
        Map<UUID, JsonObject> out = new HashMap<>();
        File[] files = folder.listFiles((dir, file) -> file.endsWith(".json"));
        for (File file : files == null ? new File[0] : files) {
            try {
                out.put(UUID.fromString(file.getName().replace(".json", "")), new JsonParser()
                    .parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)).getAsJsonObject());
            } catch (IOException | RuntimeException e) {
                // One player's broken file should not hide everyone else.
                com.micatechnologies.minecraft.sum.Sum.LOGGER.warn("[essentials] can't read {}: {}", file, e.toString());
            }
        }
        return out;
    }
}
