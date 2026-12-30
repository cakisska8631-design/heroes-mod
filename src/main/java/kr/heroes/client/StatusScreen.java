package kr.heroes.client;

import kr.heroes.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** K키 상태창 */
public class StatusScreen extends Screen {
    private static final String[] STATS = {"str", "vit", "agi", "int", "pow"};
    public StatusScreen() { super(Component.translatable("gui.heroes.status")); }

    @Override
    protected void init() {
        int x = width / 2 - 125, y = height / 2 - 121;
        for (int i = 1; i <= 5; i++) {
            int cls = i;
            addRenderableWidget(Button.builder(Component.translatable("class.heroes." + i), b ->
                    ClientPlayNetworking.send(new Net.Action("class", "", cls))).bounds(x + 10 + (i - 1) % 3 * 78, y + 20 + (i - 1) / 3 * 22, 74, 20).build());
        }
        for (int i = 0; i < 5; i++) {
            int stat = i;
            addRenderableWidget(Button.builder(Component.literal("+"), b ->
                    ClientPlayNetworking.send(new Net.Action("stat", "", stat))).bounds(x + 215, y + 140 + i * 18, 24, 16).build());
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float dt) {
        super.renderBackground(g, mx, my, dt);
        int x = width / 2 - 125, y = height / 2 - 121;
        g.fill(x - 2, y - 2, x + 252, y + 244, 0xFFD0A030);
        g.fill(x, y, x + 250, y + 242, 0xF0141428);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        var d = HeroesClient.data;
        int x = width / 2 - 125, y = height / 2 - 121;
        g.drawCenteredString(font, title, width / 2, y + 8, 0xFFD030);
        g.drawString(font, Component.translatable("gui.heroes.current", Component.translatable("class.heroes." + d.getInt("cls"))), x + 10, y + 70, 0xFFFFFF);
        g.drawString(font, Component.translatable("gui.heroes.level", d.getInt("level"), d.getInt("xp"), d.getInt("need")), x + 10, y + 84, 0xFFFFFF);
        String next = d.getInt("next") < 0 ? "MAX" : String.valueOf(d.getInt("next"));
        g.drawString(font, Component.translatable("gui.heroes.grade", d.getString("grade"), d.getInt("hero"), next), x + 10, y + 98, 0xFFD030);
        g.drawString(font, Component.translatable("gui.heroes.points", d.getInt("points")), x + 10, y + 122, 0x80FF80);
        int[] stats = d.getIntArray("stats");
        for (int i = 0; i < stats.length; i++) {
            g.drawString(font, Component.translatable("stat.heroes." + STATS[i], stats[i]), x + 10, y + 144 + i * 18, 0xFFFFFF);
        }
    }

    @Override public boolean isPauseScreen() { return false; }
}
