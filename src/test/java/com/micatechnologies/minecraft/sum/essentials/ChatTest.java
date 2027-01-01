package com.micatechnologies.minecraft.sum.essentials;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.FMLInjectionData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChatTest {

    /** What Forge has set up by the time a server runs. */
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        Bootstrap.register();
        Field home = FMLInjectionData.class.getDeclaredField("minecraftHome");
        home.setAccessible(true);
        if (home.get(null) == null) home.set(null, new File("."));
    }

    @Test
    void theFilterCoversWholeWords() {
        WordFilter filter = new WordFilter(new String[] {"darn\\S*", "heck", "!zap", "(", "", "x*"}, "#");
        assertEquals("#### no, ######## it", filter.clean("Heck no, darnedly it"));
        assertEquals("heckler", filter.clean("heckler"));
        assertEquals("un###ped", filter.clean("unzapped"));
        String fine = "nothing here";
        assertEquals(fine, filter.clean(fine));
        assertEquals("oh ####", filter.cleanColored("oh he&cck"));
        assertEquals("&aoh ####", filter.cleanColored("&aoh heck"));
    }

    private static ITextComponent link(ITextComponent text) {
        for (ITextComponent part : text) {
            if (part.getStyle().getClickEvent() != null) return part;
        }
        return null;
    }

    @Test
    void codesBecomeStylesAndLinksStayWhole() {
        ITextComponent text = ChatText.format("&c&l[Discord]&r Join: &b&nhttps://example.org/abc&r now & then");
        assertEquals("[Discord] Join: https://example.org/abc now & then", text.getUnformattedText());
        ITextComponent link = link(text);
        assertEquals("https://example.org/abc", link.getStyle().getClickEvent().getValue());
        assertEquals(TextFormatting.AQUA, link.getStyle().getColor());
        assertTrue(text.getSiblings().get(0).getStyle().getBold());
        assertNull(text.getSiblings().get(1).getStyle().getColor());
    }

    @Test
    void aLineKeepsTheMessageAsWritten() {
        ITextComponent line = ChatEvents.line(ChatConfig.DEFAULT_FORMAT, "&f[&dSTAFF&f]", new TextComponentString("BotA"),
            "", new TextComponentString("{name} &c hi"));
        assertEquals("[STAFF]<BotA> {name} &c hi", line.getUnformattedText());
    }

    @Test
    void everyAnnouncementComesOnceARound() {
        String[] all = {"a", "b", "c"};
        List<String> queue = new ArrayList<>();
        for (int round = 0; round < 3; round++) {
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < 3; i++) seen.add(ChatEvents.next(queue, all, true));
            assertEquals(3, seen.size());
        }
        ChatEvents.next(queue, all, false);
        assertEquals("d", ChatEvents.next(queue, new String[] {"d"}, false));
        assertNull(ChatEvents.next(new ArrayList<>(), new String[0], true));
    }

    @Test
    void theWorldClockStartsAtSix() {
        assertEquals("6:00 AM", ChatText.worldClock(0));
        assertEquals("12:00 PM", ChatText.worldClock(6000));
        assertEquals("12:00 AM", ChatText.worldClock(24000L * 5 + 18000));
    }

    @Test
    void takesOverForgeEssentialsChat(@TempDir Path dir) throws IOException {
        Path chat = dir.resolve("Chat.cfg");
        Files.write(chat, Arrays.asList("Chat {", "    S:LoginMessage <", "        Welcome, @player!", "        Have fun",
            "     >", "    S:WelcomeMessage=@player is new!", "    mute {", "        S:mutedCommands <", "            me",
            "         >", "    }", "    Censor {", "        S:censorSymbol=*", "        B:enable=true", "        I:slapDamage=1",
            "        S:words <", "            darn\\S*", "         >", "    }", "    TimedMessage {", "        B:enabled=true",
            "        I:inverval=75", "        S:messages <", "            &aOne: 100% <b>", "            Two", "         >",
            "        B:shuffle=true", "    }", "}"), StandardCharsets.UTF_8);
        Path rules = dir.resolve("rules.txt");
        Files.write(rules, Arrays.asList("# a comment", "Be kind", "", "No mess"), StandardCharsets.UTF_8);
        Map<String, Object> out = ForgeEssentialsImport.chatSettings(chat.toFile(), rules.toFile());
        assertEquals(Arrays.asList("Welcome, @player!", "Have fun"), out.get("loginMessages"));
        assertEquals("@player is new!", out.get("firstJoinMessage"));
        assertEquals(Arrays.asList("me"), out.get("mutedCommands"));
        assertEquals(Arrays.asList("darn\\S*"), out.get("filteredWords"));
        assertEquals("*", out.get("filterSymbol"));
        assertEquals(1, out.get("filterDamage"));
        assertEquals(75, out.get("announcementSeconds"));
        assertEquals(Arrays.asList("&aOne: 100% <b>", "Two"), out.get("announcements"));
        assertEquals(Arrays.asList("Be kind", "No mess"), out.get("rules"));
        assertTrue(ForgeEssentialsImport.chatSettings(dir.resolve("no").toFile(), dir.resolve("no").toFile()).isEmpty());
    }
}
