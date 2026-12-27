package kr.heroes.client;

import com.mojang.blaze3d.platform.InputConstants;
import kr.heroes.Net;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;

/** R(누르는 동안) 소환창 / V 흡수창 */
public class ArmyScreen extends Screen {
    private final boolean hold;
    private int page;
    private String shown = "";

    public ArmyScreen(boolean hold) {
        super(Component.translatable(hold ? "gui.heroes.army" : "gui.heroes.absorb"));
        this.hold = hold;
    }

    private ListTag units() { return HeroesClient.data.getList("units", Tag.TAG_COMPOUND); }
    private int left() { return width / 2 - 155; }
    private int top() { return height / 2 - 105; }

    @Override
    protected void init() {
        ListTag list = units();
        shown = list.toString();
        page = Math.max(0, Math.min(page, (list.size() - 1) / 6));
        for (int row = 0; row < 6 && page * 6 + row < list.size(); row++) {
            CompoundTag u = list.getCompound(page * 6 + row);
            int y = top() + 30 + row * 24;
            if (hold) {
                button("summon", u, left() + 170, y);
                button("merge", u, left() + 215, y);
            }
            button("absorb", u, left() + 260, y);
        }
        addRenderableWidget(Button.builder(Component.literal("<"), b -> { page--; rebuildWidgets(); }).bounds(left() + 10, top() + 180, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> { page++; rebuildWidgets(); }).bounds(left() + 35, top() + 180, 20, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.heroes.recall"), b ->
                ClientPlayNetworking.send(new Net.Action("recall", "", 0))).bounds(left() + 210, top() + 180, 90, 20).build());
    }

    private void button(String action, CompoundTag u, int x, int y) {
        addRenderableWidget(Button.builder(Component.translatable("gui.heroes.btn." + action), b ->
                ClientPlayNetworking.send(new Net.Action(action, u.getString("type"), u.getInt("star")))).bounds(x, y, 42, 20).build());
    }

    @Override
    public void tick() {
        if (hold) {
            int key = KeyBindingHelper.getBoundKeyOf(HeroesClient.summonKey()).getValue();
            if (!InputConstants.isKeyDown(minecraft.getWindow().getWindow(), key)) { onClose(); return; }
        }
        if (!shown.equals(units().toString())) rebuildWidgets();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float dt) {
        super.renderBackground(g, mx, my, dt);
        g.fill(left() - 2, top() - 2, left() + 312, top() + 212, 0xFFD0A030);
        g.fill(left(), top(), left() + 310, top() + 210, 0xF0141428);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        var d = HeroesClient.data;
        g.drawCenteredString(font, title, width / 2, top() + 6, 0xFFD030);
        g.drawString(font, Component.translatable("hud.heroes.mana", d.getInt("mana"), d.getInt("maxMana")), left() + 10, top() + 17, 0x80A0FF);
        ListTag list = units();
        if (list.isEmpty()) g.drawCenteredString(font, Component.translatable("gui.heroes.empty"), width / 2, top() + 90, 0xAAAAAA);
        for (int row = 0; row < 6 && page * 6 + row < list.size(); row++) {
            CompoundTag u = list.getCompound(page * 6 + row);
            int y = top() + 30 + row * 24;
            Component name = EntityType.byString(u.getString("type")).map(EntityType::getDescription).orElse(Component.literal("?"));
            g.drawString(font, Component.literal("★" + u.getInt("star") + " ").append(name), left() + 10, y + 1, 0xFFFFFF);
            g.drawString(font, Component.translatable("gui.heroes.row", u.getInt("level"), u.getInt("count"), u.getInt("out")), left() + 10, y + 11, 0xAAAAAA);
        }
    }

    @Override public boolean isPauseScreen() { return false; }
}
