package com.micatechnologies.minecraft.sum.huds;

import cc.polyfrost.oneconfig.hud.SingleTextHud;
import cc.polyfrost.oneconfig.libs.universal.UMatrixStack;
import com.micatechnologies.minecraft.sum.huds.ldic.LdicCompat;

/**
 * Base of SUM's text HUDs: OneConfig's {@link SingleTextHud}, drawn clear of HUD areas other mods
 * reserve (a minimap, say) when LDIC with API version 3 or newer is installed. LDIC works out
 * the offset together with its own HUD elements ({@link LdicCompat#place}), so SUM's and LDIC's
 * HUDs move as one and never land on each other. Without LDIC nothing changes.
 *
 * <p>The offset only moves where a frame is drawn: the position the player saved is never
 * changed (the offset fields are transient, so OneConfig never saves them), and the Edit HUD
 * screen ({@code example}) always shows the saved position. Names no LDIC type.</p>
 */
public abstract class SumTextHud extends SingleTextHud {

    /** This frame's offset; never saved. */
    private transient float nudgeX;
    private transient float nudgeY;

    protected SumTextHud(String title, boolean enabled, int x, int y) {
        super(title, enabled, x, y);
    }

    /** The id LDIC knows this HUD by ({@code sum:name}): a constant, one per HUD. */
    protected abstract String hudId();

    @Override
    public void drawAll(UMatrixStack matrices, boolean example) {
        nudgeX = 0;
        nudgeY = 0;
        if (!example && LdicCompat.available() && shouldShow()) {
            float[] o = LdicCompat.place(hudId(), position.getX(), position.getY(),
                position.getWidth(), position.getHeight());
            if (o != null) {
                nudgeX = o[0];
                nudgeY = o[1];
            }
        }
        super.drawAll(matrices, example);
    }

    @Override
    protected void drawBackground(float x, float y, float width, float height, float scale) {
        super.drawBackground(x + nudgeX, y + nudgeY, width, height, scale);
    }

    @Override
    public void draw(UMatrixStack matrices, float x, float y, float scale, boolean example) {
        super.draw(matrices, x + nudgeX, y + nudgeY, scale, example);
    }
}
