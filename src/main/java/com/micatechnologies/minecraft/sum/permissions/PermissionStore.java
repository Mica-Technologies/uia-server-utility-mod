package com.micatechnologies.minecraft.sum.permissions;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * Groups, who is in them, and what each may do.
 *
 * <p>A player's own entries come first, then their groups from the highest priority down. Within one
 * of those, the exact permission wins, then the nearest wildcard above it. Every method locks,
 * because WorldEdit's fast edits ask from other threads.
 */
final class PermissionStore {

    /** Everybody. Always looked at last. */
    static final String EVERYONE = "everyone";
    /** Players who are in no other group and are not operators. */
    static final String GUESTS = "guests";
    /** Server operators, without being added to it. */
    static final String OPS = "ops";

    static final class Group {
        int priority;
        String prefix = "";
        String suffix = "";
        final Set<String> includes = new TreeSet<>();
        final Map<String, Boolean> nodes = new TreeMap<>();

        Group(int priority) { this.priority = priority; }
    }

    static final class Player {
        String name = "";
        final Set<String> groups = new TreeSet<>();
        final Map<String, Boolean> nodes = new TreeMap<>();
    }

    /** What was decided, and the entry that decided it. */
    static final class Answer {
        final boolean allowed;
        final String entry;
        final String from;

        Answer(boolean allowed, String entry, String from) {
            this.allowed = allowed;
            this.entry = entry;
            this.from = from;
        }
    }

    private final Map<String, Group> groups = new TreeMap<>();
    private final Map<UUID, Player> players = new TreeMap<>();

    PermissionStore() {
        groups.put(EVERYONE, new Group(0));
        groups.put(GUESTS, new Group(10));
        groups.put(OPS, new Group(50));
    }

    static String key(String text) { return text.trim().toLowerCase(Locale.ROOT); }

    static boolean isBuiltIn(String group) {
        return EVERYONE.equals(group) || GUESTS.equals(group) || OPS.equals(group);
    }

    // --- Asking ---

    @Nullable
    synchronized Answer resolve(UUID player, boolean op, String node) {
        String wanted = key(node);
        Player own = players.get(player);
        if (own != null) {
            String entry = match(own.nodes, wanted);
            if (entry != null) return new Answer(own.nodes.get(entry), entry, "the player");
        }
        for (String name : groupsOf(player, op)) {
            Group group = groups.get(name);
            String entry = match(group.nodes, wanted);
            if (entry != null) return new Answer(group.nodes.get(entry), entry, "group " + name);
        }
        return null;
    }

    /** Every group that counts for this player, included ones too, in the order they are looked at. */
    synchronized List<String> groupsOf(UUID player, boolean op) {
        List<String> direct = new ArrayList<>();
        Player own = players.get(player);
        if (own != null) own.groups.stream().filter(groups::containsKey).forEach(direct::add);
        if (op && !direct.contains(OPS)) direct.add(OPS);
        if (direct.isEmpty()) direct.add(GUESTS);
        direct.remove(EVERYONE);
        direct.sort((a, b) -> Integer.compare(groups.get(b).priority, groups.get(a).priority));
        Set<String> all = new LinkedHashSet<>();
        for (String name : direct) addWithIncludes(name, all);
        all.remove(EVERYONE);
        all.add(EVERYONE);
        return new ArrayList<>(all);
    }

    private void addWithIncludes(String name, Set<String> into) {
        if (!groups.containsKey(name) || !into.add(name)) return;
        for (String included : groups.get(name).includes) addWithIncludes(included, into);
    }

    /** The entry that speaks for a permission: itself, {@code a.b.*} for a.b and all below it, or {@code *}. */
    @Nullable
    static String match(Map<String, Boolean> nodes, String wanted) {
        if (nodes.isEmpty()) return null;
        if (nodes.containsKey(wanted)) return wanted;
        for (int end = wanted.length(); end > 0; end = wanted.lastIndexOf('.', end - 1)) {
            String wildcard = wanted.substring(0, end) + ".*";
            if (nodes.containsKey(wildcard)) return wildcard;
        }
        return nodes.containsKey("*") ? "*" : null;
    }

    // --- Changing. Callers save afterwards. ---

    @Nullable
    synchronized Group group(String name) { return groups.get(key(name)); }

    synchronized Group createGroup(String name, int priority) {
        return groups.computeIfAbsent(key(name), k -> new Group(priority));
    }

    synchronized void deleteGroup(String name) {
        String gone = key(name);
        if (isBuiltIn(gone)) throw new IllegalArgumentException(gone);
        groups.remove(gone);
        groups.values().forEach(group -> group.includes.remove(gone));
        players.values().forEach(player -> player.groups.remove(gone));
    }

    synchronized Player player(UUID id, String name) {
        Player player = players.computeIfAbsent(id, k -> new Player());
        if (!name.isEmpty()) player.name = name;
        return player;
    }

    @Nullable
    synchronized Player knownPlayer(UUID id) { return players.get(id); }

    synchronized Collection<String> groupNames() { return new ArrayList<>(groups.keySet()); }

    synchronized List<String> members(String group) {
        List<String> names = new ArrayList<>();
        players.forEach((id, player) -> {
            if (player.groups.contains(key(group))) names.add(player.name.isEmpty() ? id.toString() : player.name);
        });
        return names;
    }

    /** Sets an entry, or takes it away when {@code value} is null. */
    synchronized void set(Map<String, Boolean> nodes, String node, @Nullable Boolean value) {
        if (value == null) nodes.remove(key(node));
        else nodes.put(key(node), value);
    }

    synchronized boolean change(Set<String> names, String name, boolean add) {
        return add ? names.add(key(name)) : names.remove(key(name));
    }

    // --- The file ---

    /** Throws if anything about the file is not as expected: half-read permissions are worse than none. */
    static PermissionStore read(File file) throws IOException {
        return fromJson(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
    }

    static PermissionStore fromJson(String text) throws IOException {
        try {
            JsonObject root = new JsonParser().parse(text).getAsJsonObject();
            PermissionStore store = new PermissionStore();
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("groups").entrySet()) {
                JsonObject from = entry.getValue().getAsJsonObject();
                Group group = store.createGroup(entry.getKey(), 0);
                group.priority = from.has("priority") ? from.get("priority").getAsInt() : group.priority;
                group.prefix = from.has("prefix") ? from.get("prefix").getAsString() : "";
                group.suffix = from.has("suffix") ? from.get("suffix").getAsString() : "";
                readNames(from, "includes", group.includes);
                readNodes(from, group.nodes);
            }
            if (root.has("players")) {
                for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("players").entrySet()) {
                    JsonObject from = entry.getValue().getAsJsonObject();
                    Player player = store.player(UUID.fromString(entry.getKey()),
                        from.has("name") ? from.get("name").getAsString() : "");
                    readNames(from, "groups", player.groups);
                    readNodes(from, player.nodes);
                }
            }
            return store;
        } catch (RuntimeException e) {
            throw new IOException("not a valid permissions file: " + e.getMessage(), e);
        }
    }

    private static void readNames(JsonObject from, String field, Set<String> into) {
        if (from.has(field)) from.getAsJsonArray(field).forEach(name -> into.add(key(name.getAsString())));
    }

    private static void readNodes(JsonObject from, Map<String, Boolean> into) {
        if (!from.has("permissions")) return;
        for (Map.Entry<String, JsonElement> entry : from.getAsJsonObject("permissions").entrySet()) {
            String value = entry.getValue().getAsString();
            // getAsBoolean reads anything unexpected, a typing slip included, as false.
            if (!"true".equals(value) && !"false".equals(value)) {
                throw new IllegalArgumentException(entry.getKey() + " must be true or false, not " + value);
            }
            into.put(key(entry.getKey()), Boolean.valueOf(value));
        }
    }

    synchronized String toJson() {
        JsonObject groupsOut = new JsonObject();
        groups.forEach((name, group) -> {
            JsonObject out = new JsonObject();
            out.addProperty("priority", group.priority);
            out.addProperty("prefix", group.prefix);
            out.addProperty("suffix", group.suffix);
            out.add("includes", names(group.includes));
            out.add("permissions", nodes(group.nodes));
            groupsOut.add(name, out);
        });
        JsonObject playersOut = new JsonObject();
        players.forEach((id, player) -> {
            if (player.groups.isEmpty() && player.nodes.isEmpty()) return;
            JsonObject out = new JsonObject();
            out.addProperty("name", player.name);
            out.add("groups", names(player.groups));
            out.add("permissions", nodes(player.nodes));
            playersOut.add(id.toString(), out);
        });
        JsonObject root = new JsonObject();
        root.add("groups", groupsOut);
        root.add("players", playersOut);
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root) + "\n";
    }

    /** Written beside the old file and then swapped in, so a crash cannot leave half a file. */
    void write(File file) throws IOException {
        Path target = file.toPath();
        Files.createDirectories(target.getParent());
        Path fresh = target.resolveSibling(file.getName() + ".new");
        Files.write(fresh, toJson().getBytes(StandardCharsets.UTF_8));
        Files.move(fresh, target, StandardCopyOption.REPLACE_EXISTING);
    }

    private static JsonArray names(Set<String> names) {
        JsonArray out = new JsonArray();
        names.forEach(out::add);
        return out;
    }

    private static JsonObject nodes(Map<String, Boolean> nodes) {
        JsonObject out = new JsonObject();
        nodes.forEach(out::addProperty);
        return out;
    }
}
