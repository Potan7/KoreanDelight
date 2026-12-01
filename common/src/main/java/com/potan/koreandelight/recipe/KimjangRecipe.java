package com.potan.koreandelight.recipe;

import com.potan.koreandelight.item.KimchiData;
import com.potan.koreandelight.item.ModDataComponents;
import com.potan.koreandelight.item.ModFoodItems;
import com.potan.koreandelight.item.VegetableKimchiItem;
import com.potan.koreandelight.mobeffect.ModEffects;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 김장 대야(Kimjang Basin) 레시피입니다.
 * 데이터팩(data/&lt;namespace&gt;/recipe/kimjang/*.json)에서 불러옵니다.
 */
public class KimjangRecipe implements Recipe<KimjangInput> {
    public record IngredientSlot(Ingredient ingredient, int count) {
    }

    public record TieredIngredientSlot(Ingredient ingredient, int count, int maxTiers, int secondsPerTier) {
    }

    private final IngredientSlot base;
    private final IngredientSlot greenOnion;
    private final IngredientSlot sugar;
    private final IngredientSlot fishSauce;
    private final TieredIngredientSlot pepper;
    private final TieredIngredientSlot garlic;
    private final int maxBatches;
    private final int mixes;
    private final ItemStack result;
    private final boolean dynamicVegetableKimchi;
    private final boolean applySpicyData;

    public KimjangRecipe(
            IngredientSlot base,
            IngredientSlot greenOnion,
            IngredientSlot sugar,
            IngredientSlot fishSauce,
            TieredIngredientSlot pepper,
            TieredIngredientSlot garlic,
            int maxBatches,
            int mixes,
            ItemStack result,
            boolean dynamicVegetableKimchi,
            boolean applySpicyData
    ) {
        this.base = base;
        this.greenOnion = greenOnion;
        this.sugar = sugar;
        this.fishSauce = fishSauce;
        this.pepper = pepper;
        this.garlic = garlic;
        this.maxBatches = maxBatches;
        this.mixes = mixes;
        this.result = result;
        this.dynamicVegetableKimchi = dynamicVegetableKimchi;
        this.applySpicyData = applySpicyData;
    }

    public static boolean isKimchiOutput(ItemStack stack) {
        return stack.is(ModFoodItems.KIMCHI.get())
                || stack.is(ModFoodItems.AGED_KIMCHI.get())
                || stack.is(ModFoodItems.VEGETABLE_KIMCHI.get());
    }

    public boolean matchesBase(ItemStack stack) {
        return !stack.isEmpty()
                && base.ingredient().test(stack)
                && (!dynamicVegetableKimchi || !isKimchiOutput(stack));
    }

    @Override
    public boolean matches(KimjangInput input, Level level) {
        return !input.isEmpty() && matchesBase(input.getItem(0));
    }

    @Override
    public ItemStack assemble(KimjangInput input, HolderLookup.Provider access) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider access) {
        return result.copy();
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        list.add(base.ingredient());
        list.add(greenOnion.ingredient());
        list.add(sugar.ingredient());
        list.add(fishSauce.ingredient());
        list.add(pepper.ingredient());
        list.add(garlic.ingredient());
        return list;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.KIMJANG_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.KIMJANG_RECIPE_TYPE.get();
    }

    public ItemStack assembleResult(ItemStack baseStack, int batches, int spicyLevel, int durationSeconds) {
        int outputCount = batches * result.getCount();
        if (dynamicVegetableKimchi) {
            return VegetableKimchiItem.create(baseStack.getItem(), outputCount, spicyLevel, durationSeconds, false);
        }
        ItemStack out = result.copyWithCount(outputCount);
        if (applySpicyData) {
            FoodProperties food = out.get(DataComponents.FOOD);
            if (food != null) {
                out.set(DataComponents.FOOD, new FoodProperties(
                        food.nutrition(),
                        food.saturation(),
                        food.canAlwaysEat(),
                        food.eatSeconds(),
                        food.usingConvertsTo(),
                        List.of(new FoodProperties.PossibleEffect(
                                () -> new MobEffectInstance(
                                        ModEffects.SPICY_HOLDER,
                                        durationSeconds * 20,
                                        Math.max(0, spicyLevel - 1)
                                ),
                                1.0F
                        ))
                ));
            }
            out.set(ModDataComponents.KIMCHI_DATA.get(), new KimchiData(
                    BuiltInRegistries.ITEM.getKey(baseStack.getItem()),
                    false,
                    spicyLevel,
                    durationSeconds
            ));
        }
        return out;
    }

    public IngredientSlot getBase() {
        return base;
    }

    public IngredientSlot getGreenOnion() {
        return greenOnion;
    }

    public IngredientSlot getSugar() {
        return sugar;
    }

    public IngredientSlot getFishSauce() {
        return fishSauce;
    }

    public TieredIngredientSlot getPepper() {
        return pepper;
    }

    public TieredIngredientSlot getGarlic() {
        return garlic;
    }

    public int getMaxBatches() {
        return maxBatches;
    }

    public int getMixes() {
        return mixes;
    }

    public ItemStack getResult() {
        return result.copy();
    }

    public boolean isDynamicVegetableKimchi() {
        return dynamicVegetableKimchi;
    }

    public boolean isApplySpicyData() {
        return applySpicyData;
    }
}
