package kr.heroes;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

/** 월드에 저장되는 히어로 데이터 (껐다 켜도 유지) */
public class Data extends SavedData {
    public static class Unit {
        public int id, star, level = 1, kills;
        public String type;
    }
    public static class Profile {
        public int cls, level = 1, points, nextId = 1;
        public double xp, heroPoints, mana = 100, gauge, absHp, absAtk;
        public final int[] stats = new int[5];
        public final List<Unit> units = new ArrayList<>();
    }
    private final Map<UUID, Profile> profiles = new HashMap<>();

    public static Profile get(MinecraftServer server, UUID id) {
        Data d = server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Data::new, Data::load, null), "heroes_data");
        d.setDirty();
        return d.profiles.computeIfAbsent(id, k -> new Profile());
    }

    private static Data load(CompoundTag tag, HolderLookup.Provider reg) {
        Data d = new Data();
        for (String key : tag.getAllKeys()) {
            if (!key.startsWith("p_")) continue;
            CompoundTag c = tag.getCompound(key);
            Profile p = new Profile();
            p.cls = c.getInt("cls"); p.level = Math.max(1, c.getInt("level")); p.points = c.getInt("points");
            p.nextId = Math.max(1, c.getInt("next")); p.xp = c.getDouble("xp"); p.heroPoints = c.getDouble("hero");
            p.mana = c.getDouble("mana"); p.gauge = c.getDouble("gauge"); p.absHp = c.getDouble("absHp"); p.absAtk = c.getDouble("absAtk");
            int[] st = c.getIntArray("stats");
            System.arraycopy(st, 0, p.stats, 0, Math.min(st.length, 5));
            for (Tag t : c.getList("units", Tag.TAG_COMPOUND)) {
                CompoundTag u = (CompoundTag) t;
                Unit unit = new Unit();
                unit.id = u.getInt("id"); unit.type = u.getString("type"); unit.star = u.getInt("star");
                unit.level = u.getInt("level"); unit.kills = u.getInt("kills");
                p.units.add(unit);
            }
            d.profiles.put(UUID.fromString(key.substring(2)), p);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        profiles.forEach((id, p) -> {
            CompoundTag c = new CompoundTag();
            c.putInt("cls", p.cls); c.putInt("level", p.level); c.putInt("points", p.points); c.putInt("next", p.nextId);
            c.putDouble("xp", p.xp); c.putDouble("hero", p.heroPoints); c.putDouble("mana", p.mana); c.putDouble("gauge", p.gauge);
            c.putDouble("absHp", p.absHp); c.putDouble("absAtk", p.absAtk);
            c.putIntArray("stats", p.stats.clone());
            ListTag list = new ListTag();
            for (Unit u : p.units) {
                CompoundTag t = new CompoundTag();
                t.putInt("id", u.id); t.putString("type", u.type); t.putInt("star", u.star);
                t.putInt("level", u.level); t.putInt("kills", u.kills);
                list.add(t);
            }
            c.put("units", list);
            tag.put("p_" + id, c);
        });
        return tag;
    }
}
