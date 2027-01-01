package com.micatechnologies.minecraft.sum.permissions;

import com.micatechnologies.minecraft.sum.Sum;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.Loader;

/**
 * Lets WorldEdit, and with it FastAsyncWorldEdit, ask SUM's groups. By reflection, so that WorldEdit
 * stays optional. Without an entry its own rule holds, which is operators only.
 */
final class WorldEditLink {

    private WorldEditLink() {}

    static void install() {
        if (!Loader.isModLoaded("worldedit")) return;
        try {
            Class<?> mod = Class.forName("com.sk89q.worldedit.forge.ForgeWorldEdit");
            Class<?> type = Class.forName("com.sk89q.worldedit.forge.ForgePermissionsProvider");
            Object instance = mod.getField("inst").get(null);
            Object before = mod.getMethod("getPermissionsProvider").invoke(instance);
            Object provider = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (self, method, args) -> {
                if ("hasPermission".equals(method.getName())) {
                    Boolean answer = Permissions.check(((EntityPlayerMP) args[0]).getGameProfile(), (String) args[1]);
                    if (answer != null) return answer;
                }
                try {
                    return method.invoke(before, args);
                } catch (InvocationTargetException e) {
                    throw e.getCause();
                }
            });
            mod.getMethod("setPermissionsProvider", type).invoke(instance, provider);
            Sum.LOGGER.info("[permissions] WorldEdit now asks SUM's groups who may use it.");
        } catch (ReflectiveOperationException | RuntimeException e) {
            Sum.LOGGER.warn("[permissions] this WorldEdit version can't be linked, so it stays with operators only", e);
        }
    }
}
