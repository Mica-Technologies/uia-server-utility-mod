package com.micatechnologies.minecraft.sum.essentials;

import com.micatechnologies.minecraft.sum.essentials.EssentialsConfig.Access;
import com.micatechnologies.minecraft.sum.jail.JailService;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;

/** One of the everyday commands. Who may use it comes from {@link EssentialsConfig#access}. */
final class EssentialsCommand extends CommandBase {

    interface Body {
        void run(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException;
    }

    interface Completer {
        List<String> complete(MinecraftServer server, ICommandSender sender, String[] args);
    }

    private final String name;
    private final String access;
    private final String usage;
    private final Body body;
    private final Completer completer;
    private List<String> aliases = Collections.emptyList();

    EssentialsCommand(String name, String access, String usage, Body body, Completer completer) {
        this.name = name;
        this.access = access;
        this.usage = usage;
        this.body = body;
        this.completer = completer;
    }

    EssentialsCommand aliases(String... names) {
        aliases = Arrays.asList(names);
        return this;
    }

    Access who() { return EssentialsConfig.access(access); }

    @Override
    public String getName() { return name; }

    @Override
    public List<String> getAliases() { return aliases; }

    @Override
    public String getUsage(ICommandSender sender) { return usage; }

    @Override
    public int getRequiredPermissionLevel() { return who() == Access.EVERYONE ? 0 : 2; }

    @Override
    public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
        return who() == Access.EVERYONE || who() == Access.OPS && (isOp(sender) || sender.canUseCommand(2, name));
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        body.run(server, sender, args);
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args,
                                          @Nullable BlockPos target) {
        return getListOfStringsMatchingLastWord(args, completer.complete(server, sender, args));
    }

    static boolean isOp(ICommandSender sender) {
        return sender.canUseCommand(2, "sum.essentials");
    }

    static void requireOp(ICommandSender sender) throws CommandException {
        if (!isOp(sender)) throw new CommandException("commands.generic.permission");
    }

    static void good(ICommandSender sender, String text) { JailService.send(sender, TextFormatting.GREEN, text); }

    static void info(ICommandSender sender, String text) { JailService.send(sender, TextFormatting.GRAY, text); }

    static void bad(ICommandSender sender, String text) { JailService.send(sender, TextFormatting.RED, text); }

    static EntityPlayerMP self(ICommandSender sender) throws CommandException {
        return getCommandSenderAsPlayer(sender);
    }
}
