package kr.heroes;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 이기어검: 주인 주위를 돌다가 지정한 적을 공격 */
public class SwordEntity extends Entity {
    public ServerPlayer owner;
    public LivingEntity target;
    public int index;
    private int hitWait;

    public SwordEntity(EntityType<? extends SwordEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) return;
        if (owner == null || !owner.isAlive() || owner.level() != level || !Heroes.session(owner).swords.contains(this)) {
            discard();
            return;
        }
        if (target != null && (!target.isAlive() || target.level() != level || target.distanceTo(owner) > 40)) target = null;
        if (hitWait > 0) hitWait--;
        Vec3 goal;
        if (target != null && hitWait == 0) {
            goal = target.position().add(0, target.getBbHeight() / 2, 0);
            if (position().distanceTo(goal) < 1.3) {
                target.invulnerableTime = 0;
                target.hurt(damageSources().playerAttack(owner), Heroes.skill(owner, 2f));
                Fx.sound(level, this, "sword", 0.8f, 1.3f);
                Fx.burst(level, Fx.PURPLE, goal, 12, 0.3);
                hitWait = 12;
            }
        } else {
            int ring = index / 16;
            double a = level.getGameTime() * 0.12 + index * Math.PI / 8 + ring * 0.2;
            double r = 1.8 + ring * 0.6;
            goal = owner.position().add(Math.cos(a) * r, 1.0 + ring % 3 * 0.6, Math.sin(a) * r);
        }
        Vec3 d = goal.subtract(position());
        if (d.length() > 1.4) d = d.normalize().scale(1.4);
        setPos(position().add(d));
        if (tickCount % 8 == 0) Fx.burst(level, Fx.PURPLE, position(), 1, 0.05);
    }
}
