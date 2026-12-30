package kr.heroes;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** 1.1.0 캐릭터: 3=크로노스, 4=검신, 5=에러404 */
public class Extra {
    public static final String FROZEN = "hr_frozen";
    public static final String CLONE = "hr_clone";

    private record Snap(Vec3 pos, float yaw, float pitch, float health, int food, ServerLevel level) {}
    private static class State {
        final Deque<Snap> history = new ArrayDeque<>();
        int cdV, cdZ, cdB, clocks = 3, clockWait, stack, stackTime, guardCd, punchTicks;
        LivingEntity punch;
        boolean zone;
    }
    private static class Freeze { long until; boolean hadNoAi; }
    private static class Dot { ServerPlayer owner; LivingEntity target; int ticks; boolean rot; }
    private static class Wave { ServerPlayer owner; Vec3 pos, dir; int ticks; final Set<Integer> hit = new HashSet<>(); }
    private static class Lag { LivingEntity target; Vec3 pos; int ticks; }
    private static class Stop { ServerPlayer owner; Vec3 center; ServerLevel level; int ticks; final Map<Projectile, Vec3> shots = new HashMap<>(); }

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static final Map<Mob, Freeze> FREEZES = new HashMap<>();
    private static final Map<LivingEntity, Long> SLOWS = new HashMap<>();
    private static final Map<Beast, Long> CLONES = new HashMap<>();
    private static final Set<UUID> CLONE_IDS = new HashSet<>();
    private static final List<Dot> DOTS = new ArrayList<>();
    private static final List<Wave> WAVES = new ArrayList<>();
    private static final List<Lag> LAGS = new ArrayList<>();
    private static final List<Stop> STOPS = new ArrayList<>();
    private static long now;

    private static State state(ServerPlayer p) { return STATES.computeIfAbsent(p.getUUID(), k -> new State()); }
    private static void msg(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("msg.heroes." + key, args), true);
    }
    private static boolean pay(ServerPlayer p, double cost) {
        Data.Profile d = Heroes.data(p);
        if (p.getAbilities().instabuild) return true;
        if (d.mana < cost) { msg(p, "mana"); return false; }
        d.mana -= cost;
        return true;
    }
    private static boolean ready(ServerPlayer p, int cd) {
        if (cd > 0) msg(p, "cooldown", cd / 20 + 1);
        return cd <= 0;
    }
    private static boolean has(ServerPlayer p, Item item) {
        if (p.getInventory().countItem(item) > 0) return true;
        msg(p, "need_item", item.getDescription());
        return false;
    }
    private static boolean boss(LivingEntity e) {
        return e instanceof WitherBoss || e instanceof EnderDragon || e instanceof Warden || e instanceof Beast b && b.kind.boss();
    }
    private static List<LivingEntity> near(ServerPlayer p, Vec3 at, double r) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r),
                e -> e.position().distanceTo(at) <= r + e.getBbWidth() && Heroes.canHit(p, e));
    }
    private static void hit(ServerPlayer p, LivingEntity e, float dmg, boolean pierce) {
        e.invulnerableTime = 0;
        e.hurt(pierce ? p.damageSources().indirectMagic(p, p) : p.damageSources().playerAttack(p), Heroes.skill(p, dmg));
    }

    /** 벽에 막히기 직전까지의 위치 */
    private static Vec3 reach(ServerPlayer p, Vec3 dir, double max) {
        Vec3 best = p.position();
        for (double d = 0.5; d <= max; d += 0.5) {
            Vec3 off = dir.scale(d);
            if (!p.serverLevel().noCollision(p, p.getBoundingBox().move(off))) break;
            best = p.position().add(off);
        }
        return best;
    }

    public static void key(ServerPlayer p, Data.Profile d, int key, boolean down) {
        State s = state(p);
        ServerLevel level = p.serverLevel();
        if (!down) { if (key == 0) s.zone = false; return; }
        if (key == 4) {
            if (d.gauge < 100) { msg(p, "gauge", (int) d.gauge); return; }
            if (d.cls == 4 && !has(p, HeroesMod.GOD_SWORD)) return;
            d.gauge = 0;
            if (d.cls == 3) timeStop(p);
            else if (d.cls == 4) heavenSword(p);
            else notFound(p);
            return;
        }
        if (d.cls == 3) chronos(p, s, level, key);
        else if (d.cls == 4) swordGod(p, s, level, key);
        else error(p, s, level, key);
    }

    // ───────── 크로노스 ─────────
    private static void chronos(ServerPlayer p, State s, ServerLevel level, int key) {
        switch (key) {
            case 0 -> {
                if (s.history.size() < 2) { msg(p, "nohistory"); return; }
                if (!pay(p, 30)) return;
                Snap snap = s.history.peekLast();
                for (int i = 0; i < 100 && !s.history.isEmpty(); i++) snap = s.history.pollLast();
                if (snap.level() != level) return;
                Fx.line(level, ParticleTypes.REVERSE_PORTAL, p.position().add(0, 1, 0), snap.pos().add(0, 1, 0));
                p.teleportTo(level, snap.pos().x, snap.pos().y, snap.pos().z, snap.yaw(), snap.pitch());
                p.setHealth(Math.min(p.getMaxHealth(), snap.health()));
                p.getFoodData().setFoodLevel(snap.food());
                p.fallDistance = 0;
                p.clearFire();
                Fx.sound(level, p, "time", 1f, 1.5f);
            }
            case 1 -> {
                if (!ready(p, s.cdV)) return;
                LivingEntity t = Heroes.look(p, 8);
                if (t == null || !Heroes.canHit(p, t) || !pay(p, 30)) return;
                s.punch = t;
                s.punchTicks = 0;
                s.cdV = 240;
            }
            case 2 -> {
                if (!has(p, HeroesMod.WATCH)) return;
                if (s.clocks <= 0) { msg(p, "noclock"); return; }
                LivingEntity t = Heroes.look(p, 24);
                if (!(t instanceof Mob m) || !Heroes.canHit(p, t)) return;
                s.clocks--;
                Fx.line(level, Fx.GOLD, p.getEyePosition(), t.position().add(0, 1, 0));
                freeze(m, 60);
                hit(p, t, 4, false);
                Fx.ring(level, Fx.GOLD, t.position(), 1.2);
                Fx.sound(level, t, "time", 1f, 2f);
            }
            case 3 -> {
                if (!ready(p, s.cdB)) return;
                LivingEntity t = Heroes.look(p, 24);
                if (t == null || !Heroes.canHit(p, t) || !pay(p, 50)) return;
                Dot dot = new Dot();
                dot.owner = p; dot.target = t; dot.ticks = 100; dot.rot = true;
                DOTS.add(dot);
                s.cdB = 600;
                Fx.sound(level, t, "time", 1.5f, 0.5f);
            }
            default -> {}
        }
    }

    private static void freeze(Mob m, int ticks) {
        Freeze f = FREEZES.get(m);
        if (f == null) {
            f = new Freeze();
            f.hadNoAi = m.isNoAi();
            FREEZES.put(m, f);
            m.addTag(FROZEN);
            m.setNoAi(true);
            m.setDeltaMovement(Vec3.ZERO);
        }
        f.until = Math.max(f.until, now + ticks);
    }
    private static void thaw(Mob m, Freeze f) {
        m.setNoAi(f.hadNoAi);
        m.removeTag(FROZEN);
    }

    private static void timeStop(ServerPlayer p) {
        Stop st = new Stop();
        st.owner = p; st.center = p.position(); st.level = p.serverLevel(); st.ticks = 160;
        STOPS.add(st);
        Fx.sound(st.level, p, "time", 3f, 0.6f);
    }

    public static boolean stopped(net.minecraft.world.level.Level level, Vec3 pos) {
        return STOPS.stream().anyMatch(s -> s.level == level && s.center.distanceTo(pos) < 30);
    }

    // ───────── 검신 ─────────
    private static void swordGod(ServerPlayer p, State s, ServerLevel level, int key) {
        if (!has(p, HeroesMod.GOD_SWORD)) return;
        Vec3 look = p.getLookAngle();
        Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
        switch (key) {
            case 0 -> {
                s.zone = true;
                Fx.sound(level, p, "slash", 1f, 1.2f);
            }
            case 1 -> {
                if (!ready(p, s.cdV) || !pay(p, 30)) return;
                s.cdV = 160;
                Vec3 mid = p.getEyePosition().add(look.scale(5));
                Vec3 a = mid.add(side.scale(7)).add(0, 4, 0), b = mid.subtract(side.scale(7)).add(0, -4, 0);
                Fx.line(level, ParticleTypes.END_ROD, a, b);
                Fx.line(level, Fx.PURPLE, a.add(0, 0.4, 0), b.add(0, 0.4, 0));
                for (LivingEntity e : near(p, p.position(), 12)) {
                    if (e.position().subtract(p.position()).normalize().dot(look) > 0.4) hit(p, e, 25, true);
                }
                Fx.sound(level, p, "slash", 2f, 0.7f);
            }
            case 2 -> {
                if (!ready(p, s.cdZ) || !pay(p, 40)) return;
                s.cdZ = 240;
                Vec3 from = p.position(), to = reach(p, look, 30);
                Set<LivingEntity> targets = new HashSet<>();
                for (double i = 0; i <= 1; i += 0.05) targets.addAll(near(p, from.lerp(to, i), 3));
                Fx.line(level, ParticleTypes.END_ROD, from.add(0, 1, 0), to.add(0, 1, 0));
                for (double i = 0; i <= 1; i += 0.1) Fx.burst(level, ParticleTypes.SWEEP_ATTACK, from.lerp(to, i).add(0, 1, 0), 2, 0.8);
                p.teleportTo(to.x, to.y, to.z);
                p.fallDistance = 0;
                targets.forEach(e -> hit(p, e, 30, false));
                Fx.sound(level, p, "slash", 2f, 1.6f);
            }
            case 3 -> {
                if (!ready(p, s.cdB) || !pay(p, 20)) return;
                s.cdB = 80;
                Wave w = new Wave();
                w.owner = p; w.pos = p.getEyePosition(); w.dir = look; w.ticks = 24;
                WAVES.add(w);
                Fx.sound(level, p, "slash", 1f, 1f);
            }
            default -> {}
        }
    }

    private static void heavenSword(ServerPlayer p) {
        Vec3 at = p.pick(40, 1f, false).getLocation();
        RockEntity.heaven(p.serverLevel(), p, at, Heroes.skill(p, 60));
        Fx.ring(p.serverLevel(), Fx.GOLD, at, 15);
        Fx.sound(p.serverLevel(), p, "slash", 3f, 0.5f);
    }

    // ───────── 에러404 ─────────
    private static void error(ServerPlayer p, State s, ServerLevel level, int key) {
        if (!has(p, HeroesMod.GLITCH)) return;
        switch (key) {
            case 0 -> {
                LivingEntity t = Heroes.look(p, 32);
                if (t == null || !Heroes.canHit(p, t) || LAGS.stream().anyMatch(l -> l.target == t) || !pay(p, 20)) return;
                Lag l = new Lag();
                l.target = t; l.pos = t.position(); l.ticks = 60;
                LAGS.add(l);
                Fx.sound(level, t, "glitch", 1f, 0.8f);
            }
            case 1 -> {
                if (!ready(p, s.cdV) || !pay(p, 15)) return;
                s.cdV = 80;
                LivingEntity t = Heroes.look(p, 32);
                Vec3 from = p.position();
                if (t != null && Heroes.canHit(p, t)) {
                    Vec3 to = t.position();
                    p.teleportTo(to.x, to.y, to.z);
                    t.teleportTo(from.x, from.y, from.z);
                } else {
                    Vec3 to = reach(p, p.getLookAngle(), 12);
                    p.teleportTo(to.x, to.y, to.z);
                }
                p.fallDistance = 0;
                Fx.burst(level, Fx.PURPLE, from.add(0, 1, 0), 40, 0.5);
                Fx.sound(level, p, "glitch", 1f, 1.4f);
            }
            case 2 -> {
                if (!ready(p, s.cdZ) || !pay(p, 35)) return;
                s.cdZ = 300;
                for (LivingEntity e : near(p, p.position(), 10)) {
                    Dot dot = new Dot();
                    dot.owner = p; dot.target = e; dot.ticks = 100;
                    DOTS.add(dot);
                }
                Fx.sound(level, p, "glitch", 2f, 0.6f);
            }
            case 3 -> {
                if (!ready(p, s.cdB) || !pay(p, 40)) return;
                s.cdB = 400;
                for (int i = 0; i < 3; i++) {
                    Beast c = HeroesMod.BEASTS.get(Kind.CLONE).create(level);
                    if (c == null) continue;
                    double a = i * Math.PI * 2 / 3;
                    c.moveTo(p.getX() + Math.cos(a) * 3, p.getY(), p.getZ() + Math.sin(a) * 3, p.getYRot(), 0);
                    c.setNoAi(true);
                    c.addTag(CLONE);
                    c.addTag(Heroes.NO_REWARD);
                    CLONE_IDS.add(c.getUUID());
                    CLONES.put(c, now + 100);
                    level.addFreshEntity(c);
                }
                Fx.sound(level, p, "glitch", 1f, 1f);
            }
            default -> {}
        }
    }

    private static void notFound(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        for (LivingEntity e : near(p, p.position(), 20)) {
            if (boss(e)) hit(p, e, e.getMaxHealth() * 0.3f, true);
            else if (e instanceof Enemy) {
                Fx.burst(level, Fx.PURPLE, e.position().add(0, 1, 0), 40, 0.5);
                e.invulnerableTime = 0;
                e.hurt(p.damageSources().indirectMagic(p, p), 1000000f);
            }
        }
        Fx.sound(level, p, "glitch", 3f, 0.4f);
    }

    /** 캐릭터 전용 지속 효과. 초당 마나 소모량을 돌려줌 */
    public static double tick(ServerPlayer p, Data.Profile d) {
        State s = state(p);
        ServerLevel level = p.serverLevel();
        double fast = d.cls == 3 ? 1 : 0;
        Heroes.modifier(p, Attributes.MOVEMENT_SPEED, "chrono_spd", fast, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        Heroes.modifier(p, Attributes.ATTACK_SPEED, "chrono_aspd", fast, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        if (s.cdV > 0) s.cdV--;
        if (s.cdZ > 0) s.cdZ--;
        if (s.cdB > 0) s.cdB--;
        if (s.guardCd > 0) s.guardCd--;
        if (s.stackTime > 0 && --s.stackTime == 0) s.stack = 0;
        if (d.cls == 3) {
            if (s.history.peekLast() != null && s.history.peekLast().level() != level) s.history.clear();
            s.history.addLast(new Snap(p.position(), p.getYRot(), p.getXRot(), p.getHealth(), p.getFoodData().getFoodLevel(), level));
            while (s.history.size() > 1200) s.history.pollFirst();
            if (s.clocks < 3 && ++s.clockWait >= 100) { s.clocks++; s.clockWait = 0; }
            if (s.punch != null) {
                LivingEntity t = s.punch;
                if (!t.isAlive() || t.level() != level || t.distanceTo(p) > 32 || s.punchTicks >= 60) s.punch = null;
                else {
                    int hits = (s.punchTicks + 1) * 99 / 60 - s.punchTicks * 99 / 60;
                    float dmg = (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE) / 10f;
                    for (int i = 0; i < hits && t.isAlive(); i++) {
                        t.invulnerableTime = 0;
                        t.hurt(p.damageSources().playerAttack(p), dmg);
                    }
                    Fx.burst(level, ParticleTypes.CRIT, t.position().add(0, t.getBbHeight() / 2, 0), 6, 0.5);
                    if (s.punchTicks % 4 == 0) Fx.sound(level, t, "slash", 0.4f, 2f);
                    s.punchTicks++;
                }
            }
        }
        if (d.cls == 4 && s.zone) {
            if (p.tickCount % 5 == 0) {
                for (LivingEntity e : near(p, p.position(), 15)) hit(p, e, 3, false);
                for (int i = 0; i < 40; i++) {
                    double a = level.random.nextDouble() * Math.PI * 2, r = Math.sqrt(level.random.nextDouble()) * 15;
                    Fx.burst(level, ParticleTypes.SWEEP_ATTACK, p.position().add(Math.cos(a) * r, 0.3 + level.random.nextDouble() * 2, Math.sin(a) * r), 1, 0);
                }
                Fx.ring(level, Fx.GOLD, p.position(), 15);
                Fx.sound(level, p, "slash", 0.5f, 1.8f);
            }
            return 10;
        }
        return 0;
    }

    public static void stopHolding(ServerPlayer p) { state(p).zone = false; }

    /** 피해를 줄 때: 패시브 적용 */
    public static float onHit(LivingEntity victim, DamageSource src, float amount) {
        if (!(src.getEntity() instanceof ServerPlayer p) || victim == p || amount <= 0) return amount;
        int cls = Heroes.data(p).cls;
        if (cls == 3) {
            Heroes.modifier(victim, Attributes.MOVEMENT_SPEED, "chrono_slow", -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            SLOWS.put(victim, now + 60);
        } else if (cls == 4 && p.getMainHandItem().is(HeroesMod.GOD_SWORD)) {
            State s = state(p);
            amount *= 1 + 0.03f * s.stack;
            s.stack = Math.min(100, s.stack + 1);
            s.stackTime = 100;
        } else if (cls == 5) {
            var effect = switch (victim.getRandom().nextInt(4)) {
                case 0 -> MobEffects.MOVEMENT_SLOWDOWN;
                case 1 -> MobEffects.LEVITATION;
                case 2 -> MobEffects.GLOWING;
                default -> MobEffects.WEAKNESS;
            };
            victim.addEffect(new MobEffectInstance(effect, 60));
        }
        return amount;
    }

    public static void sync(ServerPlayer p, CompoundTag t) {
        State s = state(p);
        t.putInt("clocks", s.clocks);
        t.putInt("stack", s.stack);
    }

    public static void reset(ServerPlayer p) {
        STATES.remove(p.getUUID());
        DOTS.removeIf(x -> x.owner == p);
        WAVES.removeIf(x -> x.owner == p);
        LAGS.clear();
        STOPS.forEach(Extra::release);
        STOPS.clear();
        FREEZES.forEach(Extra::thaw);
        FREEZES.clear();
        CLONES.keySet().forEach(Entity::discard);
        CLONES.clear();
    }

    private static void release(Stop st) {
        st.shots.forEach((pr, v) -> {
            pr.setNoGravity(false);
            pr.setDeltaMovement(v);
            pr.hurtMarked = true;
        });
    }

    private static void world() {
        now++;
        for (var it = STOPS.iterator(); it.hasNext(); ) {
            Stop st = it.next();
            if (st.ticks-- <= 0 || st.owner.level() != st.level) { release(st); it.remove(); continue; }
            double r = Math.min(30, (160 - st.ticks) * 2);
            AABB area = new AABB(st.center, st.center).inflate(r);
            for (Mob m : st.level.getEntitiesOfClass(Mob.class, area, x -> x.isAlive() && x.position().distanceTo(st.center) <= r)) freeze(m, 2);
            for (Projectile pr : st.level.getEntitiesOfClass(Projectile.class, area, x -> x.getOwner() != st.owner)) {
                st.shots.computeIfAbsent(pr, Entity::getDeltaMovement);
                pr.setNoGravity(true);
                pr.setDeltaMovement(Vec3.ZERO);
                pr.hurtMarked = true;
            }
            if (st.ticks % 10 == 0) Fx.ring(st.level, Fx.GOLD, st.center, r);
        }
        FREEZES.entrySet().removeIf(e -> {
            if (e.getKey().isAlive() && now < e.getValue().until) return false;
            thaw(e.getKey(), e.getValue());
            return true;
        });
        SLOWS.entrySet().removeIf(e -> {
            if (e.getKey().isAlive() && now < e.getValue()) return false;
            Heroes.modifier(e.getKey(), Attributes.MOVEMENT_SPEED, "chrono_slow", 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            return true;
        });
        for (Dot dot : new ArrayList<>(DOTS)) {
            LivingEntity t = dot.target;
            if (!t.isAlive() || dot.ticks-- <= 0 || !(t.level() instanceof ServerLevel level)) { DOTS.remove(dot); continue; }
            if (dot.ticks % 4 == 0) Fx.burst(level, dot.rot ? ParticleTypes.ASH : Fx.PURPLE, t.position().add(0, t.getBbHeight() / 2, 0), 8, 0.4);
            if (dot.ticks % 20 != 0) continue;
            if (dot.rot) hit(dot.owner, t, t.getMaxHealth() * (boss(t) ? 0.02f : 0.08f), true);
            else {
                hit(dot.owner, t, 4, true);
                if (t instanceof Mob m) DOTS.stream().filter(o -> !o.rot && o.target != t && o.target.isAlive()).findAny()
                        .ifPresent(o -> m.setTarget(o.target));
            }
        }
        for (Wave w : new ArrayList<>(WAVES)) {
            ServerLevel level = w.owner.serverLevel();
            if (w.ticks-- <= 0) { WAVES.remove(w); continue; }
            w.pos = w.pos.add(w.dir.scale(1.5));
            Vec3 side = new Vec3(-w.dir.z, 0, w.dir.x).normalize().scale(3).add(0, 2, 0);
            Fx.line(level, ParticleTypes.END_ROD, w.pos.add(side), w.pos.subtract(side));
            for (LivingEntity e : near(w.owner, w.pos, 3)) if (w.hit.add(e.getId())) hit(w.owner, e, 14, false);
        }
        for (var it = LAGS.iterator(); it.hasNext(); ) {
            Lag l = it.next();
            if (!l.target.isAlive() || l.ticks-- <= 0 || !(l.target.level() instanceof ServerLevel level)) { it.remove(); continue; }
            if (l.ticks % 10 == 0) {
                l.target.teleportTo(l.pos.x, l.pos.y, l.pos.z);
                Fx.burst(level, Fx.PURPLE, l.pos.add(0, 1, 0), 20, 0.5);
                Fx.sound(level, l.target, "glitch", 0.5f, 2f);
            }
        }
        CLONES.entrySet().removeIf(e -> {
            Beast c = e.getKey();
            if (!(c.level() instanceof ServerLevel level)) return true;
            List<Mob> foes = level.getEntitiesOfClass(Mob.class, c.getBoundingBox().inflate(16),
                    m -> m instanceof Enemy && !(m instanceof Beast b && b.kind == Kind.CLONE) && !m.getTags().contains(Heroes.MINION));
            if (c.isAlive() && now < e.getValue()) {
                if (now % 10 == 0) foes.forEach(m -> m.setTarget(c));
                return false;
            }
            for (Mob m : foes) if (m.distanceTo(c) < 4) m.hurt(c.damageSources().magic(), 10);
            Fx.burst(level, ParticleTypes.EXPLOSION, c.position().add(0, 1, 0), 3, 0.5);
            c.discard();
            return true;
        });
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> world());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            STATES.clear(); FREEZES.clear(); SLOWS.clear(); CLONES.clear(); CLONE_IDS.clear();
            DOTS.clear(); WAVES.clear(); LAGS.clear(); STOPS.clear();
        });
        ServerEntityEvents.ENTITY_LOAD.register((e, level) -> {
            if (e.getTags().contains(CLONE) && !CLONE_IDS.contains(e.getUUID())) level.getServer().execute(e::discard);
            else if (e instanceof Mob m && e.getTags().contains(FROZEN) && !FREEZES.containsKey(m)) {
                m.setNoAi(false);
                m.removeTag(FROZEN);
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((e, level) -> {
            if (e instanceof Mob m && FREEZES.containsKey(m)) thaw(m, FREEZES.remove(m));
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, src, amount) -> {
            if (!(e instanceof ServerPlayer p) || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
            int cls = Heroes.data(p).cls;
            if (cls == 5 && p.getRandom().nextInt(4) == 0) {
                Fx.burst(p.serverLevel(), Fx.PURPLE, p.position().add(0, 1, 0), 15, 0.5);
                Fx.sound(p.serverLevel(), p, "glitch", 0.5f, 1.8f);
                return false;
            }
            Vec3 from = src.getSourcePosition();
            State s = state(p);
            if (cls == 4 && s.guardCd == 0 && from != null && p.getMainHandItem().is(HeroesMod.GOD_SWORD)
                    && from.subtract(p.position()).normalize().dot(p.getLookAngle()) > 0.2) {
                s.guardCd = 40;
                Fx.burst(p.serverLevel(), ParticleTypes.CRIT, p.getEyePosition().add(p.getLookAngle()), 20, 0.3);
                Fx.sound(p.serverLevel(), p, "slash", 1f, 2f);
                return false;
            }
            return true;
        });
    }
}
