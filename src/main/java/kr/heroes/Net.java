package kr.heroes;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public class Net {
    public record Key(int key, boolean down, boolean shift) implements CustomPacketPayload {
        public static final Type<Key> TYPE = new Type<>(HeroesMod.rl("key"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Key> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Key::key, ByteBufCodecs.BOOL, Key::down, ByteBufCodecs.BOOL, Key::shift, Key::new);
        @Override public Type<Key> type() { return TYPE; }
    }
    public record Action(String action, String type, int star) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(HeroesMod.rl("action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Action::action, ByteBufCodecs.STRING_UTF8, Action::type, ByteBufCodecs.VAR_INT, Action::star, Action::new);
        @Override public Type<Action> type() { return TYPE; }
    }
    public record Sync(CompoundTag tag) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(HeroesMod.rl("sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.composite(
                ByteBufCodecs.TRUSTED_COMPOUND_TAG, Sync::tag, Sync::new);
        @Override public Type<Sync> type() { return TYPE; }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(Key.TYPE, Key.CODEC);
        PayloadTypeRegistry.playC2S().register(Action.TYPE, Action.CODEC);
        PayloadTypeRegistry.playS2C().register(Sync.TYPE, Sync.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Key.TYPE, (p, ctx) -> Heroes.key(ctx.player(), p.key(), p.down(), p.shift()));
        ServerPlayNetworking.registerGlobalReceiver(Action.TYPE, (p, ctx) -> Heroes.action(ctx.player(), p.action(), p.type(), p.star()));
    }
}
package kr.heroes;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public class Net {
    public record Key(int key, boolean down, boolean shift) implements CustomPacketPayload {
        public static final Type<Key> TYPE = new Type<>(HeroesMod.rl("key"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Key> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Key::key, ByteBufCodecs.BOOL, Key::down, ByteBufCodecs.BOOL, Key::shift, Key::new);
        @Override public Type<Key> type() { return TYPE; }
    }
    public record Action(String action, String mob, int star) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(HeroesMod.rl("action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Action::action, ByteBufCodecs.STRING_UTF8, Action::mob, ByteBufCodecs.VAR_INT, Action::star, Action::new);
        @Override public Type<Action> type() { return TYPE; }
    }
    public record Sync(CompoundTag tag) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(HeroesMod.rl("sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.composite(
                ByteBufCodecs.TRUSTED_COMPOUND_TAG, Sync::tag, Sync::new);
        @Override public Type<Sync> type() { return TYPE; }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(Key.TYPE, Key.CODEC);
        PayloadTypeRegistry.playC2S().register(Action.TYPE, Action.CODEC);
        PayloadTypeRegistry.playS2C().register(Sync.TYPE, Sync.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Key.TYPE, (p, ctx) -> Heroes.key(ctx.player(), p.key(), p.down(), p.shift()));
        ServerPlayNetworking.registerGlobalReceiver(Action.TYPE, (p, ctx) -> Heroes.action(ctx.player(), p.action(), p.mob(), p.star()));
    }
}
