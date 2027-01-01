package com.micatechnologies.minecraft.sum.celebrate;

import com.micatechnologies.minecraft.sum.atm.SumNetwork;
import com.micatechnologies.minecraft.sum.celebrate.CelebrationSavedData.Launcher;
import com.micatechnologies.minecraft.sum.celebrate.FireworkShell.Size;
import com.micatechnologies.minecraft.sum.celebrate.PacketFireworkRemoteAction.Action;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The Firework Remote's screen: linked launchers on top, what to fire below. Every button sends a
 * {@link PacketFireworkRemoteAction}, and the server's answer refreshes the list.
 */
@SideOnly(Side.CLIENT)
public class GuiFireworkRemote extends GuiScreen {

    private static final int WIDTH = 320;
    private static final int[] LENGTHS = {15, 30, 60, 120, 300};
    private static final String[] SIZES = {"Small", "Large", "Huge"};

    private static final int ID_FIRE = 100;
    private static final int ID_HOLIDAYS = 200;
    private static final int ID_UNLINK = 300;
    private static final int ID_UP = 1;
    private static final int ID_DOWN = 2;
    private static final int ID_COLORS = 3;
    private static final int ID_SIZE = 4;
    private static final int ID_LENGTH = 5;
    private static final int ID_FIRE_ALL = 6;
    private static final int ID_SHOW = 7;
    private static final int ID_DONE = 8;

    // Kept between openings, so the remote comes up the way it was left.
    private static int theme = -1;
    private static int size = Size.LARGE.ordinal();
    private static int length = 1;

    private PacketOpenFireworkRemote state;
    private int scroll;
    private int rows;

    GuiFireworkRemote(PacketOpenFireworkRemote state) {
        this.state = state;
    }

    void update(PacketOpenFireworkRemote fresh) {
        state = fresh;
        initGui();
    }

    private int left() { return (width - WIDTH) / 2; }
    private int listTop() { return 34; }
    private int controlsTop() { return listTop() + rows * 22 + 8; }

    @Override
    public void initGui() {
        buttonList.clear();
        int left = left();
        rows = Math.max(2, Math.min(7, (height - listTop() - 8 - 3 * 24 - 8) / 22));
        scroll = Math.max(0, Math.min(scroll, state.launchers.size() - rows));
        for (int row = 0; row < rows && scroll + row < state.launchers.size(); row++) {
            int i = scroll + row;
            int y = listTop() + row * 22;
            buttonList.add(new GuiButton(ID_FIRE + i, left + 126, y, 40, 20, "Fire"));
            buttonList.add(new GuiButton(ID_HOLIDAYS + i, left + 168, y, 84, 20,
                "Holidays: " + (state.launchers.get(i).holidays ? "on" : "off")));
            buttonList.add(new GuiButton(ID_UNLINK + i, left + 254, y, 44, 20, "Unlink"));
        }
        GuiButton up = new GuiButton(ID_UP, left + 300, listTop(), 20, 20, "▲");
        up.enabled = scroll > 0;
        buttonList.add(up);
        GuiButton down = new GuiButton(ID_DOWN, left + 300, listTop() + (rows - 1) * 22, 20, 20, "▼");
        down.enabled = scroll + rows < state.launchers.size();
        buttonList.add(down);

        int y = controlsTop();
        buttonList.add(new GuiButton(ID_COLORS, left, y, 176, 20,
            "Colors: " + (theme < 0 ? "Today's" : Holidays.BUILT_IN.get(theme).getName())));
        buttonList.add(new GuiButton(ID_SIZE, left + 180, y, 140, 20, "Size: " + SIZES[size]));
        y += 24;
        GuiButton all = new GuiButton(ID_FIRE_ALL, left, y, 104, 20, "Fire all");
        GuiButton show = new GuiButton(ID_SHOW, left + 108, y, 104, 20, state.showRunning ? "Stop show" : "Start show");
        all.enabled = !state.launchers.isEmpty();
        show.enabled = state.showRunning || !state.launchers.isEmpty();
        buttonList.add(all);
        buttonList.add(show);
        buttonList.add(new GuiButton(ID_LENGTH, left + 216, y, 104, 20, "Length: " + describe(LENGTHS[length])));
        buttonList.add(new GuiButton(ID_DONE, width / 2 - 50, y + 24, 100, 20, "Done"));
    }

    private static String describe(int seconds) {
        return seconds < 60 ? seconds + " s" : seconds / 60 + " min";
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id >= ID_UNLINK) {
            send(Action.UNLINK, button.id - ID_UNLINK);
        } else if (button.id >= ID_HOLIDAYS) {
            send(Action.TOGGLE_HOLIDAYS, button.id - ID_HOLIDAYS);
        } else if (button.id >= ID_FIRE) {
            send(Action.FIRE_ONE, button.id - ID_FIRE);
        } else {
            switch (button.id) {
                case ID_UP: scroll--; initGui(); break;
                case ID_DOWN: scroll++; initGui(); break;
                case ID_COLORS:
                    theme = theme + 1 >= Holidays.BUILT_IN.size() ? -1 : theme + 1;
                    initGui();
                    break;
                case ID_SIZE: size = (size + 1) % SIZES.length; initGui(); break;
                case ID_LENGTH: length = (length + 1) % LENGTHS.length; initGui(); break;
                case ID_FIRE_ALL: send(Action.FIRE_ALL, -1); break;
                case ID_SHOW: send(state.showRunning ? Action.STOP_SHOW : Action.START_SHOW, -1); break;
                case ID_DONE: mc.displayGuiScreen(null); break;
                default: break;
            }
        }
    }

    private void send(Action action, int index) {
        Launcher launcher = index >= 0 && index < state.launchers.size() ? state.launchers.get(index) : null;
        SumNetwork.CHANNEL.sendToServer(new PacketFireworkRemoteAction(action,
            launcher == null ? 0 : launcher.dimension, launcher == null ? BlockPos.ORIGIN : launcher.pos,
            Size.values()[size], theme, LENGTHS[length]));
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    /** No dark background: the point is to watch what you are firing. */
    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        int left = left();
        drawRect(left - 6, 8, left + WIDTH + 6, controlsTop() + 72, 0xA0101018);
        drawCenteredString(fontRenderer, "Firework Remote", width / 2, 14, 0xFFC53A);
        if (state.launchers.isEmpty()) {
            drawString(fontRenderer, "No launchers linked.", left, listTop() + 4, 0xFFFFFF);
            drawString(fontRenderer, "Sneak and right-click a Celebration", left, listTop() + 18, 0xC0C0C0);
            drawString(fontRenderer, "Firework with this remote to link it.", left, listTop() + 29, 0xC0C0C0);
        }
        for (int row = 0; row < rows && scroll + row < state.launchers.size(); row++) {
            Launcher launcher = state.launchers.get(scroll + row);
            String where = launcher.pos.getX() + " " + launcher.pos.getY() + " " + launcher.pos.getZ();
            if (mc.player != null && mc.player.dimension != launcher.dimension) where += " (dim " + launcher.dimension + ")";
            drawString(fontRenderer, fontRenderer.trimStringToWidth(where, 124), left, listTop() + row * 22 + 6, 0xFFFFFF);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
