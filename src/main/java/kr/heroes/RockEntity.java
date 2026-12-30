package kr.heroes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 던지는 땅덩어리/탄환. 부딪히면 부서짐 */
public class RockEntity extends Entity {
    private static final EntityDataAccessor<CompoundTag> BLOCKS = SynchedEntityData.defineId(RockEntity.class, EntityDataSerializers.COMPOUND_TAG);
    public LivingEntity owner, aim;
    public float damage = 8;
    public double radius = 2;
    public MobEffectInstance effect;
    private int lift;
    private Vec3 motion;

    public RockEntity(EntityType<? extends RockEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public CompoundTag blocks() { return entityData.get(BLOCKS); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(BLOCKS, new CompoundTag()); }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}

    private void setBlocks(List<int[]> offsets, List<Integer> states) {
        int[] o = new int[offsets.size() * 3];
        for (int i = 0; i < offsets.size(); i++) System.arraycopy(offsets.get(i), 0, o, i * 3, 3);
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("o", o);
        tag.putIntArray("s", states);
        entityData.set(BLOCKS, tag);
    }

    /** 작은 탄환 하나 */
    public static RockEntity shoot(ServerLevel level, LivingEntity owner, LivingEntity aim, Block block, float damage, MobEffectInstance effect) {
        RockEntity r = new RockEntity(HeroesMod.ROCK_ENTITY, level);
        r.owner = owner; r.aim = aim; r.damage = damage; r.effect = effect; r.lift = 8;
        r.setPos(owner.getX(), owner.getY() + owner.getBbHeight() + 0.3, owner.getZ());
        r.setBlocks(List.of(new int[]{0, 0, 0}), List.of(Block.getId(block.defaultBlockState())));
        level.addFreshEntity(r);
        return r;
    }

    /** 실제로 땅을 파내서 던짐. 기반암과 상자류는 제외 */
    public static void quake(ServerLevel level, LivingEntity owner, LivingEntity aim, float damage) {
        Vec3 look = owner.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
        BlockPos center = BlockPos.containing(owner.position().add(flat.scale(6))).below();
        for (int i = 0; i < 6 && level.getBlockState(center).isAir(); i++) center = center.below();
        List<int[]> offsets = new ArrayList<>();
        List<Integer> states = new ArrayList<>();
        for (int x = -3; x <= 3; x++) for (int y = -3; y <= 0; y++) for (int z = -3; z <= 3; z++) {
            if (x * x + y * y * 1.5 + z * z > 11) continue;
            BlockPos p = center.offset(x, y, z);
            BlockState s = level.getBlockState(p);
            if (s.isAir() || !s.getFluidState().isEmpty() || s.hasBlockEntity() || s.getDestroySpeed(level, p) < 0) continue;
            offsets.add(new int[]{x, y, z});
            states.add(Block.getId(s));
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        }
        if (offsets.isEmpty()) return;
        RockEntity r = new RockEntity(HeroesMod.ROCK_ENTITY, level);
        r.owner = owner; r.aim = aim; r.damage = damage; r.radius = 6; r.lift = 30;
        r.setPos(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
        r.setBlocks(offsets, states);
        level.addFreshEntity(r);
        Fx.sound(level, owner, "quake", 2f, 0.8f);
    }

    /** 천검강림: 하늘에서 떨어지는 거대한 검 */
    public static void heaven(ServerLevel level, LivingEntity owner, Vec3 at, float damage) {
        RockEntity r = new RockEntity(HeroesMod.ROCK_ENTITY, level);
        r.owner = owner; r.damage = damage; r.radius = 15; r.motion = new Vec3(0, -1, 0);
        List<int[]> offsets = new ArrayList<>();
        List<Integer> states = new ArrayList<>();
        for (int y = 0; y < 17; y++) {
            int w = y == 0 ? 0 : y == 12 ? 3 : y > 12 ? 0 : 1;
            Block block = y < 12 ? Blocks.IRON_BLOCK : Blocks.GOLD_BLOCK;
            for (int x = -w; x <= w; x++) {
                offsets.add(new int[]{x, y, 0});
                states.add(Block.getId(block.defaultBlockState()));
            }
        }
        r.setPos(at.x, at.y + 30, at.z);
        r.setBlocks(offsets, states);
        level.addFreshEntity(r);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) return;
        if (owner == null || !owner.isAlive()) { discard(); return; }
        if (owner != null && !(owner instanceof ServerPlayer) && Extra.stopped(level, position())) return;
        if (lift > 0) {
            lift--;
            setPos(getX(), getY() + 0.25, getZ());
            return;
        }
        if (motion == null) {
            Vec3 goal = aim != null && aim.isAlive() ? aim.position().add(0, 0.5, 0)
                    : owner.getEyePosition().add(owner.getLookAngle().scale(25));
            motion = goal.subtract(position()).normalize().scale(1.1);
        }
        setPos(position().add(motion));
        // 그라비톤 패시브: 발사체가 앞에서 멈춤
        for (ServerPlayer p : level.players()) {
            if (p != owner && Heroes.isGraviton(p) && p.distanceTo(this) < radius + 2) {
                Fx.burst(level, Fx.PURPLE, position(), 30, 0.6);
                Fx.sound(level, p, "press", 1f, 1.5f);
                discard();
                return;
            }
        }
        boolean hit = !level.getBlockState(blockPosition()).getCollisionShape(level, blockPosition()).isEmpty()
                || !level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius / 3),
                e -> e != owner && Heroes.canHit(owner, e)).isEmpty();
        if (hit || tickCount > 120) explode(level);
    }

    private void explode(ServerLevel level) {
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius), e -> e != owner && Heroes.canHit(owner, e))) {
            e.hurt(owner instanceof net.minecraft.world.entity.player.Player pl ? damageSources().playerAttack(pl) : damageSources().mobAttack(owner), damage);
            if (effect != null) e.addEffect(new MobEffectInstance(effect));
        }
        int[] states = blocks().getIntArray("s");
        if (states.length > 0) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Block.stateById(states[0])),
                getX(), getY(), getZ(), 80, radius / 2, radius / 2, radius / 2, 0.2);
        Fx.burst(level, ParticleTypes.EXPLOSION, position(), (int) radius, radius / 3);
        Fx.sound(level, this, "quake", 1f, 1.3f);
        discard();
    }
}
