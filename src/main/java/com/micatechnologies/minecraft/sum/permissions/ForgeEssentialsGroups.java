package com.micatechnologies.minecraft.sum.permissions;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.micatechnologies.minecraft.sum.Sum;
import com.micatechnologies.minecraft.sum.permissions.PermissionStore.Group;
import com.micatechnologies.minecraft.sum.permissions.PermissionStore.Player;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.GameRules;

/**
 * Reads groups, members and building rights from the {@code permissions.json} ForgeEssentials saves.
 * Written from that file and the public documentation, not from ForgeEssentials' code.
 */
final class ForgeEssentialsGroups {

    private static final Pattern IDENT = Pattern.compile("\\(([0-9a-fA-F-]{36})\\|(.*)\\)");
    private static final Pattern PROTECTION = Pattern.compile("fe\\.protection\\.((break|place|interact|use|trample)\\..+|\\*)");
    private static final String GROUP_PREFIX = "fe.internal.";

    /** True when fire was not allowed to spread. */
    boolean fireKept;
    /** Settings with no counterpart, left out. */
    int left;

    private ForgeEssentialsGroups() {}

    static void read(File file, PermissionStore into, MinecraftServer server) throws IOException {
        ForgeEssentialsGroups run;
        try {
            run = convert(new JsonParser().parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8))
                .getAsJsonObject(), into);
        } catch (RuntimeException e) {
            // Building rights are in there, so this must not pass for "no groups".
            throw new IOException("ForgeEssentials' " + file + " can't be read: " + e.getMessage(), e);
        }
        if (run.fireKept) {
            GameRules rules = server.getWorld(0).getGameRules();
            rules.setOrCreateGameRule("doFireTick", "false");
            Sum.LOGGER.info("[permissions] ForgeEssentials kept fire from spreading, so the game rule doFireTick is now false.");
        }
        Sum.LOGGER.info("[permissions] brought ForgeEssentials' groups over: {}. {} ForgeEssentials setting(s) have no "
            + "counterpart here and were left out. Its file was not changed.", into.groupNames(), run.left);
    }

    static ForgeEssentialsGroups convert(JsonObject from, PermissionStore into) {
        ForgeEssentialsGroups run = new ForgeEssentialsGroups();
        JsonObject groups = from.has("groupPermissions") ? from.getAsJsonObject("groupPermissions") : new JsonObject();
        // _PLAYERS_ is everyone as well, and counts for more than _ALL_, so it goes second.
        for (String name : new String[] {"_ALL_", "_PLAYERS_"}) {
            if (groups.has(name)) run.group(groups.getAsJsonObject(name), into.group(PermissionStore.EVERYONE), into, false);
        }
        for (Map.Entry<String, JsonElement> entry : groups.entrySet()) {
            String name = entry.getKey();
            JsonObject nodes = entry.getValue().getAsJsonObject();
            if ("_GUESTS_".equals(name)) {
                run.group(nodes, into.group(PermissionStore.GUESTS), into, true);
            } else if ("_OPS_".equals(name)) {
                run.group(nodes, into.group(PermissionStore.OPS), into, true);
            } else if (!name.startsWith("_") && !name.startsWith("faction_")) {
                run.group(nodes, into.createGroup(name, 20), into, true);
            }
        }
        run.members(from, into);
        run.players(from, into);
        run.world(from, into);
        return run;
    }

    private void group(JsonObject nodes, Group group, PermissionStore store, boolean describe) {
        if (describe) {
            group.prefix = text(nodes, GROUP_PREFIX + "prefix", "");
            group.suffix = text(nodes, GROUP_PREFIX + "suffix", "");
            group.priority = (int) Double.parseDouble(text(nodes, GROUP_PREFIX + "group.priority", "" + group.priority));
            for (String included : text(nodes, GROUP_PREFIX + "group.includes", "").split(",")) {
                if (!included.trim().isEmpty()) group.includes.add(PermissionStore.key(included));
            }
        }
        group.nodes.putAll(convertNodes(nodes));
    }

    private Map<String, Boolean> convertNodes(JsonObject nodes) {
        Map<String, Boolean> out = new LinkedHashMap<>();
        nodes.entrySet().forEach(entry -> {
            String value = entry.getValue().getAsString();
            String node = convert(entry.getKey());
            if (node == null || !"true".equals(value) && !"false".equals(value)) {
                if (!entry.getKey().startsWith(GROUP_PREFIX)) left++;
                return;
            }
            out.put(PermissionStore.key(node), Boolean.valueOf(value));
        });
        // ForgeEssentials lists what is refused one by one, and "*" there is about commands. Here it
        // would also refuse every kind of protection ForgeEssentials never had.
        if (Boolean.FALSE.equals(out.get("*"))) out.putIfAbsent("sum.protect.*", true);
        // It writes thousands of entries that say what holds anyway.
        List<String> protection = new ArrayList<>();
        for (String node : out.keySet()) {
            if (node.startsWith("sum.protect.") && !"sum.protect.*".equals(node)) protection.add(node);
        }
        protection.sort((a, b) -> Integer.compare(b.length(), a.length()));
        for (String node : protection) {
            boolean value = out.remove(node);
            String nearest = PermissionStore.match(out, node);
            if (nearest == null || out.get(nearest) != value) out.put(node, value);
        }
        return out;
    }

    /** SUM's name for a ForgeEssentials permission, or null if it has none. Others stay as they are. */
    @Nullable
    static String convert(String node) {
        if (!node.startsWith("fe.")) return node;
        Matcher protection = PROTECTION.matcher(node);
        if (protection.matches()) {
            String rest = protection.group(1);
            // interact.minecraft.chest.* covers each variant of a chest. Here the block alone does.
            if (rest.endsWith(".*") && rest.split("\\.").length > 3) rest = rest.substring(0, rest.length() - 2);
            return "sum.protect." + rest;
        }
        if ("fe.protection.pvp".equals(node)) return "sum.protect.pvp";
        if ("fe.protection.explosion".equals(node)) return "sum.protect.explosion";
        if ("fe.chat.usecolor".equals(node)) return "sum.chat.color";
        if ("fe.teleport.tp".equals(node)) return "command.tp";
        if ("fe.multiworld.teleport".equals(node)) return "sum.world.teleport";
        if (node.startsWith("fe.commands.") && node.indexOf('.', 12) < 0 && !node.endsWith("*")) {
            return "command." + node.substring(12);
        }
        return null;
    }

    private void members(JsonObject from, PermissionStore into) {
        if (!from.has("playerGroups")) return;
        for (Map.Entry<String, JsonElement> entry : from.getAsJsonObject("playerGroups").entrySet()) {
            Player player = player(entry.getKey(), into);
            if (player == null) continue;
            for (JsonElement group : entry.getValue().getAsJsonArray()) {
                if (into.group(group.getAsString()) != null) player.groups.add(PermissionStore.key(group.getAsString()));
            }
        }
    }

    private void players(JsonObject from, PermissionStore into) {
        if (!from.has("playerPermissions")) return;
        for (Map.Entry<String, JsonElement> entry : from.getAsJsonObject("playerPermissions").entrySet()) {
            Player player = player(entry.getKey(), into);
            if (player != null) player.nodes.putAll(convertNodes(entry.getValue().getAsJsonObject()));
        }
    }

    @Nullable
    private static Player player(String ident, PermissionStore into) {
        Matcher m = IDENT.matcher(ident);
        return m.matches() ? into.player(UUID.fromString(m.group(1)), m.group(2)) : null;
    }

    /** Explosions and fire that no player started went by what an ordinary player has. */
    private void world(JsonObject from, PermissionStore into) {
        Group guests = into.group(PermissionStore.GUESTS);
        Group everyone = into.group(PermissionStore.EVERYONE);
        if (Boolean.FALSE.equals(guests.nodes.get("sum.protect.explosion"))) {
            everyone.nodes.put("sum.protect.explosion", false);
        }
        // What someone in no group may do, everyone may.
        if (Boolean.TRUE.equals(guests.nodes.get("sum.chat.color"))) everyone.nodes.put("sum.chat.color", true);
        JsonObject groups = from.has("groupPermissions") ? from.getAsJsonObject("groupPermissions") : new JsonObject();
        for (String name : new String[] {"_GUESTS_", "_PLAYERS_", "_ALL_"}) {
            if (groups.has(name) && "false".equals(text(groups.getAsJsonObject(name), "fe.protection.fire.spread", ""))) {
                fireKept = true;
            }
        }
        if (!from.has("worldZones") || !from.get("worldZones").isJsonObject()) return;
        for (Map.Entry<String, JsonElement> zone : from.getAsJsonObject("worldZones").entrySet()) {
            JsonElement areas = zone.getValue().getAsJsonObject().get("areaZones");
            if (areas != null && areas.isJsonArray() && areas.getAsJsonArray().size() > 0) {
                Sum.LOGGER.warn("[permissions] ForgeEssentials had {} protected area(s) in dimension {}. SUM has no areas "
                    + "with rules of their own, so they now follow the same rules as everywhere else.",
                    areas.getAsJsonArray().size(), zone.getKey());
            }
        }
    }

    private static String text(JsonObject from, String name, String fallback) {
        return from.has(name) ? from.get(name).getAsString() : fallback;
    }
}
