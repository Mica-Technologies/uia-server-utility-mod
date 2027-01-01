package com.micatechnologies.minecraft.sum.permissions;

import com.mojang.authlib.GameProfile;
import java.util.Collection;
import javax.annotation.Nullable;
import net.minecraftforge.server.permission.DefaultPermissionLevel;
import net.minecraftforge.server.permission.IPermissionHandler;
import net.minecraftforge.server.permission.context.IContext;

/** SUM's groups first, then whoever answered before. */
final class SumPermissionHandler implements IPermissionHandler {

    private final IPermissionHandler before;

    SumPermissionHandler(IPermissionHandler before) { this.before = before; }

    @Override
    public void registerNode(String node, DefaultPermissionLevel level, String desc) {
        before.registerNode(node, level, desc);
    }

    @Override
    public Collection<String> getRegisteredNodes() { return before.getRegisteredNodes(); }

    @Override
    public boolean hasPermission(GameProfile profile, String node, @Nullable IContext context) {
        Boolean answer = Permissions.check(profile, node);
        return answer == null ? before.hasPermission(profile, node, context) : answer;
    }

    @Override
    public String getNodeDescription(String node) { return before.getNodeDescription(node); }
}
