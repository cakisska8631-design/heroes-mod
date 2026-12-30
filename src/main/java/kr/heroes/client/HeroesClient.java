package kr.heroes.client;

import com.mojang.blaze3d.platform.InputConstants;
import kr.heroes.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public class HeroesClient implements ClientModInitializer {
    public static CompoundTag data = new CompoundTag();
    private static final KeyMapping[] KEYS = new KeyMapping[6];
    private static final boolean[] WAS = new boolean[6];
    public static KeyMapping summonKey() { return KEYS[0]; }

    @Override
    public void onInitializeClient() {
        String[] names = {"r", "v", "z", "b", "g", "k"};
        int[] codes = {GLFW.GLFW_KEY_R, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_B, GLFW.GLFW_KEY_G, GLFW.GLFW_KEY_K};
        for (int i = 0; i < 6; i++) KEYS[i] = KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.heroes." + names[i], InputConstants.Type.KEYSYM, codes[i], "key.categories.heroes"));

        ClientPlayNetworking.registerGlobalReceiver(Net.Sync.TYPE, (payload, ctx) -> data = payload.tag());
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.player == null) return;
            boolean king = data.getInt("cls") == 2;
            for (int i = 0; i < 6; i++) {
                boolean down = KEYS[i].isDown();
                if (down != WAS[i] && (mc.screen == null || !down)) {
                    if (i == 5) { if (down) mc.setScreen(new StatusScreen()); }
                    else if (king && i < 2) { if (down) mc.setScreen(new ArmyScreen(i == 0)); }
                    else ClientPlayNetworking.send(new Net.Key(i, down, mc.player.isShiftKeyDown()));
                }
                WAS[i] = down;
            }
        });

        HudRenderCallback.EVENT.register((g, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.options.hideGui || data.getInt("cls") == 0) return;
            int y = g.guiHeight() - 52;
            bar(g, 8, y, data.getInt("mana") / (float) Math.max(1, data.getInt("maxMana")), 0xFF4A7BFF);
            g.drawString(mc.font, Component.translatable("hud.heroes.mana", data.getInt("mana"), data.getInt("maxMana")), 8, y - 10, 0xFFFFFF);
            bar(g, 8, y + 22, data.getInt("gauge") / 100f, data.getInt("gauge") >= 100 ? 0xFFFFD030 : 0xFFA050E0);
            g.drawString(mc.font, Component.translatable("hud.heroes.gauge", data.getInt("gauge")), 8, y + 12, 0xFFFFFF);
            g.drawString(mc.font, Component.translatable("hud.heroes.info", data.getString("grade"), data.getInt("level")), 8, y - 22, 0xFFD030);
            if (data.getInt("cls") == 3) g.drawString(mc.font, Component.translatable("hud.heroes.clocks", data.getInt("clocks")), 8, y - 34, 0xFFFFFF);
            if (data.getInt("cls") == 4) g.drawString(mc.font, Component.translatable("hud.heroes.stack", data.getInt("stack")), 8, y - 34, 0xFFFFFF);
            if (data.getInt("cls") == 2) g.drawString(mc.font, Component.translatable("hud.heroes.army", data.getInt("out"), data.getInt("ult")), 8, y - 34, 0xFFFFFF);
        });

        for (Kind k : Kind.values()) {
            EntityModelLayerRegistry.registerModelLayer(BeastModel.layer(k), () -> BeastModel.create(k));
            EntityRendererRegistry.register(HeroesMod.BEASTS.get(k), ctx -> new Renderers.Beasts(ctx, k));
        }
        EntityRendererRegistry.register(HeroesMod.SWORD_ENTITY, Renderers.Sword::new);
        EntityRendererRegistry.register(HeroesMod.ROCK_ENTITY, Renderers.Rock::new);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof PlayerRenderer pr) {
                helper.register(new Renderers.Board(pr));
                helper.register(new Renderers.Clocks(pr));
            }
        });
        TooltipComponentCallback.EVENT.register(c -> c instanceof BigTitle b ? new BigTooltip(b) : null);
    }

    private static void bar(net.minecraft.client.gui.GuiGraphics g, int x, int y, float ratio, int color) {
        g.fill(x - 1, y - 1, x + 101, y + 7, 0xFF000000);
        g.fill(x, y, x + 100, y + 6, 0xFF303040);
        g.fill(x, y, x + (int) (100 * Math.min(1, ratio)), y + 6, color);
    }
}
