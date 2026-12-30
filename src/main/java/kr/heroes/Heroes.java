package kr.heroes;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** 스킬, 마나, 등급, 소환수 관리 (서버) */
public class Heroes {
    public static final String MINION = "hr_minion";
    public static final String NO_REWARD = "hr_noreward";
    public static final String[] GRADES = {"F", "F+", "E", "E+", "D", "D+", "C", "C+", "B", "B+", "A", "A+",
            "S", "S+", "SS", "SS+", "X", "X+", "Z", "Z+", "EX", "EX+"};

    public static class Session {
        public final List<SwordEntity> swords = new ArrayList<>();
        public boolean swordHold;
        public boolean board, gaveFlight;
        public LivingEntity held, pressed;
        public int pressTicks, pressCd, grabCd, swordCd, swapCd, ult;
        public final Map<Integer, Mob> out = new HashMap<>();
        public final Map<UUID, Long> airCd = new HashMap<>();
    }
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Set<UUID> ALIVE_MINIONS = new HashSet<>();

    public static Session session(ServerPlayer p) { return SESSIONS.computeIfAbsent(p.getUUID(), k -> new Session()); }
    public static Data.Profile data(ServerPlayer p) { return Data.get(p.server, p.getUUID()); }
    public static boolean isGraviton(ServerPlayer p) { return data(p).cls == 1; }
    public static double maxMana(Data.Profile d) { return 100 + d.stats[3] * 5; }
    public static float skill(ServerPlayer p, float base) { return base * (1 + 0.02f * data(p).stats[4]); }
    public static double grade(Data.Profile d, int i) { return 5.0 * i * (i + 1); }
    public static int gradeIndex(Data.Profile d) {
        int i = 0;
        while (i < GRADES.length - 1 && d.heroPoints >= grade(d, i + 1)) i++;
        return i;
    }
    public static double power(Data.Unit u) { return Math.pow(2, u.star) * (1 + 0.03 * u.level); }

    /** 스킬이 때려도 되는 대상인지 */
    public static boolean canHit(LivingEntity owner, LivingEntity e) {
        if (!e.isAlive() || e == owner || e.getTags().contains(Extra.CLONE)) return false;
        if (owner instanceof ServerPlayer) return !e.getTags().contains(MINION);
        if (owner.getTags().contains(MINION)) return !(e instanceof ServerPlayer) && !e.getTags().contains(MINION);
        return e instanceof ServerPlayer || e.getTags().contains(MINION);
    }

    public static LivingEntity look(ServerPlayer p, double range) {
        Vec3 a = p.getEyePosition();
        Vec3 b = a.add(p.getLookAngle().scale(range));
        double max = p.pick(range, 1f, false).getLocation().distanceToSqr(a) + 2;
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, a, b, new AABB(a, b).inflate(1),
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator(), Math.min(max, range * range));
        return hit == null ? null : (LivingEntity) hit.getEntity();
    }

    private static boolean has(ServerPlayer p, Item item) { return p.getInventory().countItem(item) > 0; }
    private static void give(ServerPlayer p, Item item) {
        if (has(p, item)) return;
        ItemStack s = new ItemStack(item);
        if (!p.getInventory().add(s)) p.drop(s, false);
    }
    private static void msg(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("msg.heroes." + key, args), true);
    }
    private static boolean pay(ServerPlayer p, double cost) {
        Data.Profile d = data(p);
        if (p.getAbilities().instabuild || d.cls == 2 && session(p).ult > 0) return true;
        if (d.mana < cost) { msg(p, "mana"); return false; }
        d.mana -= cost;
        return true;
    }

    // ───────── 키 입력: 0=R 1=V 2=Z 3=B 4=G ─────────
    public static void key(ServerPlayer p, int key, boolean down, boolean shift) {
        Data.Profile d = data(p);
        Session s = session(p);
        if (p.isSpectator()) return;
        if (d.cls == 0) { if (down) msg(p, "choose"); return; }
        ServerLevel level = p.serverLevel();
        if (d.cls >= 3) { Extra.key(p, d, key, down); return; }
        if (key == 4) {
            if (!down) return;
            if (d.gauge < 100) { msg(p, "gauge", (int) d.gauge); return; }
            if (d.cls == 1) {
                d.gauge = 0;
                RockEntity.quake(level, p, look(p, 40), skill(p, 40));
            } else {
                d.gauge = 0;
                s.ult = 600;
                Fx.sound(level, p, "roar", 1.5f, 0.8f);
                Fx.ring(level, Fx.GOLD, p.position(), 4);
                msg(p, "chaos");
            }
        } else if (d.cls == 1) {
            graviton(p, d, s, key, down, shift);
        } else if (down && key == 2) {
            LivingEntity t = look(p, 40);
            if (t != null && canHit(p, t)) {
                s.out.values().forEach(m -> m.setTarget(t));
                msg(p, "attack", t.getDisplayName());
                Fx.burst(level, Fx.RED, t.position().add(0, t.getBbHeight() + 0.5, 0), 12, 0.2);
            } else {
                s.out.values().forEach(m -> { m.setTarget(null); m.teleportTo(p.getX(), p.getY(), p.getZ()); });
                msg(p, "gather");
            }
            Fx.sound(level, p, "summon", 1f, 1.4f);
        } else if (down && key == 3) {
            if (s.swapCd > 0) { msg(p, "cooldown", s.swapCd / 20 + 1); return; }
            LivingEntity t = look(p, 40);
            if (t == null || !s.out.containsValue(t)) { msg(p, "noswap"); return; }
            Vec3 a = p.position(), b = t.position();
            Fx.burst(level, ParticleTypes.PORTAL, a, 40, 0.5);
            p.teleportTo(b.x, b.y, b.z);
            t.teleportTo(a.x, a.y, a.z);
            Fx.burst(level, ParticleTypes.PORTAL, b, 40, 0.5);
            Fx.sound(level, p, "summon", 1f, 1.8f);
            s.swapCd = 160;
        }
    }

    private static void graviton(ServerPlayer p, Data.Profile d, Session s, int key, boolean down, boolean shift) {
        ServerLevel level = p.serverLevel();
        switch (key) {
            case 0 -> {
                if (!down) { s.swordHold = false; return; }
                if (shift && !s.swords.isEmpty()) { clearSwords(s); s.swordCd = 200; msg(p, "recall"); return; }
                LivingEntity t = look(p, 32);
                if (t != null && canHit(p, t) && !s.swords.isEmpty()) {
                    s.swords.forEach(sw -> sw.target = t);
                    Fx.sound(level, p, "sword", 1f, 1f);
                    msg(p, "attack", t.getDisplayName());
                    return;
                }
                if (!has(p, HeroesMod.SWORD)) { msg(p, "need_sword"); return; }
                if (s.swordCd > 0) { msg(p, "cooldown", s.swordCd / 20 + 1); return; }
                s.swordHold = true;
                addSword(p, s);
            }
            case 1 -> {
                if (!down) { s.held = null; return; }
                LivingEntity t = look(p, 24);
                if (t == null || d.mana < 1 && !p.getAbilities().instabuild) return;
                s.held = t;
                Fx.sound(level, p, "grab", 1f, 1f);
            }
            case 2 -> {
                if (!down) return;
                if (s.board) { stopBoard(p, s); return; }
                if (!has(p, HeroesMod.BOARD)) { msg(p, "need_board"); return; }
                if (d.mana < 4 && !p.getAbilities().instabuild) { msg(p, "mana"); return; }
                s.board = true;
                s.gaveFlight = !p.getAbilities().mayfly;
                p.getAbilities().mayfly = true;
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.setDeltaMovement(p.getDeltaMovement().add(0, 0.5, 0));
                p.hurtMarked = true;
                Fx.sound(level, p, "board", 1f, 1f);
            }
            case 3 -> {
                if (!down) { if (s.pressed != null) { s.pressed = null; s.pressCd = 200; } return; }
                if (s.pressCd > 0) { msg(p, "cooldown", s.pressCd / 20 + 1); return; }
                s.pressed = look(p, 24);
                s.pressTicks = 0;
                if (s.pressed != null) Fx.sound(level, p, "press", 1.2f, 0.8f);
            }
            default -> {}
        }
    }

    private static void addSword(ServerPlayer p, Session s) {
        if (s.swords.size() >= 99 || !pay(p, 1)) { s.swordHold = false; return; }
        SwordEntity sw = new SwordEntity(HeroesMod.SWORD_ENTITY, p.serverLevel());
        sw.owner = p;
        sw.index = s.swords.size();
        sw.setPos(p.getX(), p.getY() + 1.5, p.getZ());
        s.swords.add(sw);
        p.serverLevel().addFreshEntity(sw);
        if (sw.index % 5 == 0) Fx.sound(p.serverLevel(), p, "sword", 0.7f, 0.8f);
        msg(p, "swords", s.swords.size());
    }

    private static void clearSwords(Session s) {
        s.swords.forEach(Entity::discard);
        s.swords.clear();
        s.swordHold = false;
    }

    private static void stopBoard(ServerPlayer p, Session s) {
        if (!s.board) return;
        s.board = false;
        if (s.gaveFlight && !p.isCreative() && !p.isSpectator()) {
            p.getAbilities().mayfly = false;
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100));
        }
        Fx.sound(p.serverLevel(), p, "board", 1f, 0.7f);
    }

    // ───────── GUI 버튼 ─────────
    public static void action(ServerPlayer p, String action, String type, int star) {
        Data.Profile d = data(p);
        Session s = session(p);
        switch (action) {
            case "class" -> {
                if (star < 1 || star > 5) return;
                reset(p);
                d.cls = star;
                d.mana = maxMana(d);
                switch (star) {
                    case 1 -> { give(p, HeroesMod.SWORD); give(p, HeroesMod.BOARD); }
                    case 2 -> give(p, HeroesMod.SCEPTER);
                    case 3 -> { give(p, HeroesMod.TIME_SWORD); give(p, HeroesMod.WATCH); }
                    case 4 -> give(p, HeroesMod.GOD_SWORD);
                    default -> give(p, HeroesMod.GLITCH);
                }
                Fx.sound(p.serverLevel(), p, "summon", 1f, 1f);
            }
            case "stat" -> {
                if (star >= 0 && star < 5 && d.points > 0) { d.points--; d.stats[star]++; }
            }
            case "summon" -> {
                if (d.cls != 2) return;
                if (s.ult <= 0 && s.out.size() >= 5) { msg(p, "limit"); return; }
                d.units.stream().filter(u -> u.type.equals(type) && u.star == star && !s.out.containsKey(u.id))
                        .max(Comparator.comparingInt(u -> u.level)).ifPresent(u -> summon(p, u));
            }
            case "merge" -> {
                if (d.cls != 2) return;
                List<Data.Unit> same = d.units.stream().filter(u -> u.type.equals(type) && u.star == star && !s.out.containsKey(u.id))
                        .sorted(Comparator.comparingInt(u -> u.level)).toList();
                if (same.size() < 5) { msg(p, "need5"); return; }
                Data.Unit keep = same.get(same.size() - 1);
                for (Data.Unit u : same.subList(0, 4)) { d.units.remove(u); keep.level = Math.max(keep.level, u.level); }
                keep.star++;
                Fx.sound(p.serverLevel(), p, "merge", 1f, 1f);
                Fx.ring(p.serverLevel(), Fx.GOLD, p.position(), 2);
            }
            case "absorb" -> {
                if (d.cls != 2) return;
                d.units.stream().filter(u -> u.type.equals(type) && u.star == star && !s.out.containsKey(u.id))
                        .min(Comparator.comparingInt(u -> u.level)).ifPresent(u -> {
                    Entity e = make(p.serverLevel(), u.type);
                    if (e instanceof Mob m) {
                        double hp = m.getAttributes().hasAttribute(Attributes.MAX_HEALTH) ? m.getAttributeBaseValue(Attributes.MAX_HEALTH) : 20;
                        double atk = m.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE) ? m.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) : 2;
                        d.absHp += hp * power(u) / 10;
                        d.absAtk += atk * power(u) / 10;
                        d.units.remove(u);
                        Fx.sound(p.serverLevel(), p, "merge", 1f, 0.6f);
                        Fx.burst(p.serverLevel(), ParticleTypes.SOUL, p.position().add(0, 1, 0), 30, 0.5);
                    }
                });
            }
            case "recall" -> recallAll(s);
            default -> {}
        }
        sync(p);
    }

    private static Entity make(ServerLevel level, String type) {
        return EntityType.byString(type).map(t -> t.create(level)).orElse(null);
    }

    private static void summon(ServerPlayer p, Data.Unit u) {
        ServerLevel level = p.serverLevel();
        if (!(make(level, u.type) instanceof Mob m) || !pay(p, 10)) return;
        Vec3 pos = p.position().add((level.random.nextDouble() - 0.5) * 4, 0.2, (level.random.nextDouble() - 0.5) * 4);
        m.moveTo(pos.x, pos.y, pos.z, p.getYRot(), 0);
        m.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(pos)), MobSpawnType.MOB_SUMMONED, null);
        m.addTag(MINION);
        m.setPersistenceRequired();
        m.setCanPickUpLoot(false);
        AttributeInstance hp = m.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) {
            hp.setBaseValue(Math.min(1024, hp.getBaseValue() * power(u)));
            m.setHealth(m.getMaxHealth());
        }
        m.setCustomName(Component.literal("★" + u.star + " Lv." + u.level + " ").append(m.getType().getDescription()));
        ALIVE_MINIONS.add(m.getUUID());
        session(p).out.put(u.id, m);
        level.addFreshEntity(m);
        Fx.sound(level, m, "summon", 1f, 1f);
        Fx.burst(level, Fx.GOLD, pos.add(0, 1, 0), 30, 0.5);
    }

    private static void removeMinion(Mob m) {
        ALIVE_MINIONS.remove(m.getUUID());
        m.ejectPassengers();
        m.discard();
    }
    private static void recallAll(Session s) {
        s.out.values().forEach(Heroes::removeMinion);
        s.out.clear();
    }
    private static void reset(ServerPlayer p) {
        Session s = session(p);
        recallAll(s);
        clearSwords(s);
        Extra.reset(p);
        s.held = s.pressed = null;
        s.ult = 0;
        stopBoard(p, s);
    }

    /** 소환수에서 유닛 찾기 */
    private static Map.Entry<ServerPlayer, Data.Unit> ownerOf(ServerLevel level, Entity minion) {
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            for (var e : session(p).out.entrySet()) {
                if (e.getValue() != minion) continue;
                for (Data.Unit u : data(p).units) if (u.id == e.getKey()) return Map.entry(p, u);
            }
        }
        return null;
    }

    /** 믹스인에서 호출: 피해량 조정 */
    public static float scaleDamage(LivingEntity victim, net.minecraft.world.damagesource.DamageSource src, float amount) {
        if (!(victim.level() instanceof ServerLevel level)) return amount;
        Entity attacker = src.getEntity();
        if (attacker != null && attacker.getTags().contains(MINION)) {
            var o = ownerOf(level, attacker);
            if (o != null) amount = (float) Math.min(1e9, amount * power(o.getValue()));
        }
        if (victim.getTags().contains(MINION)) {
            var o = ownerOf(level, victim);
            if (o != null && victim instanceof Mob m && make(level, o.getValue().type) instanceof Mob base) {
                double wanted = base.getAttributeBaseValue(Attributes.MAX_HEALTH) * power(o.getValue());
                if (wanted > m.getMaxHealth()) amount /= (float) (wanted / m.getMaxHealth());
            }
        }
        if (victim instanceof ServerPlayer p) {
            Data.Profile d = data(p);
            double wanted = 20 + d.absHp + d.stats[1] * 2;
            if (d.cls == 2 && wanted > 1024) amount /= (float) (wanted / 1024);
        }
        if (attacker instanceof ServerPlayer p) {
            Data.Profile d = data(p);
            double wanted = 1 + d.absAtk + d.stats[0] * 0.5;
            if (d.cls == 2 && wanted > 2048) amount *= (float) (wanted / 2048);
        }
        amount = Extra.onHit(victim, src, amount);
        if (victim instanceof Beast beast) amount = beast.defend(src, amount);
        ServerPlayer hero = attacker instanceof ServerPlayer p ? p
                : attacker != null && attacker.getTags().contains(MINION) && ownerOf(level, attacker) != null ? ownerOf(level, attacker).getKey() : null;
        if (hero != null && victim != hero) {
            Data.Profile d = data(hero);
            d.gauge = Math.min(100, d.gauge + Math.min(amount, victim.getHealth()) * 0.5);
        }
        return amount;
    }

    private static void reward(ServerPlayer p, LivingEntity victim) {
        Data.Profile d = data(p);
        Session s = session(p);
        if (victim.getTags().contains(NO_REWARD)) return;
        d.xp += Math.max(1, victim.getMaxHealth() / 2);
        while (d.xp >= 50 + d.level * 25) {
            d.xp -= 50 + d.level * 25;
            d.level++;
            d.points += 3;
            msg(p, "levelup", d.level);
            Fx.sound(p.serverLevel(), p, "merge", 1f, 1.5f);
            Fx.ring(p.serverLevel(), Fx.GOLD, p.position(), 1.5);
        }
        if (victim instanceof Beast b && b.kind.points > 0) {
            int before = gradeIndex(d);
            d.heroPoints += b.kind.points;
            if (gradeIndex(d) > before) p.displayClientMessage(Component.translatable("msg.heroes.grade", GRADES[gradeIndex(d)]), false);
        }
        boolean excluded = victim instanceof WitherBoss || victim instanceof EnderDragon || victim instanceof Warden
                || victim instanceof Beast b && !b.kind.capturable();
        if (d.cls == 2 && victim instanceof Mob && !excluded && d.units.size() < 1000) {
            Data.Unit u = new Data.Unit();
            u.id = d.nextId++;
            u.type = BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString();
            d.units.add(u);
            msg(p, "captured", victim.getType().getDescription());
        }
    }

    static void modifier(LivingEntity e, Holder<Attribute> attr, String id, double value, AttributeModifier.Operation op) {
        AttributeInstance a = e.getAttribute(attr);
        if (a == null) return;
        AttributeModifier old = a.getModifier(HeroesMod.rl(id));
        if (old != null && old.amount() == value || old == null && value == 0) return;
        a.removeModifier(HeroesMod.rl(id));
        // 영구 수정자: 다시 접속해도 현재 체력이 깎이지 않음
        if (value != 0) a.addPermanentModifier(new AttributeModifier(HeroesMod.rl(id), value, op));
    }

    private static void tick(ServerPlayer p) {
        Data.Profile d = data(p);
        Session s = session(p);
        ServerLevel level = p.serverLevel();
        boolean king = d.cls == 2, creative = p.getAbilities().instabuild;
        if (!p.isAlive()) return;

        var add = AttributeModifier.Operation.ADD_VALUE;
        var mul = AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
        modifier(p, Attributes.ATTACK_DAMAGE, "atk", Math.min(2048, d.stats[0] * 0.5 + (king ? d.absAtk : 0)), add);
        modifier(p, Attributes.MAX_HEALTH, "hp", Math.min(1004, d.stats[1] * 2 + (king ? d.absHp : 0)), add);
        modifier(p, Attributes.MOVEMENT_SPEED, "spd", Math.min(1, d.stats[2] * 0.01), mul);
        modifier(p, Attributes.ATTACK_SPEED, "aspd", Math.min(1, d.stats[2] * 0.01), mul);

        if (s.pressCd > 0) s.pressCd--;
        if (s.swordCd > 0) s.swordCd--;
        if (s.swapCd > 0) s.swapCd--;
        s.swords.removeIf(sw -> !sw.isAlive());
        if (d.cls == 1 && s.swordHold && p.tickCount % 2 == 0) addSword(p, s);

        double drain = 0;
        if (d.cls == 1) {
            if (!s.swords.isEmpty()) drain += 3;
            if (s.held != null) {
                if (!s.held.isAlive() || s.held.level() != level) s.held = null;
                else {
                    drain += 10;
                    double dist = Math.max(3, s.held.getBbWidth() + 3);
                    Vec3 goal = p.getEyePosition().add(p.getLookAngle().scale(dist)).subtract(0, s.held.getBbHeight() / 2, 0);
                    Vec3 v = goal.subtract(s.held.position()).scale(0.4);
                    if (v.length() > 1.5) v = v.normalize().scale(1.5);
                    s.held.setDeltaMovement(v);
                    s.held.hurtMarked = true;
                    s.held.fallDistance = 0;
                    if (p.tickCount % 3 == 0) Fx.burst(level, Fx.PURPLE, s.held.position().add(0, s.held.getBbHeight() / 2, 0), 4, 0.4);
                }
            }
            if (s.board) {
                drain += 4;
                if (!p.getAbilities().flying && !p.onGround()) { p.getAbilities().flying = true; p.onUpdateAbilities(); }
                p.fallDistance = 0;
                if (p.tickCount % 2 == 0) Fx.burst(level, Fx.PURPLE, p.position().subtract(0, 0.3, 0), 3, 0.3);
            }
            if (s.pressed != null) {
                LivingEntity t = s.pressed;
                if (!t.isAlive() || ++s.pressTicks > 80) { s.pressed = null; s.pressCd = 200; }
                else {
                    t.setDeltaMovement(0, -1.2, 0);
                    t.hurtMarked = true;
                    t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 4));
                    if (s.pressTicks % 10 == 1) t.hurt(p.damageSources().indirectMagic(p, p), skill(p, 4));
                    Fx.ring(level, Fx.PURPLE, t.position().add(0, t.getBbHeight() + 0.5 - (s.pressTicks % 10) * 0.1, 0), t.getBbWidth() + 0.3);
                }
            }
            // 패시브: 발사체 정지
            for (Projectile pr : level.getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(3),
                    e -> e.getOwner() != p && e.getDeltaMovement().lengthSqr() > 0.05)) {
                pr.setDeltaMovement(Vec3.ZERO);
                pr.hurtMarked = true;
                Fx.burst(level, Fx.PURPLE, pr.position(), 10, 0.2);
                Fx.sound(level, p, "press", 0.5f, 2f);
                if (!(pr instanceof net.minecraft.world.entity.projectile.AbstractArrow)) pr.discard();
            }
        }

        if (king) {
            for (var it = s.out.entrySet().iterator(); it.hasNext(); ) {
                Mob m = it.next().getValue();
                if (!m.isAlive() || m.level() != level) { removeMinion(m); it.remove(); continue; }
                m.clearFire();
                LivingEntity t = m.getTarget();
                if (t != null && (!t.isAlive() || t == p || t.getTags().contains(MINION))) { m.setTarget(null); t = null; }
                if (t == null && p.tickCount % 10 == 0) {
                    t = level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(14),
                                    e -> e instanceof Enemy && e.isAlive() && !e.getTags().contains(MINION)).stream()
                            .min(Comparator.comparingDouble(e -> m.distanceToSqr(e))).orElse(null);
                    if (t != null) m.setTarget(t);
                }
                if (m instanceof Creeper c) c.setSwellDir(-1);
                if (t != null && (!(m instanceof Enemy) || m instanceof Creeper)) {
                    m.getNavigation().moveTo(t, 1.3);
                    if (m.distanceTo(t) < 2.5 && p.tickCount % 20 == 0) t.hurt(m.damageSources().mobAttack(m), 3);
                }
                if (t == null && m.distanceTo(p) > 5 && p.tickCount % 10 == 0) m.getNavigation().moveTo(p, 1.3);
                if (m.distanceTo(p) > 24) m.teleportTo(p.getX(), p.getY(), p.getZ());
            }
            if (s.ult > 0) {
                if (--s.ult == 0) {
                    List<Integer> ids = new ArrayList<>(s.out.keySet());
                    for (int i = 5; i < ids.size(); i++) removeMinion(s.out.remove(ids.get(i)));
                }
            } else drain += 0.5 * s.out.size();
        }

        drain += Extra.tick(p, d);

        double max = maxMana(d);
        if (!creative && drain > 0) d.mana = Math.max(0, d.mana - drain / 20);
        else d.mana = Math.min(max, d.mana + (5 + d.stats[3] * 0.2) / 20);
        if (!creative && drain > 0 && d.mana <= 0) {
            clearSwords(s);
            Extra.stopHolding(p);
            s.held = null;
            stopBoard(p, s);
            recallAll(s);
            msg(p, "mana");
        }
        if (p.tickCount % 4 == 0) sync(p);
    }

    public static void sync(ServerPlayer p) {
        Data.Profile d = data(p);
        Session s = session(p);
        CompoundTag t = new CompoundTag();
        t.putInt("cls", d.cls); t.putInt("level", d.level); t.putInt("points", d.points);
        t.putInt("xp", (int) d.xp); t.putInt("need", 50 + d.level * 25);
        t.putString("grade", GRADES[gradeIndex(d)]);
        t.putInt("hero", (int) d.heroPoints);
        t.putInt("next", gradeIndex(d) < GRADES.length - 1 ? (int) grade(d, gradeIndex(d) + 1) : -1);
        t.putInt("mana", (int) d.mana); t.putInt("maxMana", (int) maxMana(d)); t.putInt("gauge", (int) d.gauge);
        t.putBoolean("board", s.board); t.putInt("ult", s.ult / 20); t.putInt("out", s.out.size());
        t.putIntArray("stats", d.stats.clone());
        Map<String, int[]> groups = new TreeMap<>(); // 수, 최고레벨, 소환중
        for (Data.Unit u : d.units) {
            int[] g = groups.computeIfAbsent(u.type + "|" + u.star, k -> new int[3]);
            g[0]++;
            g[1] = Math.max(g[1], u.level);
            if (s.out.containsKey(u.id)) g[2]++;
        }
        ListTag list = new ListTag();
        groups.forEach((k, g) -> {
            CompoundTag c = new CompoundTag();
            String[] a = k.split("\\|");
            c.putString("type", a[0]); c.putInt("star", Integer.parseInt(a[1]));
            c.putInt("count", g[0]); c.putInt("level", g[1]); c.putInt("out", g[2]);
            list.add(c);
        });
        t.put("units", list);
        Extra.sync(p, t);
        ServerPlayNetworking.send(p, new Net.Sync(t));
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(Heroes::tick));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            server.execute(() -> {
                handler.player.awardRecipes(server.getRecipeManager().getRecipes().stream()
                        .filter(r -> r.id().getNamespace().equals(HeroesMod.ID)).toList());
                sync(handler.player);
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            reset(handler.player);
            SESSIONS.remove(handler.player.getUUID());
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            server.getPlayerList().getPlayers().forEach(Heroes::reset);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { SESSIONS.clear(); ALIVE_MINIONS.clear(); });
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity.getTags().contains(MINION) && !ALIVE_MINIONS.contains(entity.getUUID()))
                level.getServer().execute(entity::discard);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldP, newP, alive) -> {
            Session s = session(newP);
            s.board = false;
            recallAll(s);
            clearSwords(s);
            s.held = s.pressed = null;
            Extra.reset(newP);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, src, amount) -> {
            if (e instanceof ServerPlayer p) {
                if (isGraviton(p) && src.getDirectEntity() instanceof Projectile) return false;
                if (src.getEntity() != null && src.getEntity().getTags().contains(MINION)) return false;
            }
            return true;
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register((e, src, amount) -> {
            if (!e.getTags().contains(MINION)) return true;
            if (e.level() instanceof ServerLevel level) {
                var o = ownerOf(level, e);
                if (o != null) { // 죽은 소환수는 영구히 사라짐
                    session(o.getKey()).out.remove(o.getValue().id);
                    data(o.getKey()).units.remove(o.getValue());
                    msg(o.getKey(), "lost", e.getDisplayName());
                }
                Fx.burst(level, ParticleTypes.POOF, e.position(), 20, 0.4);
            }
            removeMinion((Mob) e);
            return false;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((e, src) -> {
            if (!(e.level() instanceof ServerLevel level)) return;
            Entity attacker = src.getEntity();
            if (attacker instanceof ServerPlayer p) reward(p, e);
            else if (attacker != null && attacker.getTags().contains(MINION)) {
                var o = ownerOf(level, attacker);
                if (o == null) return;
                Data.Unit u = o.getValue();
                if (!e.getTags().contains(NO_REWARD) && ++u.kills >= u.level) {
                    u.kills = 0;
                    u.level++;
                    Fx.burst(level, Fx.GOLD, attacker.position().add(0, 2, 0), 20, 0.3);
                    attacker.setCustomName(Component.literal("★" + u.star + " Lv." + u.level + " ").append(attacker.getType().getDescription()));
                }
                reward(o.getKey(), e);
            }
        });
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayer p && isGraviton(p) && !p.onGround() && entity instanceof LivingEntity t) {
                Session s = session(p);
                long now = world.getGameTime();
                if (now >= s.airCd.getOrDefault(t.getUUID(), 0L)) {
                    s.airCd.put(t.getUUID(), now + 120);
                    t.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 60, 0));
                    Fx.burst(p.serverLevel(), Fx.PURPLE, t.position(), 20, 0.4);
                    Fx.sound(p.serverLevel(), t, "grab", 1f, 1.4f);
                }
            }
            return InteractionResult.PASS;
        });
        CommandRegistrationCallback.EVENT.register((disp, access, env) -> disp.register(Commands.literal("hr")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("level").then(Commands.argument("n", IntegerArgumentType.integer(1, 10000)).executes(c -> {
                    Data.Profile d = data(c.getSource().getPlayerOrException());
                    int n = IntegerArgumentType.getInteger(c, "n");
                    d.points += Math.max(0, n - d.level) * 3;
                    d.level = Math.max(n, d.level);
                    return 1;
                })))
                .then(Commands.literal("grade").then(Commands.argument("points", IntegerArgumentType.integer(0)).executes(c -> {
                    data(c.getSource().getPlayerOrException()).heroPoints = IntegerArgumentType.getInteger(c, "points");
                    return 1;
                })))
                .then(Commands.literal("charge").executes(c -> {
                    Data.Profile d = data(c.getSource().getPlayerOrException());
                    d.gauge = 100;
                    d.mana = maxMana(d);
                    return 1;
                }))
                .then(Commands.literal("army").then(Commands.argument("count", IntegerArgumentType.integer(1, 100)).executes(c -> {
                    Data.Profile d = data(c.getSource().getPlayerOrException());
                    for (int i = 0; i < IntegerArgumentType.getInteger(c, "count") && d.units.size() < 1000; i++) {
                        Data.Unit u = new Data.Unit();
                        u.id = d.nextId++;
                        u.type = "minecraft:zombie";
                        d.units.add(u);
                    }
                    return 1;
                })))));
    }
}
