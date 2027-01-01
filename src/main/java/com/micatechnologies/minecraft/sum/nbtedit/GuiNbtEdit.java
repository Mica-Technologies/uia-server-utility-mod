package com.micatechnologies.minecraft.sum.nbtedit;

import com.micatechnologies.minecraft.sum.atm.SumNetwork;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Saved data as a tree. Pick an entry, change its name or value below, and save. */
@SideOnly(Side.CLIENT)
public class GuiNbtEdit extends GuiScreen {

    private static final int ROW = 11;
    private static final int TOP = 26;
    private static final int ID_SET = 1;
    private static final int ID_ADD = 2;
    private static final int ID_DELETE = 3;
    private static final int ID_SAVE = 4;
    private static final int ID_CANCEL = 5;

    private static final class Row {
        final NBTBase tag;
        @Nullable
        final Row parent;
        /** Its name, or its place in a list. Empty at the top. */
        final String name;
        final int depth;

        Row(NBTBase tag, @Nullable Row parent, String name) {
            this.tag = tag;
            this.parent = parent;
            this.name = name;
            this.depth = parent == null ? 0 : parent.depth + 1;
        }

        boolean holdsMore() { return tag instanceof NBTTagCompound || tag instanceof NBTTagList; }

        int size() { return tag instanceof NBTTagCompound ? ((NBTTagCompound) tag).getSize() : ((NBTTagList) tag).tagCount(); }
    }

    private final int id;
    private final String what;
    private final NBTTagCompound root;
    /** By identity: two entries with the same value are still two entries. */
    private final Set<NBTBase> open = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Row> rows = new ArrayList<>();
    @Nullable
    private NBTBase selected;
    private int scroll;
    private String message = "";
    private GuiTextField name;
    private GuiTextField value;

    GuiNbtEdit(int id, String what, NBTTagCompound root) {
        this.id = id;
        this.what = what;
        this.root = root;
        open.add(root);
        selected = root;
    }

    private int left() { return Math.max(4, width / 2 - 220); }
    private int right() { return Math.min(width - 4, width / 2 + 220); }
    private int listBottom() { return height - 72; }
    private int shown() { return Math.max(1, (listBottom() - TOP) / ROW); }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        String oldName = name == null ? "" : name.getText();
        String oldValue = value == null ? "" : value.getText();
        int y = height - 64;
        int nameWidth = (right() - left()) / 4;
        name = new GuiTextField(0, fontRenderer, left() + 1, y, nameWidth - 6, 16);
        name.setMaxStringLength(256);
        name.setText(oldName);
        value = new GuiTextField(1, fontRenderer, left() + nameWidth, y, right() - left() - nameWidth - 1, 16);
        value.setMaxStringLength(32_000);
        value.setText(oldValue);
        buttonList.clear();
        int w = (right() - left() - 16) / 5;
        String[] labels = {"Set", "Add inside", "Delete", "Save", "Cancel"};
        for (int i = 0; i < labels.length; i++) {
            buttonList.add(new GuiButton(ID_SET + i, left() + i * (w + 4), height - 24, w, 20, labels[i]));
        }
        rebuild();
        if (oldName.isEmpty() && oldValue.isEmpty()) select(selected);
    }

    @Override
    public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }

    private void rebuild() {
        rows.clear();
        list(new Row(root, null, ""));
        scroll = Math.max(0, Math.min(scroll, rows.size() - shown()));
    }

    private void list(Row row) {
        rows.add(row);
        if (!row.holdsMore() || !open.contains(row.tag)) return;
        if (row.tag instanceof NBTTagCompound) {
            NBTTagCompound compound = (NBTTagCompound) row.tag;
            for (String key : new TreeSet<>(compound.getKeySet())) list(new Row(compound.getTag(key), row, key));
        } else {
            NBTTagList list = (NBTTagList) row.tag;
            for (int i = 0; i < list.tagCount(); i++) list(new Row(list.get(i), row, String.valueOf(i)));
        }
    }

    @Nullable
    private Row current() {
        for (Row row : rows) {
            if (row.tag == selected) return row;
        }
        return null;
    }

    private void select(@Nullable NBTBase tag) {
        selected = tag;
        Row row = current();
        name.setText(row == null ? "" : row.name);
        name.setCursorPositionZero();
        // The whole of what is at the top is in the list already.
        value.setText(row == null || row.parent == null ? "" : NbtText.write(row.tag));
        value.setCursorPositionZero();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        message = "";
        Row row = current();
        try {
            switch (button.id) {
                case ID_SET: if (row != null && row.parent != null) set(row); break;
                case ID_ADD: if (row != null) add(row.holdsMore() ? row : row.parent); break;
                case ID_DELETE: if (row != null && row.parent != null) delete(row); break;
                case ID_SAVE: save(); break;
                case ID_CANCEL: mc.displayGuiScreen(null); break;
                default: break;
            }
        } catch (NBTException e) {
            // Says where in the text it went wrong, when it got that far.
            message = e.getMessage().replace(" at: <--[HERE]", "");
        }
    }

    private void set(Row row) throws NBTException {
        NBTBase fresh = NbtText.read(value.getText(), row.tag);
        if (row.parent.tag instanceof NBTTagCompound) {
            NBTTagCompound in = (NBTTagCompound) row.parent.tag;
            String key = name.getText();
            if (key.isEmpty()) {
                message = "Give it a name.";
                return;
            }
            if (!key.equals(row.name) && in.hasKey(key)) {
                message = "There already is a " + key + ".";
                return;
            }
            in.removeTag(row.name);
            in.setTag(key, fresh);
        } else {
            NBTTagList in = (NBTTagList) row.parent.tag;
            if (fresh.getId() != in.getTagType()) {
                message = "Everything in a list has to be of the same kind.";
                return;
            }
            in.set(Integer.parseInt(row.name), fresh);
        }
        rebuild();
        select(fresh);
    }

    /** Puts a new entry with the name and value below into the one selected. */
    private void add(Row into) throws NBTException {
        NBTBase fresh = NbtText.read(value.getText(), null);
        if (into.tag instanceof NBTTagCompound) {
            String key = name.getText();
            if (key.isEmpty() || ((NBTTagCompound) into.tag).hasKey(key)) {
                message = key.isEmpty() ? "Give it a name." : "There already is a " + key + ".";
                return;
            }
            ((NBTTagCompound) into.tag).setTag(key, fresh);
        } else {
            NBTTagList list = (NBTTagList) into.tag;
            if (list.tagCount() > 0 && fresh.getId() != list.getTagType()) {
                message = "Everything in a list has to be of the same kind.";
                return;
            }
            list.appendTag(fresh);
        }
        open.add(into.tag);
        rebuild();
        select(fresh);
    }

    private void delete(Row row) {
        if (row.parent.tag instanceof NBTTagCompound) ((NBTTagCompound) row.parent.tag).removeTag(row.name);
        else ((NBTTagList) row.parent.tag).removeTag(Integer.parseInt(row.name));
        rebuild();
        select(row.parent.tag);
    }

    private void save() {
        byte[] bytes = NbtText.pack(root);
        if (bytes.length > NbtEdit.MAX_BYTES) {
            message = "That is too much data to send.";
            return;
        }
        SumNetwork.CHANNEL.sendToServer(new PacketNbtEdit(id, "", bytes));
        mc.displayGuiScreen(null);
    }

    @Override
    protected void mouseClicked(int x, int y, int button) throws IOException {
        super.mouseClicked(x, y, button);
        name.mouseClicked(x, y, button);
        value.mouseClicked(x, y, button);
        int index = scroll + (y - TOP) / ROW;
        if (y < TOP || y >= TOP + shown() * ROW || x < left() || x >= right() || index >= rows.size()) return;
        Row row = rows.get(index);
        if (row.holdsMore() && row.parent != null && (row.tag == selected || x < left() + 12 + row.depth * 10)) {
            if (!open.remove(row.tag)) open.add(row.tag);
            rebuild();
        }
        select(row.tag);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) scroll = Math.max(0, Math.min(rows.size() - shown(), scroll - Integer.signum(wheel) * 3));
    }

    @Override
    protected void keyTyped(char typed, int key) throws IOException {
        if (key == Keyboard.KEY_TAB) {
            boolean toValue = name.isFocused();
            name.setFocused(!toValue);
            value.setFocused(toValue);
        } else if (key == Keyboard.KEY_RETURN && (name.isFocused() || value.isFocused())) {
            actionPerformed(buttonList.get(0));
        } else if (!name.textboxKeyTyped(typed, key) && !value.textboxKeyTyped(typed, key)) {
            super.keyTyped(typed, key);
        }
    }

    @Override
    public void updateScreen() {
        name.updateCursorCounter();
        value.updateCursorCounter();
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(fontRenderer, "Editing " + what, width / 2, 10, 0xFFFFFF);
        drawRect(left(), TOP - 2, right(), TOP + shown() * ROW + 1, 0xC0101018);
        for (int i = 0; i < shown() && scroll + i < rows.size(); i++) {
            Row row = rows.get(scroll + i);
            int y = TOP + i * ROW;
            if (row.tag == selected) drawRect(left() + 1, y - 1, right() - 1, y + ROW - 1, 0xFF2C4A7C);
            String label = (row.holdsMore() ? open.contains(row.tag) ? "▼ " : "▶ " : "   ")
                + TextFormatting.AQUA + (row.parent == null ? "data" : row.name) + TextFormatting.GRAY
                + (row.holdsMore() ? "  (" + row.size() + ")" : ": " + TextFormatting.WHITE + NbtText.write(row.tag));
            int x = left() + 4 + row.depth * 10;
            fontRenderer.drawString(fontRenderer.trimStringToWidth(label, right() - x - 4), x, y, 0xFFFFFF);
        }
        drawString(fontRenderer, message.isEmpty() ? TextFormatting.GRAY + "Name and value of the selected entry:"
            : TextFormatting.RED + fontRenderer.trimStringToWidth(message, right() - left()), left(), height - 44, 0xFFFFFF);
        name.drawTextBox();
        value.drawTextBox();
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
