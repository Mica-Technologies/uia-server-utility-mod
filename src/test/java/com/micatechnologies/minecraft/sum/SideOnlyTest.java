package com.micatechnologies.minecraft.sum;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Finds calls to what Forge strips from one side. They compile, and work on the other side, so
 * nothing but a crash would tell. The dedicated server lacks what is marked for the client, and the
 * client, single-player included, lacks what is marked for the server.
 */
class SideOnlyTest {

    /** Classes only a client loads, by how they are named. */
    private static final String CLIENT_CLASS =
        ".*(/(Gui|TESR|Render|Model)[A-Z]\\w*|ClientHandler|ClientProxy|Renderer|Hud|HudStateTracker|TextField|Keybinds?"
            + "|RefocusClickGobbler|SumOneConfig|ClientMirror|MusicTickerMusicType|MusicDelays)(\\$\\w+)?";

    private final Map<String, ClassNode> classes = new HashMap<>();

    @Test
    void nothingCallsWhatTheOtherSideLacks() throws IOException {
        Path root = Paths.get("build/classes/java/main");
        List<Path> files;
        try (Stream<Path> walk = Files.walk(root)) {
            files = walk.filter(path -> path.toString().endsWith(".class")).collect(Collectors.toList());
        }
        TreeSet<String> found = new TreeSet<>();
        int calls = 0;
        for (Path file : files) {
            ClassNode in = find(root.relativize(file).toString().replace('\\', '/').replace(".class", ""));
            for (MethodNode method : in.methods) {
                String own = side(method.visibleAnnotations, in);
                // The game only calls onDataPacket on a client.
                if (own == null && (in.name.matches(CLIENT_CLASS) || method.name.equals("onDataPacket"))) own = "CLIENT";
                for (AbstractInsnNode step : method.instructions.toArray()) {
                    String needs = null;
                    String what = null;
                    if (step instanceof MethodInsnNode) {
                        MethodInsnNode call = (MethodInsnNode) step;
                        needs = sideOf(call.owner, call.name, call.desc, false);
                        what = call.owner + "." + call.name;
                        calls++;
                    } else if (step instanceof FieldInsnNode) {
                        FieldInsnNode use = (FieldInsnNode) step;
                        needs = sideOf(use.owner, use.name, use.desc, true);
                        what = use.owner + "." + use.name;
                    }
                    // How a packet that only clients receive hands over to its client half.
                    boolean handOver = method.name.equals("onMessage") && what != null && what.matches(".*\\$Client(Handler|Dispatch)\\.\\w+");
                    if (needs != null && !needs.equals(own) && !handOver) {
                        found.add(in.name.substring(in.name.lastIndexOf('/') + 1) + "." + method.name + " uses " + what
                            + ", which only a " + needs + " has");
                    }
                }
            }
        }
        assertTrue(calls > 10_000, "looked at only " + calls + " calls");
        assertEquals("SERVER", sideOf("net/minecraft/server/management/UserListBans", "isEmpty", "()Z", false));
        assertEquals("", String.join("\n", found));
    }

    private static String side(List<AnnotationNode> annotations, ClassNode in) {
        for (List<AnnotationNode> list : java.util.Arrays.asList(annotations, in.visibleAnnotations)) {
            if (list == null) continue;
            for (AnnotationNode one : list) {
                if (one.desc.endsWith("/SideOnly;")) return ((String[]) one.values.get(1))[1];
            }
        }
        return null;
    }

    private String sideOf(String owner, String name, String desc, boolean field) throws IOException {
        Deque<String> next = new ArrayDeque<>();
        next.add(owner);
        while (!next.isEmpty()) {
            ClassNode in = find(next.poll());
            if (in == null) continue;
            if (field) {
                for (FieldNode one : in.fields) {
                    if (one.name.equals(name) && one.desc.equals(desc)) return side(one.visibleAnnotations, in);
                }
            } else {
                for (MethodNode one : in.methods) {
                    if (one.name.equals(name) && one.desc.equals(desc)) return side(one.visibleAnnotations, in);
                }
            }
            if (in.superName != null) next.add(in.superName);
            next.addAll(in.interfaces);
        }
        return null;
    }

    /** Only the game's classes and SUM's own. Null for any other. */
    private ClassNode find(String name) throws IOException {
        if (!name.startsWith("net/minecraft") && !name.startsWith("com/micatechnologies/")) return null;
        if (classes.containsKey(name)) return classes.get(name);
        ClassNode read = null;
        // As a resource: loading the classes themselves would start the game up.
        try (InputStream in = SideOnlyTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
            if (in != null) {
                read = new ClassNode();
                new ClassReader(org.apache.commons.io.IOUtils.toByteArray(in)).accept(read, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
            }
        }
        classes.put(name, read);
        return read;
    }
}
