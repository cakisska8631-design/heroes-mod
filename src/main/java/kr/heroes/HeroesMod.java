package kr.heroes;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.*;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.*;

public class HeroesMod implements ModInitializer {
    public static final String ID = "heroes";
    public static final Map<Kind, EntityType<Beast>> BEASTS = new EnumMap<>(Kind.class);
    public static final Map<String, SoundEvent> SOUNDS = new HashMap<>();
    public static final List<Item> GEAR = new ArrayList<>();
    public static final List<Item> EGGS = new ArrayList<>();
    public static Item SWORD, BOARD, SCEPTER, TIME_SWORD, WATCH, GOD_SWORD, GLITCH;
    public static EntityType<SwordEntity> SWORD_ENTITY;
    public static EntityType<RockEntity> ROCK_ENTITY;

    public static ResourceLocation rl(String path) { return ResourceLocation.fromNamespaceAndPath(ID, path); }

    private static Item item(String id, Item item) { return Registry.register(BuiltInRegistries.ITEM, rl(id), item); }

    @Override
    public void onInitialize() {
        for (String s : new String[]{"sword", "grab", "press", "board", "quake", "summon", "merge", "roar", "time", "slash", "glitch"}) {
            SOUNDS.put(s, Registry.register(BuiltInRegistries.SOUND_EVENT, rl(s), SoundEvent.createVariableRangeEvent(rl(s))));
        }
        SWORD = item("flying_sword", new HeroSword(new Item.Properties().attributes(SwordItem.createAttributes(Tiers.NETHERITE, 3, -2.4f))));
        BOARD = item("hover_board", new HeroItem(new Item.Properties().stacksTo(1)));
        SCEPTER = item("king_scepter", new HeroSword(new Item.Properties().attributes(SwordItem.createAttributes(Tiers.IRON, 2, -2.6f))));
        TIME_SWORD = item("time_sword", new HeroSword(new Item.Properties().attributes(SwordItem.createAttributes(Tiers.NETHERITE, 3, -2.4f))));
        WATCH = item("chrono_watch", new HeroItem(new Item.Properties().stacksTo(1)));
        GOD_SWORD = item("god_sword", new HeroSword(new Item.Properties().attributes(SwordItem.createAttributes(Tiers.NETHERITE, 6, -2.2f))));
        GLITCH = item("glitch_blade", new HeroSword(new Item.Properties().attributes(SwordItem.createAttributes(Tiers.NETHERITE, 4, -2.4f))));
        GEAR.add(SWORD); GEAR.add(BOARD); GEAR.add(SCEPTER);
        GEAR.add(TIME_SWORD); GEAR.add(WATCH); GEAR.add(GOD_SWORD); GEAR.add(GLITCH);

        SWORD_ENTITY = Registry.register(BuiltInRegistries.ENTITY_TYPE, rl("sword"),
                EntityType.Builder.<SwordEntity>of(SwordEntity::new, MobCategory.MISC).sized(0.5f, 0.5f)
                        .clientTrackingRange(8).updateInterval(1).noSave().build("heroes:sword"));
        ROCK_ENTITY = Registry.register(BuiltInRegistries.ENTITY_TYPE, rl("rock"),
                EntityType.Builder.<RockEntity>of(RockEntity::new, MobCategory.MISC).sized(1f, 1f)
                        .clientTrackingRange(10).updateInterval(1).noSave().build("heroes:rock"));

        for (Kind k : Kind.values()) {
            EntityType<Beast> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, rl(k.id),
                    EntityType.Builder.<Beast>of(Beast::new, MobCategory.MONSTER).sized(k.width, k.height)
                            .clientTrackingRange(10).build("heroes:" + k.id));
            BEASTS.put(k, type);
            FabricDefaultAttributeRegistry.register(type, Monster.createMonsterAttributes()
                    .add(Attributes.MAX_HEALTH, k.hp).add(Attributes.ATTACK_DAMAGE, k.atk)
                    .add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.FOLLOW_RANGE, 40)
                    .add(Attributes.KNOCKBACK_RESISTANCE, k.boss() ? 0.9 : 0.0));
            if (k != Kind.EYELET && k != Kind.CLONE) EGGS.add(item(k.id + "_egg", new SummonItem(k, new Item.Properties())));
        }
        natural(Kind.BITER, 12, 2, 3);
        natural(Kind.ANGLER, 8, 1, 2);
        natural(Kind.TOAD, 4, 1, 1);
        natural(Kind.MIRROR, 1, 1, 1);

        tab("gear", SWORD, GEAR);
        tab("mobs", EGGS.get(0), EGGS);
        Net.register();
        Heroes.register();
        Extra.register();
    }

    private static void natural(Kind k, int weight, int min, int max) {
        EntityType<Beast> type = BEASTS.get(k);
        SpawnPlacements.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Monster::checkMonsterSpawnRules);
        BiomeModifications.addSpawn(BiomeSelectors.foundInOverworld(), MobCategory.MONSTER, type, weight, min, max);
    }

    private static void tab(String id, Item icon, List<Item> items) {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, rl(id), FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.heroes." + id))
                .icon(() -> new ItemStack(icon))
                .displayItems((params, out) -> items.forEach(out::accept))
                .build());
    }
}
