package kr.heroes.mixin;

import kr.heroes.Heroes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
public class MobMixin {
    /** 소환수는 주인이나 다른 소환수를 공격하지 않음 */
    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void heroes$friendly(LivingEntity target, CallbackInfo ci) {
        Mob self = (Mob) (Object) this;
        if (target != null && self.getTags().contains(Heroes.MINION)
                && (target instanceof Player || target.getTags().contains(Heroes.MINION))) ci.cancel();
    }
}
