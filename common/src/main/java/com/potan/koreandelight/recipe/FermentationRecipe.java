package com.potan.koreandelight.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Onggi fermentation recipe supporting named input keys and output {@code scale_with} links.
 */
public class FermentationRecipe implements Recipe<FermentationInput> {
    public record ItemInput(Optional<String> key, Ingredient ingredient, int count) {
    }

    public record FluidInput(Optional<String> key, FluidStackData fluid) {
    }

    public record ItemOutput(ItemStack stack, List<String> scaleWith) {
        public ItemOutput {
            scaleWith = List.copyOf(scaleWith);
        }
    }

    public record FluidOutput(FluidStackData fluid, List<String> scaleWith) {
        public FluidOutput {
            scaleWith = List.copyOf(scaleWith);
        }
    }

    private final List<ItemInput> itemInputs;
    private final Optional<FluidInput> fluidInput;
    private final Optional<ItemOutput> itemOutput;
    private final Optional<FluidOutput> fluidOutput;
    private final int fermentationTime;
    private final NonNullList<Ingredient> expandedIngredients;
    private final Set<String> scaledKeys;

    public FermentationRecipe(
            List<ItemInput> itemInputs,
            Optional<FluidInput> fluidInput,
            Optional<ItemOutput> itemOutput,
            Optional<FluidOutput> fluidOutput,
            int fermentationTime
    ) {
        this.itemInputs = List.copyOf(itemInputs);
        this.fluidInput = fluidInput.filter(in -> !in.fluid().isEmpty());
        this.itemOutput = itemOutput.filter(out -> !out.stack().isEmpty());
        this.fluidOutput = fluidOutput.filter(out -> !out.fluid().isEmpty());
        this.fermentationTime = fermentationTime;

        NonNullList<Ingredient> expanded = NonNullList.create();
        for (ItemInput input : this.itemInputs) {
            if (!input.ingredient().isEmpty()) {
                for (int i = 0; i < input.count(); i++) {
                    expanded.add(input.ingredient());
                }
            }
        }
        this.expandedIngredients = expanded;

        Set<String> keys = new HashSet<>();
        this.itemOutput.ifPresent(out -> keys.addAll(out.scaleWith()));
        this.fluidOutput.ifPresent(out -> keys.addAll(out.scaleWith()));
        this.scaledKeys = Set.copyOf(keys);
    }

    @Override
    public boolean matches(FermentationInput input, Level level) {
        if (itemInputs.isEmpty()) {
            for (int i = 0; i < input.size(); i++) {
                if (!input.getItem(i).isEmpty()) {
                    return false;
                }
            }
            return true;
        }
        StackedContents contents = new StackedContents();
        boolean hasAny = false;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (!matchesAnyIngredient(stack)) {
                return false;
            }
            hasAny = true;
            contents.accountStack(stack);
        }
        return hasAny && contents.canCraft(this, null, 1);
    }

    private boolean matchesAnyIngredient(ItemStack stack) {
        for (ItemInput input : itemInputs) {
            if (!input.ingredient().isEmpty() && input.ingredient().test(stack)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public ItemStack assemble(FermentationInput input, HolderLookup.Provider access) {
        return getOutput().copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider access) {
        return getOutput();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.FERMENTATION_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.FERMENTATION_RECIPE_TYPE.get();
    }

    public List<ItemInput> getItemInputs() {
        return itemInputs;
    }

    public Optional<FluidInput> getFluidInput() {
        return fluidInput;
    }

    public Optional<ItemOutput> getItemOutput() {
        return itemOutput;
    }

    public Optional<FluidOutput> getFluidOutput() {
        return fluidOutput;
    }

    public int getFermentationTime() {
        return fermentationTime;
    }

    public ItemStack getOutput() {
        return itemOutput.map(ItemOutput::stack).orElse(ItemStack.EMPTY);
    }

    public boolean isInputScaled(Optional<String> key) {
        return key.map(scaledKeys::contains).orElse(false);
    }

    public boolean isItemOutputScaled() {
        return itemOutput.map(out -> !out.scaleWith().isEmpty()).orElse(false);
    }

    public boolean isFluidOutputScaled() {
        return fluidOutput.map(out -> !out.scaleWith().isEmpty()).orElse(false);
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return expandedIngredients;
    }
}
