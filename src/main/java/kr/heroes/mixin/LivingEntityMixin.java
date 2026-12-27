package kr.heroes.mixin;

import kr.heroes.Heroes;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
public class LivingEntityMixin {
    @ModifyVariable(method = "hurt", at = @At("HEAD"), argsOnly = true)
    private float heroes$scaleDamage(float value, DamageSource source, float original) {
        return Heroes.scaleDamage((LivingEntity) (Object) this, source, value);
    }
}
