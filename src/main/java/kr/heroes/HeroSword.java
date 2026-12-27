package kr.heroes;

import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.*;

import java.util.List;
import java.util.Optional;

public class HeroSword extends SwordItem {
    public HeroSword(Properties p) { super(Tiers.NETHERITE, p); }
    @Override
    public void appendHoverText(ItemStack s, TooltipContext c, List<Component> out, TooltipFlag f) { BigTitle.lines(this, out); }
    @Override
    public Optional<TooltipComponent> getTooltipImage(ItemStack s) { return Optional.of(BigTitle.of(s)); }
}
