package com.potan.koreandelight.item;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.material.Fluid;

import java.util.function.Supplier;

public class FluidBottleItem extends Item {
    private final Supplier<? extends Fluid> fluid;
    private final boolean drinkable;

    public FluidBottleItem(Supplier<? extends Fluid> fluid) {
        this(fluid, new Properties().craftRemainder(Items.GLASS_BOTTLE).stacksTo(16), false);
    }

    public FluidBottleItem(Supplier<? extends Fluid> fluid, Properties properties, boolean drinkable) {
        super(properties);
        this.fluid = fluid;
        this.drinkable = drinkable;
    }

    public Fluid getFluid() {
        return fluid.get();
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return drinkable ? UseAnim.DRINK : super.getUseAnimation(stack);
    }

    @Override
    public SoundEvent getDrinkingSound() {
        return drinkable ? SoundEvents.GENERIC_DRINK : super.getDrinkingSound();
    }

    @Override
    public SoundEvent getEatingSound() {
        return drinkable ? SoundEvents.GENERIC_DRINK : super.getEatingSound();
    }
}
