package kr.heroes.client;

import kr.heroes.BigTitle;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

public class BigTooltip implements ClientTooltipComponent {
    private final BigTitle title;
    public BigTooltip(BigTitle title) { this.title = title; }
    @Override public int getHeight() { return 20; }
    @Override public int getWidth(Font font) { return font.width(title.text()) * 2; }
    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics g) {
        g.pose().pushPose();
        g.pose().translate(x, y + 1, 0);
        g.pose().scale(2f, 2f, 1f);
        g.drawString(font, title.text(), 0, 0, 0xFFD030);
        g.pose().popPose();
    }
}
