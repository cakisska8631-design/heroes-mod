package kr.heroes;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** 툴팁의 큰 이름 + 설명 줄 */
public record BigTitle(Component text) implements TooltipComponent {
    public static void lines(Item item, List<Component> out) {
        String key = "tooltip.heroes." + BuiltInRegistries.ITEM.getKey(item).getPath() + ".";
        for (int i = 1; i <= 4; i++) out.add(Component.translatable(key + i));
    }
    public static BigTitle of(ItemStack stack) { return new BigTitle(stack.getHoverName()); }
}
