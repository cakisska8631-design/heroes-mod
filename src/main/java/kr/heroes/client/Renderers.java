package kr.heroes.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import kr.heroes.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

public class Renderers {
    private static void item(ItemStack s, PoseStack pose, MultiBufferSource buf, int light) {
        Minecraft mc = Minecraft.getInstance();
        mc.getItemRenderer().renderStatic(s, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buf, mc.level, 0);
    }

    public static class Beasts extends MobRenderer<Beast, BeastModel> {
        private final ResourceLocation texture;
        private final float size;
        public Beasts(EntityRendererProvider.Context ctx, Kind k) {
            super(ctx, new BeastModel(ctx.bakeLayer(BeastModel.layer(k)), k), k.width * 0.5f);
            texture = HeroesMod.rl("textures/entity/" + k.id + ".png");
            size = k.scale;
        }
        @Override public ResourceLocation getTextureLocation(Beast e) { return texture; }
        @Override protected void scale(Beast e, PoseStack pose, float partial) { pose.scale(size, size, size); }
    }

    public static class Sword extends EntityRenderer<SwordEntity> {
        public Sword(EntityRendererProvider.Context ctx) { super(ctx); }
        @Override
        public void render(SwordEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buf, int light) {
            pose.pushPose();
            pose.translate(0, 0.25, 0);
            pose.mulPose(Axis.YP.rotationDegrees((e.tickCount + partial) * 12));
            pose.mulPose(Axis.ZP.rotationDegrees(180));
            item(new ItemStack(HeroesMod.SWORD), pose, buf, light);
            pose.popPose();
            super.render(e, yaw, partial, pose, buf, light);
        }
        @Override public ResourceLocation getTextureLocation(SwordEntity e) { return TextureAtlas.LOCATION_BLOCKS; }
    }

    public static class Rock extends EntityRenderer<RockEntity> {
        public Rock(EntityRendererProvider.Context ctx) { super(ctx); }
        @Override
        public void render(RockEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buf, int light) {
            int[] o = e.blocks().getIntArray("o");
            int[] s = e.blocks().getIntArray("s");
            for (int i = 0; i < s.length && i * 3 + 2 < o.length; i++) {
                pose.pushPose();
                pose.translate(o[i * 3] - 0.5, o[i * 3 + 1], o[i * 3 + 2] - 0.5);
                Minecraft.getInstance().getBlockRenderer().renderSingleBlock(Block.stateById(s[i]), pose, buf, light, OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
            super.render(e, yaw, partial, pose, buf, light);
        }
        @Override public ResourceLocation getTextureLocation(RockEntity e) { return TextureAtlas.LOCATION_BLOCKS; }
    }

    /** 발밑의 호버보드 */
    public static class Board extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public Board(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) { super(parent); }
        @Override
        public void render(PoseStack pose, MultiBufferSource buf, int light, AbstractClientPlayer p, float swing, float amount,
                           float partial, float age, float yaw, float pitch) {
            if (p != Minecraft.getInstance().player || !HeroesClient.data.getBoolean("board")) return;
            pose.pushPose();
            pose.translate(0, 1.56, 0);
            pose.mulPose(Axis.XP.rotationDegrees(180));
            item(new ItemStack(HeroesMod.BOARD), pose, buf, light);
            pose.popPose();
        }
    }

    /** 크로노스 주위를 떠다니는 시계 */
    public static class Clocks extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public Clocks(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) { super(parent); }
        @Override
        public void render(PoseStack pose, MultiBufferSource buf, int light, AbstractClientPlayer p, float swing, float amount,
                           float partial, float age, float yaw, float pitch) {
            if (p != Minecraft.getInstance().player || HeroesClient.data.getInt("cls") != 3) return;
            for (int i = 0; i < HeroesClient.data.getInt("clocks"); i++) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(age * 4 + i * 120));
                pose.translate(1.1, 0.3, 0);
                pose.mulPose(Axis.XP.rotationDegrees(180));
                pose.scale(0.5f, 0.5f, 0.5f);
                item(new ItemStack(HeroesMod.WATCH), pose, buf, light);
                pose.popPose();
            }
        }
    }
}
