package kr.heroes.client;

import kr.heroes.Beast;
import kr.heroes.HeroesMod;
import kr.heroes.Kind;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/** 상자 목록으로 만드는 괴수 모델. {색띠, 움직임, 축x,y,z, 상자x,y,z, 너비,높이,깊이} */
public class BeastModel extends HierarchicalModel<Beast> {
    private static final int BODY = 0, ACCENT = 1, GLOW = 2;
    private static final int STILL = 0, LEG_A = 1, LEG_B = 2, HEAD = 3, SPIN = 4, ARM_A = 5, ARM_B = 6;
    private final ModelPart root;
    private final int[] anims;

    public BeastModel(ModelPart root, Kind kind) {
        this.root = root;
        this.anims = spec(kind).stream().mapToInt(a -> a[1]).toArray();
    }

    public static ModelLayerLocation layer(Kind k) { return new ModelLayerLocation(HeroesMod.rl(k.id), "main"); }

    private static int[] b(int... v) { return v; }

    private static void legs(List<int[]> l, int spread, int depth, int len, int size) {
        int y = 24 - len;
        l.add(b(ACCENT, LEG_A, -spread, y, -depth, -size / 2, 0, -size / 2, size, len, size));
        l.add(b(ACCENT, LEG_B, spread, y, -depth, -size / 2, 0, -size / 2, size, len, size));
        if (depth != 0) {
            l.add(b(ACCENT, LEG_B, -spread, y, depth, -size / 2, 0, -size / 2, size, len, size));
            l.add(b(ACCENT, LEG_A, spread, y, depth, -size / 2, 0, -size / 2, size, len, size));
        }
    }

    private static void humanoid(List<int[]> l) {
        legs(l, 2, 0, 12, 4);
        l.add(b(BODY, STILL, 0, 0, 0, -4, 0, -2, 8, 12, 4));
        l.add(b(BODY, HEAD, 0, 0, 0, -4, -8, -4, 8, 8, 8));
        l.add(b(GLOW, HEAD, 0, 0, 0, -3, -5, -5, 2, 1, 1));
        l.add(b(GLOW, HEAD, 0, 0, 0, 1, -5, -5, 2, 1, 1));
        l.add(b(BODY, ARM_A, -6, 2, 0, -2, -2, -2, 4, 12, 4));
        l.add(b(BODY, ARM_B, 6, 2, 0, -2, -2, -2, 4, 12, 4));
    }

    private static List<int[]> spec(Kind k) {
        List<int[]> l = new ArrayList<>();
        switch (k) {
            case BITER -> {
                l.add(b(BODY, STILL, 0, 16, 0, -6, -5, -6, 12, 10, 12));
                l.add(b(ACCENT, HEAD, 0, 18, -6, -5, 0, -2, 10, 3, 3));
                for (int i = -4; i <= 3; i += 3) l.add(b(GLOW, STILL, 0, 18, -6, i, -1, -1, 1, 2, 1));
                l.add(b(GLOW, STILL, 0, 14, -6, -4, -1, -1, 2, 2, 1));
                l.add(b(GLOW, STILL, 0, 14, -6, 2, -1, -1, 2, 2, 1));
                legs(l, 3, 0, 3, 3);
            }
            case ANGLER -> {
                l.add(b(BODY, STILL, 0, 16, 0, -8, -6, -8, 16, 10, 16));
                l.add(b(ACCENT, HEAD, 0, 18, -8, -7, 0, -4, 14, 4, 5));
                l.add(b(ACCENT, STILL, 0, 10, -4, -1, -8, -1, 2, 8, 2));
                l.add(b(GLOW, SPIN, 0, 2, -6, -2, -2, -2, 4, 4, 4));
                legs(l, 6, 5, 4, 4);
            }
            case TOAD -> {
                l.add(b(BODY, STILL, 0, 15, 0, -8, -7, -7, 16, 12, 14));
                l.add(b(ACCENT, STILL, 0, 8, 0, -5, -3, -4, 10, 3, 9));
                l.add(b(BODY, HEAD, 0, 10, -6, -7, -5, -3, 5, 5, 4));
                l.add(b(BODY, HEAD, 0, 10, -6, 2, -5, -3, 5, 5, 4));
                l.add(b(GLOW, HEAD, 0, 10, -6, -6, -4, -4, 3, 3, 1));
                l.add(b(GLOW, HEAD, 0, 10, -6, 3, -4, -4, 3, 3, 1));
                legs(l, 7, 5, 4, 5);
            }
            case MIRROR -> {
                humanoid(l);
                l.add(b(GLOW, SPIN, 0, 4, 0, -10, -1, -1, 3, 8, 1));
                l.add(b(GLOW, SPIN, 0, 4, 0, 7, -1, -1, 3, 8, 1));
                l.add(b(ACCENT, HEAD, 0, 0, 0, -1, -13, -1, 2, 5, 2));
            }
            case GIANT -> {
                legs(l, 5, 0, 10, 7);
                l.add(b(BODY, STILL, 0, 0, 0, -10, -2, -6, 20, 16, 12));
                l.add(b(GLOW, STILL, 0, 0, 0, -4, 2, -7, 8, 8, 1));
                l.add(b(ACCENT, HEAD, 0, -2, -2, -4, -8, -4, 8, 8, 8));
                l.add(b(GLOW, HEAD, 0, -2, -2, -3, -5, -5, 6, 2, 1));
                l.add(b(ACCENT, ARM_A, -14, 0, 0, -4, -3, -4, 8, 22, 8));
                l.add(b(ACCENT, ARM_B, 14, 0, 0, -4, -3, -4, 8, 22, 8));
            }
            case EYES -> {
                l.add(b(BODY, STILL, 0, 6, 0, -12, -12, -12, 24, 24, 24));
                for (int x = -9; x <= 5; x += 7) for (int y = -9; y <= 5; y += 7) l.add(b(GLOW, STILL, 0, 6, 0, x, y, -13, 4, 4, 1));
                for (int x = -10; x <= 8; x += 6) l.add(b(ACCENT, ARM_A, x, 18, 0, 0, 0, -1, 2, 10, 2));
            }
            case APOCAL -> {
                legs(l, 8, 8, 12, 7);
                l.add(b(BODY, STILL, 0, 2, 2, -12, -6, -12, 24, 16, 26));
                l.add(b(ACCENT, HEAD, 0, 0, -12, -8, -10, -12, 16, 14, 13));
                l.add(b(GLOW, HEAD, 0, 0, -12, -6, -6, -13, 4, 3, 1));
                l.add(b(GLOW, HEAD, 0, 0, -12, 2, -6, -13, 4, 3, 1));
                l.add(b(GLOW, HEAD, 0, 0, -12, -10, -16, -6, 3, 8, 3));
                l.add(b(GLOW, HEAD, 0, 0, -12, 7, -16, -6, 3, 8, 3));
                for (int z = -8; z <= 10; z += 6) l.add(b(GLOW, STILL, 0, -4, z, -2, -7, -2, 4, 7, 4));
            }
            case LORD -> {
                humanoid(l);
                l.add(b(ACCENT, STILL, 0, 0, 2, -6, 0, 0, 12, 20, 1));
                for (int x = -4; x <= 2; x += 3) l.add(b(GLOW, HEAD, 0, 0, 0, x, -12, -4, 2, 4, 2));
            }
            case BREAKER -> {
                humanoid(l);
                l.add(b(ACCENT, STILL, 0, 0, 0, -5, 0, -3, 10, 5, 6));
                l.add(b(GLOW, SPIN, 0, -10, 0, -12, -1, -1, 3, 3, 3));
                l.add(b(GLOW, SPIN, 0, -10, 0, 9, -1, -1, 3, 3, 3));
                l.add(b(GLOW, STILL, 0, 4, -3, -2, -2, 0, 4, 4, 1));
            }
            case CLONE -> humanoid(l);
            case EYELET -> {
                l.add(b(BODY, STILL, 0, 18, 0, -5, -5, -5, 10, 10, 10));
                l.add(b(GLOW, STILL, 0, 18, 0, -3, -3, -6, 6, 6, 1));
            }
        }
        return l;
    }

    public static LayerDefinition create(Kind kind) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        int i = 0;
        for (int[] a : spec(kind)) {
            root.addOrReplaceChild("p" + i++, CubeListBuilder.create().texOffs(0, a[0] * 80)
                    .addBox(a[5], a[6], a[7], a[8], a[9], a[10]), PartPose.offset(a[2], a[3], a[4]));
        }
        return LayerDefinition.create(mesh, 256, 256);
    }

    @Override public ModelPart root() { return root; }

    @Override
    public void setupAnim(Beast e, float swing, float amount, float age, float yaw, float pitch) {
        for (int i = 0; i < anims.length; i++) {
            ModelPart p = root.getChild("p" + i);
            float s = Mth.cos(swing * 0.66f) * amount;
            p.xRot = 0;
            p.yRot = 0;
            switch (anims[i]) {
                case LEG_A, ARM_B -> p.xRot = s * 1.2f;
                case LEG_B, ARM_A -> p.xRot = -s * 1.2f;
                case HEAD -> { p.yRot = yaw * Mth.DEG_TO_RAD; p.xRot = pitch * Mth.DEG_TO_RAD; }
                case SPIN -> p.yRot = age * 0.1f;
                default -> {}
            }
        }
    }
}
