package com.potan.koreandelight.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

/**
 * 절구(Mortar) 가공 레시피입니다.
 * 데이터팩(data/&lt;namespace&gt;/recipe/mortar/*.json)에서 불러옵니다.
 */
public class MortarRecipe implements Recipe<SingleRecipeInput> {
    private final Ingredient ingredient;
    private final int inputCount;
    private final int maxInput;
    private final int strikes;
    private final ItemStack result;

    public MortarRecipe(Ingredient ingredient, int inputCount, int maxInput, int strikes, ItemStack result) {
        this.ingredient = ingredient;
        this.inputCount = inputCount;
        this.maxInput = maxInput;
        this.strikes = strikes;
        this.result = result;
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return !input.item().isEmpty() && ingredient.test(input.item());
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider access) {
        return assembleForStack(input.item());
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
        return NonNullList.of(Ingredient.EMPTY, ingredient);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.MORTAR_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.MORTAR_RECIPE_TYPE.get();
    }

    public Ingredient getIngredient() {
        return ingredient;
    }

    public int getInputCount() {
        return inputCount;
    }

    public int getMaxInput() {
        return maxInput;
    }

    public int getStrikes() {
        return strikes;
    }

    public ItemStack getResult() {
        return result.copy();
    }

    public int maxInsertable(ItemStack stack) {
        int cap = Math.min(maxInput, stack.getMaxStackSize());
        int maxBatchesByOutput = Math.max(1, result.getMaxStackSize() / result.getCount());
        return Math.min(cap, maxBatchesByOutput * inputCount);
    }

    public boolean canStrike(ItemStack stack) {
        return ingredient.test(stack) && stack.getCount() >= inputCount;
    }

    public int remainderCount(ItemStack stack) {
        return stack.getCount() % inputCount;
    }

    public ItemStack assembleForStack(ItemStack stack) {
        int batches = stack.getCount() / inputCount;
        return batches > 0 ? result.copyWithCount(batches * result.getCount()) : ItemStack.EMPTY;
    }
}
