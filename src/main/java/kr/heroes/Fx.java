package kr.heroes;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class Fx {
    public static final DustParticleOptions PURPLE = new DustParticleOptions(new Vector3f(0.55f, 0.2f, 0.95f), 1.4f);
    public static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1f, 0.8f, 0.15f), 1.4f);
    public static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(1f, 0.1f, 0.1f), 1.6f);

    public static void sound(ServerLevel level, Entity at, String name, float volume, float pitch) {
        level.playSound(null, at.getX(), at.getY(), at.getZ(), HeroesMod.SOUNDS.get(name), SoundSource.PLAYERS, volume, pitch);
    }
    public static void burst(ServerLevel level, ParticleOptions p, Vec3 pos, int count, double spread) {
        level.sendParticles(p, pos.x, pos.y, pos.z, count, spread, spread, spread, 0.05);
    }
    public static void ring(ServerLevel level, ParticleOptions p, Vec3 c, double r) {
        for (int i = 0; i < 32; i++) {
            double a = i * Math.PI / 16;
            level.sendParticles(p, c.x + Math.cos(a) * r, c.y + 0.15, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }
    public static void line(ServerLevel level, ParticleOptions p, Vec3 from, Vec3 to) {
        int n = (int) Math.max(2, from.distanceTo(to) * 3);
        for (int i = 0; i <= n; i++) {
            Vec3 v = from.lerp(to, i / (double) n);
            level.sendParticles(p, v.x, v.y, v.z, 1, 0, 0, 0, 0);
        }
    }
}
