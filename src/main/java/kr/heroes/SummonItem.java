package kr.heroes;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.context.UseOnContext;

public class SummonItem extends HeroItem {
    private final Kind kind;
    public SummonItem(Kind kind, Properties p) { super(p); this.kind = kind; }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getLevel() instanceof ServerLevel level) {
            BlockPos pos = ctx.getClickedPos().relative(ctx.getClickedFace());
            Beast beast = HeroesMod.BEASTS.get(kind).spawn(level, pos, MobSpawnType.SPAWN_EGG);
            if (beast == null) return InteractionResult.FAIL;
            beast.setPersistenceRequired();
            Fx.sound(level, beast, "roar", 1f, kind.boss() ? 0.7f : 1.2f);
            if (ctx.getPlayer() == null || !ctx.getPlayer().getAbilities().instabuild) ctx.getItemInHand().shrink(1);
        }
        return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
    }
}
