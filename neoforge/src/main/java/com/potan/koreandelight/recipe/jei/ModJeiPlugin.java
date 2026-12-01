package com.potan.koreandelight.recipe.jei;

import com.potan.koreandelight.Koreandelight;
import com.potan.koreandelight.block.ModBlocks;
import com.potan.koreandelight.item.ModFoodItems;
import com.potan.koreandelight.item.ModItems;
import com.potan.koreandelight.item.VegetableKimchiItem;
import com.potan.koreandelight.recipe.FermentationRecipe;
import com.potan.koreandelight.recipe.KimjangRecipe;
import com.potan.koreandelight.recipe.ModRecipes;
import com.potan.koreandelight.recipe.MortarRecipe;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import vectorwing.farmersdelight.common.crafting.CookingPotRecipe;
import vectorwing.farmersdelight.common.registry.ModRecipeTypes;
import vectorwing.farmersdelight.integration.jei.FDRecipeTypes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@JeiPlugin
public class ModJeiPlugin implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(Koreandelight.MODID, "jei_plugin");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new FermentationCategory(registration.getJeiHelpers().getGuiHelper()),
                new MortarCategory(registration.getJeiHelpers().getGuiHelper()),
                new KimjangCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        var recipeManager = level.getRecipeManager();

        List<FermentationRecipe> fermentationRecipes = recipeManager
                .getAllRecipesFor(ModRecipes.FERMENTATION_RECIPE_TYPE.get())
                .stream()
                .map(RecipeHolder::value)
                .toList();
        registration.addRecipes(FermentationCategory.TYPE, fermentationRecipes);

        List<MortarRecipe> mortarRecipes = recipeManager
                .getAllRecipesFor(ModRecipes.MORTAR_RECIPE_TYPE.get())
                .stream()
                .map(RecipeHolder::value)
                .toList();
        registration.addRecipes(MortarCategory.TYPE, mortarRecipes);

        List<KimjangRecipe> allKimjang = recipeManager
                .getAllRecipesFor(ModRecipes.KIMJANG_RECIPE_TYPE.get())
                .stream()
                .map(RecipeHolder::value)
                .toList();
        List<KimjangRecipe> specificKimjang = allKimjang.stream()
                .filter(recipe -> !recipe.isDynamicVegetableKimchi())
                .toList();

        List<KimjangCategory.Recipe> kimjangJeiRecipes = new ArrayList<>();
        for (KimjangRecipe recipe : specificKimjang) {
            kimjangJeiRecipes.add(new KimjangCategory.Recipe(
                    Component.translatable("jei.koreandelight.kimjang.mix", recipe.getMixes()),
                    buildKimjangInputs(expandStacks(recipe.getBase().ingredient(), recipe.getBase().count()), recipe),
                    List.of(List.of(recipe.getResult()))
            ));
        }
        for (KimjangRecipe recipe : allKimjang) {
            if (!recipe.isDynamicVegetableKimchi()) {
                continue;
            }
            List<ItemStack> baseInputs = new ArrayList<>();
            List<ItemStack> dynamicOutputs = new ArrayList<>();
            for (ItemStack sample : recipe.getBase().ingredient().getItems()) {
                if (KimjangRecipe.isKimchiOutput(sample) || matchesSpecificKimjang(specificKimjang, sample)) {
                    continue;
                }
                baseInputs.add(sample.copyWithCount(recipe.getBase().count()));
                dynamicOutputs.add(VegetableKimchiItem.create(
                        sample.getItem(),
                        recipe.getResult().getCount(),
                        1,
                        recipe.getGarlic().secondsPerTier(),
                        false
                ));
            }
            if (!baseInputs.isEmpty()) {
                kimjangJeiRecipes.add(new KimjangCategory.Recipe(
                        Component.translatable("jei.koreandelight.kimjang.mix", recipe.getMixes()),
                        buildKimjangInputs(baseInputs, recipe),
                        List.of(dynamicOutputs)
                ));
            }
        }
        registration.addRecipes(KimjangCategory.TYPE, kimjangJeiRecipes);

        // Serving containers do not select the cooking recipe; show this variant in JEI only.
        List<RecipeHolder<CookingPotRecipe>> riceBowlRecipes = recipeManager
                .getAllRecipesFor(ModRecipeTypes.COOKING.get()).stream()
                .filter(holder -> holder.value().getResultItem(level.registryAccess())
                        .is(vectorwing.farmersdelight.common.registry.ModItems.COOKED_RICE.get()))
                .map(holder -> {
                    CookingPotRecipe source = holder.value();
                    ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Koreandelight.MODID,
                            "jei/" + holder.id().getNamespace() + "/" + holder.id().getPath() + "_in_rice_bowl");
                    return new RecipeHolder<>(id, new CookingPotRecipe(source.getGroup(), source.getRecipeBookTab(),
                            source.getIngredients(), new ItemStack(ModFoodItems.COOKED_RICE_BOWL.get(),
                            source.getResultItem(level.registryAccess()).getCount()), new ItemStack(ModItems.RICE_BOWL.get()),
                            source.getExperience(), source.getCookTime()));
                })
                .toList();
        registration.addRecipes(FDRecipeTypes.COOKING, riceBowlRecipes);
        registration.addIngredientInfo(
                List.of(new ItemStack(ModItems.MEJU_BLOCK_ITEM.get()), new ItemStack(ModItems.FERMENTED_MEJU.get())),
                VanillaTypes.ITEM_STACK,
                Component.translatable("jei.koreandelight.info.meju_fermentation")
        );
    }

    private static List<List<ItemStack>> buildKimjangInputs(List<ItemStack> baseStacks, KimjangRecipe recipe) {
        return List.of(
                baseStacks,
                expandStacks(recipe.getGreenOnion().ingredient(), recipe.getGreenOnion().count()),
                expandStacks(recipe.getSugar().ingredient(), recipe.getSugar().count()),
                expandStacks(recipe.getFishSauce().ingredient(), recipe.getFishSauce().count()),
                expandStacks(recipe.getPepper().ingredient(), recipe.getPepper().count()),
                expandStacks(recipe.getGarlic().ingredient(), recipe.getGarlic().count())
        );
    }

    private static List<ItemStack> expandStacks(Ingredient ingredient, int count) {
        return Arrays.stream(ingredient.getItems())
                .map(stack -> stack.copyWithCount(count))
                .toList();
    }

    private static boolean matchesSpecificKimjang(List<KimjangRecipe> specific, ItemStack sample) {
        for (KimjangRecipe recipe : specific) {
            if (recipe.matchesBase(sample)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(ModBlocks.ONGGI_BLOCK.get(), FermentationCategory.TYPE);
        registration.addRecipeCatalyst(ModBlocks.MORTAR.get(), MortarCategory.TYPE);
        registration.addRecipeCatalyst(ModBlocks.KIMJANG_BASIN.get(), KimjangCategory.TYPE);
    }
}
