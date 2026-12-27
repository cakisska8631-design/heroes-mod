package kr.heroes;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 모든 괴수와 빌런. 종류(kind)에 따라 패턴이 다름 */
public class Beast extends Monster {
    public final Kind kind;
    private final ServerBossEvent bar;
    private int timer = 80, windup, tired, phase = 1;
    private Runnable pending;
    private float stored;
    private boolean spawnedEyes;
    private final List<Entity> minions = new ArrayList<>();
    public Beast owner;

    public Beast(EntityType<? extends Beast> type, Level level) {
        super(type, level);
        kind = HeroesMod.BEASTS.entrySet().stream().filter(e -> e.getValue() == type).findFirst().get().getKey();
        bar = kind.boss() ? new ServerBossEvent(getType().getDescription(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS) : null;
        xpReward = Math.max(5, kind.points / 2);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new LeapAtTargetGoal(this, 0.4f));
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.1, true));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 16f));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override public boolean causeFallDamage(float d, float m, DamageSource s) { return false; }
    @Override public boolean removeWhenFarAway(double d) { return !kind.boss() && kind != Kind.EYELET; }

    @Override
    public void startSeenByPlayer(ServerPlayer p) { super.startSeenByPlayer(p); if (bar != null) bar.addPlayer(p); }
    @Override
    public void stopSeenByPlayer(ServerPlayer p) { super.stopSeenByPlayer(p); if (bar != null) bar.removePlayer(p); }

    /** 받는 피해 조정 */
    public float defend(DamageSource src, float amount) {
        if (kind == Kind.EYES && minions.stream().anyMatch(Entity::isAlive)) {
            amount *= 0.1f;
            if (level() instanceof ServerLevel l) Fx.burst(l, Fx.RED, position().add(0, 1.5, 0), 6, 0.8);
        }
        if (kind == Kind.APOCAL) amount *= 0.5f;
        if (kind == Kind.MIRROR) stored += amount;
        return amount;
    }

    private void telegraph(ServerLevel level, Vec3 at, double radius, int ticks, Runnable action) {
        windup = ticks;
        pending = action;
        Fx.ring(level, Fx.RED, at, radius);
        Fx.sound(level, this, "roar", 1f, 1.4f);
    }

    private List<LivingEntity> near(Vec3 at, double r) {
        return level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(r),
                e -> e != this && Heroes.canHit(this, e)
                        && (!(e instanceof Beast) || getTags().contains(Heroes.MINION) || e.getTags().contains(Heroes.MINION)));
    }

    private float power(double mul) { return (float) (kind.atk * mul); }

    private void slam(ServerLevel level, Vec3 at, double r, float dmg) {
        for (LivingEntity e : near(at, r)) {
            e.hurt(damageSources().mobAttack(this), dmg);
            e.push(0, 0.8, 0);
            e.hurtMarked = true;
        }
        Fx.burst(level, ParticleTypes.EXPLOSION, at, 8, r / 2);
        Fx.sound(level, this, "quake", 1f, 1f);
    }

    private void beam(ServerLevel level, LivingEntity t, float dmg) {
        Vec3 aim = t.position().add(0, 0.8, 0);
        Vec3 from = position().add(0, getBbHeight() * 0.6, 0);
        telegraph(level, t.position(), 1.2, 20, () -> {
            Fx.line(level, ParticleTypes.END_ROD, from, aim);
            for (LivingEntity e : near(aim, 1.2)) e.hurt(damageSources().mobAttack(this), dmg);
        });
    }

    private Beast child(ServerLevel level, Kind k, Vec3 at) {
        Beast c = HeroesMod.BEASTS.get(k).create(level);
        if (c == null) return null;
        c.moveTo(at.x, at.y, at.z, getYRot(), 0);
        c.addTag(Heroes.NO_REWARD);
        c.owner = this;
        level.addFreshEntity(c);
        minions.add(c);
        return c;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel level = (ServerLevel) level();
        if (bar != null) bar.setProgress(getHealth() / getMaxHealth());

        if (kind == Kind.EYELET) {
            if (owner == null || !owner.isAlive()) { discard(); return; }
            setNoGravity(true);
            double a = tickCount * 0.05 + getId();
            Vec3 goal = owner.position().add(Math.cos(a) * 4, 1.5, Math.sin(a) * 4);
            setDeltaMovement(goal.subtract(position()).scale(0.2));
            LivingEntity t = owner.getTarget();
            if (t != null && (tickCount + getId() * 13) % 70 == 0) {
                Fx.line(level, Fx.RED, position(), t.position().add(0, 1, 0));
                t.hurt(damageSources().mobAttack(this), power(1));
            }
            return;
        }

        minions.removeIf(e -> {
            if (e.isAlive()) return false;
            if (kind == Kind.LORD) { // 쓰러진 부하 흡수
                heal(25);
                var atk = getAttribute(Attributes.ATTACK_DAMAGE);
                if (atk != null) atk.setBaseValue(Math.min(60, atk.getBaseValue() + 1));
                Fx.line(level, ParticleTypes.SOUL, e.position().add(0, 1, 0), position().add(0, 1, 0));
            }
            return true;
        });

        LivingEntity t = getTarget();
        boolean minion = getTags().contains(Heroes.MINION);

        if (kind == Kind.BREAKER) {
            for (var pr : level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class, getBoundingBox().inflate(3),
                    e -> e.getOwner() != this && e.getDeltaMovement().lengthSqr() > 0.05)) {
                pr.setDeltaMovement(Vec3.ZERO);
                pr.hurtMarked = true;
                Fx.burst(level, Fx.PURPLE, pr.position(), 10, 0.2);
            }
        }
        if (t == null || !t.isAlive()) return;
        if (tired > 0) {
            tired--;
            getNavigation().stop();
            if (tired % 5 == 0) Fx.burst(level, ParticleTypes.SMOKE, position().add(0, getBbHeight(), 0), 3, 0.3);
            return;
        }
        if (windup > 0) {
            if (--windup == 0 && pending != null) {
                pending.run();
                pending = null;
                if (kind.boss()) tired = 30;
            }
            return;
        }
        if (--timer > 0 || distanceTo(t) > 32) return;
        timer = 80 + random.nextInt(40);

        switch (kind) {
            case BITER -> { // 통통 튀어 덮치기
                Vec3 v = t.position().subtract(position()).normalize();
                setDeltaMovement(v.x * 0.9, 0.55, v.z * 0.9);
                Fx.sound(level, this, "roar", 0.5f, 2f);
                timer = 40;
            }
            case ANGLER -> RockEntity.shoot(level, this, t, Blocks.MUD, power(1), new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
            case TOAD -> {
                Fx.burst(level, ParticleTypes.ITEM_SLIME, position().add(0, 1, 0), 40, 0.8);
                Vec3 at = t.position();
                telegraph(level, at, 3, 30, () -> slam(level, at, 3, power(1.5)));
            }
            case MIRROR -> {
                if (stored > 0) {
                    Fx.line(level, ParticleTypes.END_ROD, position().add(0, 1, 0), t.position().add(0, 1, 0));
                    t.hurt(damageSources().mobAttack(this), Math.min(stored * 0.5f, power(2)));
                    Fx.sound(level, this, "merge", 1f, 1.8f);
                    stored = 0;
                }
                if (!minion && !getTags().contains(Heroes.NO_REWARD) && minions.isEmpty() && getHealth() < getMaxHealth() * 0.7f) {
                    for (int i = -1; i <= 1; i += 2) {
                        Beast c = child(level, Kind.MIRROR, position().add(i * 2, 0, 0));
                        if (c != null) c.setHealth(10);
                    }
                }
            }
            case GIANT -> {
                if (distanceTo(t) < 6) telegraph(level, position(), 6, 25, () -> slam(level, position(), 6, power(1.3)));
                else RockEntity.shoot(level, this, t, Blocks.MAGMA_BLOCK, power(1), null).radius = 3;
            }
            case EYES -> {
                if (!spawnedEyes) {
                    spawnedEyes = true;
                    for (int i = 0; i < 6; i++) child(level, Kind.EYELET, position().add(i - 3, 2, 2));
                }
                beam(level, t, power(1.2));
                timer = 50;
            }
            case APOCAL -> {
                int now = getHealth() > getMaxHealth() * 0.66f ? 1 : getHealth() > getMaxHealth() * 0.33f ? 2 : 3;
                if (now > phase) {
                    phase = now;
                    Fx.sound(level, this, "roar", 3f, 0.5f);
                    Fx.burst(level, ParticleTypes.EXPLOSION_EMITTER, position(), 2, 1);
                    addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, -1, phase - 2));
                    if (bar != null) bar.setName(Component.translatable("boss.heroes.apocal", phase));
                }
                int pick = random.nextInt(phase == 1 ? 1 : phase == 2 ? 2 : 4);
                if (pick == 0) telegraph(level, position(), 7, 25, () -> slam(level, position(), 7, power(1.2)));
                else if (pick == 1) RockEntity.quake(level, this, t, power(1.2));
                else if (pick == 2) beam(level, t, power(1.3));
                else if (minions.size() < 3) for (int i = 0; i < 3; i++) child(level, Kind.BITER, position().add(i - 1, 1, 2));
                timer = 80 - phase * 12;
            }
            case LORD -> {
                boolean chaos = getHealth() < getMaxHealth() / 2;
                int want = chaos ? 8 : 4;
                if (minions.size() < want) {
                    for (int i = minions.size(); i < want; i++) summonServant(level, t, i);
                    Fx.sound(level, this, "summon", 2f, 0.6f);
                    Fx.ring(level, Fx.GOLD, position(), 4);
                } else {
                    Vec3 spot = t.position();
                    telegraph(level, spot, 3, 25, () -> slam(level, spot, 3, power(1)));
                }
            }
            case BREAKER -> {
                int pick = random.nextInt(getHealth() < getMaxHealth() / 2 ? 3 : 2);
                if (pick == 0) {
                    for (LivingEntity e : near(position(), 14)) {
                        e.setDeltaMovement(position().subtract(e.position()).normalize().scale(1.1).add(0, 0.3, 0));
                        e.hurtMarked = true;
                    }
                    Fx.ring(level, Fx.PURPLE, position(), 5);
                    telegraph(level, position(), 5, 25, () -> slam(level, position(), 5, power(1.2)));
                } else if (pick == 1) {
                    for (LivingEntity e : near(position(), 14)) e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 30, 4));
                    telegraph(level, t.position(), 3, 35, () -> {
                        for (LivingEntity e : near(position(), 16)) {
                            e.removeEffect(MobEffects.LEVITATION);
                            e.setDeltaMovement(0, -2, 0);
                            e.hurtMarked = true;
                            e.hurt(damageSources().mobAttack(this), power(0.8));
                        }
                    });
                } else RockEntity.quake(level, this, t, power(1.4));
            }
            default -> {}
        }
    }

    private void summonServant(ServerLevel level, LivingEntity t, int i) {
        Mob m = (i % 2 == 0 ? EntityType.ZOMBIE : EntityType.SKELETON).create(level);
        if (m == null) return;
        m.moveTo(getX() + random.nextInt(5) - 2, getY() + 0.5, getZ() + random.nextInt(5) - 2, 0, 0);
        m.finalizeSpawn(level, level.getCurrentDifficultyAt(blockPosition()), MobSpawnType.MOB_SUMMONED, null);
        var hp = m.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(60);
        m.setHealth(60);
        m.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1));
        m.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, -1, 1));
        m.addTag(Heroes.NO_REWARD);
        m.setCustomName(Component.literal("★2"));
        m.setTarget(t);
        level.addFreshEntity(m);
        minions.add(m);
    }
}
