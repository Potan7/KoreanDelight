package com.potan.koreandelight.item;

import com.potan.koreandelight.block.blockentity.KimjangBasinBlockEntity;
import com.potan.koreandelight.mobeffect.ModEffects;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;

/**
 * Generic kimchi item representing any #c:foods/vegetable or #c:foods/fruit item processed in the Kimjang Basin or aged in an Onggi.
 */
public class VegetableKimchiItem extends Item {
    public VegetableKimchiItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        KimchiData data = stack.get(ModDataComponents.KIMCHI_DATA.get());
        if (data == null) {
            return Component.translatable("item.koreandelight.vegetable_kimchi");
        }
        Item base = data.resolveBaseItem();
        Component baseName = base.getName(new ItemStack(base));
        return Component.translatable(
                data.aged() ? "item.koreandelight.vegetable_kimchi.aged" : "item.koreandelight.vegetable_kimchi.named",
                baseName
        );
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity livingEntity) {
        KimchiData data = stack.get(ModDataComponents.KIMCHI_DATA.get());
        ItemStack result = super.finishUsingItem(stack, level, livingEntity);
        if (data != null) {
            Item baseItem = data.resolveBaseItem();
            if (hasCustomFinishBehavior(baseItem)) {
                ItemStack dummyBase = new ItemStack(baseItem);
                // Prevent super.finishUsingItem inside baseItem from double-applying FoodProperties.
                dummyBase.remove(DataComponents.FOOD);
                baseItem.finishUsingItem(dummyBase, level, livingEntity);
                if (livingEntity instanceof Player player && player.getCooldowns().isOnCooldown(baseItem)) {
                    player.getCooldowns().addCooldown(this, 20);
                }
            }
        }
        return result;
    }

    private boolean hasCustomFinishBehavior(Item baseItem) {
        if (baseItem == this) {
            return false;
        }
        Class<?> itemClass = baseItem.getClass();
        return itemClass != Item.class
                && itemClass != BlockItem.class
                && itemClass != ItemNameBlockItem.class;
    }

    public static ItemStack create(Item baseItem, int count, int spicyLevel, int spicyDurationSeconds, boolean aged) {
        ItemStack stack = new ItemStack(ModFoodItems.VEGETABLE_KIMCHI.get(), count);
        stack.set(ModDataComponents.KIMCHI_DATA.get(),
                new KimchiData(BuiltInRegistries.ITEM.getKey(baseItem), aged, spicyLevel, spicyDurationSeconds));
        stack.set(DataComponents.FOOD, buildFoodProperties(baseItem, spicyLevel, spicyDurationSeconds, aged));
        Rarity baseRarity = baseItem.components().get(DataComponents.RARITY);
        if (baseRarity != null && baseRarity != Rarity.COMMON) {
            stack.set(DataComponents.RARITY, baseRarity);
        }
        if (Boolean.TRUE.equals(baseItem.components().get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE))) {
            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        return stack;
    }

    public static ItemStack toAged(ItemStack freshStack) {
        KimchiData data = freshStack.get(ModDataComponents.KIMCHI_DATA.get());
        if (data == null) {
            return create(Items.CARROT, freshStack.getCount(), 1, 30, true);
        }
        return create(data.resolveBaseItem(), freshStack.getCount(), data.spicyLevel(), data.spicyDurationSeconds(), true);
    }

    public static boolean isAged(ItemStack stack) {
        KimchiData data = stack.get(ModDataComponents.KIMCHI_DATA.get());
        return data != null && data.aged();
    }

    public static FoodProperties buildFoodProperties(Item baseItem, int spicyLevel, int spicyDurationSeconds, boolean aged) {
        FoodProperties baseFood = baseItem.components().get(DataComponents.FOOD);
        int baseNutrition = baseFood != null ? baseFood.nutrition() : 2;
        float baseModifier = (baseFood != null && baseNutrition > 0)
                ? baseFood.saturation() / (2.0F * baseNutrition)
                : 0.3F;

        int nutrition;
        float satMod;
        int durationTicks;
        int amplifier;
        if (aged) {
            nutrition = Math.min(20, baseNutrition + 6);
            satMod = Mth.clamp(baseModifier + 0.5F, 0.7F, 1.2F);
            durationTicks = Mth.clamp(spicyDurationSeconds * 20 * 2, 2400, 3000);
            amplifier = Mth.clamp(spicyLevel, 0, KimjangBasinBlockEntity.MAX_SPICY_LEVEL - 1);
        } else {
            nutrition = Math.min(20, baseNutrition + 4);
            satMod = Mth.clamp(baseModifier + 0.3F, 0.5F, 1.0F);
            durationTicks = Math.max(20, spicyDurationSeconds * 20);
            amplifier = Mth.clamp(spicyLevel - 1, 0, KimjangBasinBlockEntity.MAX_SPICY_LEVEL - 1);
        }

        FoodProperties.Builder builder = new FoodProperties.Builder()
                .nutrition(nutrition)
                .saturationModifier(satMod);

        if (baseFood != null) {
            if (baseFood.canAlwaysEat()) {
                builder.alwaysEdible();
            }
            if (baseFood.eatSeconds() < 1.6F) {
                builder.fast();
            }
            for (FoodProperties.PossibleEffect effect : baseFood.effects()) {
                builder.effect(effect::effect, effect.probability());
            }
        }

        builder.effect(() -> new MobEffectInstance(ModEffects.SPICY_HOLDER, durationTicks, amplifier), 1.0F);
        return builder.build();
    }
}
