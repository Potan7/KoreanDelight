package com.potan.koreandelight.data;

import com.potan.koreandelight.Koreandelight;
//import com.potan.koreandelight.block.custom.RiceBowlBlock;
import com.potan.koreandelight.item.ModFoodItems;
import com.potan.koreandelight.item.ModItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.data.recipes.SimpleCookingRecipeBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.concurrent.CompletableFuture;

/**
 * Korean Delight의 기본 제작대 레시피를 생성하는 데이터 생성기입니다.
 * 수동 JSON 대신 Builder API를 사용해 1.21.1 레시피 포맷 변화를 따라갑니다.
 */
public class ModRecipeProvider extends RecipeProvider {
    private static final TagKey<Item> WHEAT_DOUGH = TagKey.create(
            Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("c", "foods/dough/wheat")
    );
    private static final TagKey<Item> COOKED_MEATS = TagKey.create(
            Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Koreandelight.MODID, "cooked_meats")
    );
    private static final TagKey<Item> COOKED_RICE = TagKey.create(
            Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Koreandelight.MODID, "cooked_rice")
    );

    public ModRecipeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    @Override
    protected void buildRecipes(RecipeOutput output) {
        seedFromCrop(output, ModFoodItems.KIMCHI_CABBAGE.get(), ModItems.KIMCHI_CABBAGE_SEEDS.get(), "kimchi_cabbage");
        seedFromCrop(output, ModFoodItems.RED_PEPPER.get(), ModItems.RED_PEPPER_SEEDS.get(), "red_pepper");
        seedFromCrop(output, ModFoodItems.GREEN_ONION.get(), ModItems.GREEN_ONION_SEEDS.get(), "green_onion");
        seedFromCrop(output, ModFoodItems.LETTUCE.get(), ModItems.LETTUCE_SEEDS.get(), "lettuce");

//        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModFoodItems.KIMCHI_BOWL.get())
//                .requires(ModItems.RICE_BOWL.get()).requires(ModFoodItems.KIMCHI.get())
//                .unlockedBy("has_kimchi", has(ModFoodItems.KIMCHI.get()))
//                .save(new RecipeOutput() {
//                    @Override
//                    public void accept(ResourceLocation id, net.minecraft.world.item.crafting.Recipe<?> recipe,
//                                       net.minecraft.advancements.AdvancementHolder advancement,
//                                       net.neoforged.neoforge.common.conditions.ICondition... conditions) {
//                        output.accept(id, new com.potan.koreandelight.recipe.KimchiBowlRecipe(
//                                (net.minecraft.world.item.crafting.ShapelessRecipe) recipe), advancement, conditions);
//                    }
//
//                    @Override
//                    public net.minecraft.advancements.Advancement.Builder advancement() {
//                        return output.advancement();
//                    }
//                }, modRecipe("kimchi_bowl"));
//        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModFoodItems.LETTUCE_BOWL.get())
//                .requires(Items.BOWL).requires(ModFoodItems.LETTUCE.get(), RiceBowlBlock.DISH_SERVINGS)
//                .unlockedBy("has_lettuce", has(ModFoodItems.LETTUCE.get()))
//                .save(output, modRecipe("lettuce_bowl"));
//        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModFoodItems.LETTUCE.get(), RiceBowlBlock.DISH_SERVINGS)
//                .requires(ModFoodItems.LETTUCE_BOWL.get())
//                .unlockedBy("has_lettuce_bowl", has(ModFoodItems.LETTUCE_BOWL.get()))
//                .save(output, modRecipe("lettuce_from_bowl"));
//
//        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModFoodItems.GARLIC_BOWL.get())
//                .requires(ModItems.RICE_BOWL.get()).requires(ModItems.GARLIC.get())
//                .unlockedBy("has_garlic", has(ModItems.GARLIC.get()))
//                .save(output, modRecipe("garlic_bowl"));
//        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModItems.GARLIC.get())
//                .requires(ModFoodItems.GARLIC_BOWL.get())
//                .unlockedBy("has_garlic_bowl", has(ModFoodItems.GARLIC_BOWL.get()))
//                .save(output, modRecipe("garlic_from_bowl"));
//        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModFoodItems.SSAMJANG_BOWL.get())
//                .requires(ModItems.RICE_BOWL.get()).requires(ModFoodItems.SSAMJANG.get())
//                .unlockedBy("has_ssamjang", has(ModFoodItems.SSAMJANG.get()))
//                .save(output, modRecipe("ssamjang_bowl"));
//        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModFoodItems.SSAMJANG.get())
//                .requires(ModFoodItems.SSAMJANG_BOWL.get())
//                .unlockedBy("has_ssamjang_bowl", has(ModFoodItems.SSAMJANG_BOWL.get()))
//                .save(output, modRecipe("ssamjang_from_bowl"));

        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModFoodItems.SSAMJANG.get())
                .requires(ModFoodItems.DOENJANG.get()).requires(ModItems.GOCHUJANG.get())
                .requires(ModItems.MINCED_GARLIC.get())
                .unlockedBy("has_doenjang", has(ModFoodItems.DOENJANG.get()))
                .save(output, modRecipe("ssamjang"));

        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModFoodItems.DOENJANG.get(), 4)
                .requires(ModFoodItems.DOENJANG_BLOCK_ITEM.get())
                .unlockedBy("has_doenjang_block", has(ModFoodItems.DOENJANG_BLOCK_ITEM.get()))
                .save(output, modRecipe("doenjang_from_block"));

        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModItems.SOY_SAUCE_BOTTLE.get(), 4)
                .requires(ModItems.SOY_SAUCE_BUCKET.get())
                .requires(Items.GLASS_BOTTLE, 4)
                .unlockedBy("has_soy_sauce_bucket", has(ModItems.SOY_SAUCE_BUCKET.get()))
                .save(output, modRecipe("soy_sauce_bottle_from_bucket"));

        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModItems.FISH_SAUCE_BOTTLE.get(), 4)
                .requires(ModItems.FISH_SAUCE_BUCKET.get())
                .requires(Items.GLASS_BOTTLE, 4)
                .unlockedBy("has_fish_sauce_bucket", has(ModItems.FISH_SAUCE_BUCKET.get()))
                .save(output, modRecipe("fish_sauce_bottle_from_bucket"));

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.MORTAR.get())
                .pattern("S S").pattern("SSS").define('S', Items.STONE)
                .unlockedBy("has_stone", has(Items.STONE)).save(output, modRecipe("mortar"));

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.KIMJANG_BASIN.get())
                .pattern("R R").pattern("RRR").define('R', Items.RED_TERRACOTTA)
                .unlockedBy("has_red_terracotta", has(Items.RED_TERRACOTTA))
                .save(output, modRecipe("kimjang_basin"));

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.MEJU_BLOCK_ITEM.get())
                .pattern("MM").pattern("MM").define('M', ModItems.MEJU_LUMP.get())
                .unlockedBy("has_meju_lump", has(ModItems.MEJU_LUMP.get())).save(output, modRecipe("meju_block_from_lumps"));

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.ONGGI_BLOCK_ITEM.get())
                .pattern("B B").pattern("B B").pattern("BBB").define('B', Items.BRICK)
                .unlockedBy("has_brick", has(Items.BRICK))
                .save(output, modRecipe("onggi_block"));

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.RICE_BOWL.get())
                .pattern("I I")
                .pattern(" I ")
                .define('I', Items.IRON_NUGGET)
                .unlockedBy("has_iron_nugget", has(Items.IRON_NUGGET))
                .save(output, modRecipe("rice_bowl"));

        Item cookedRice = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("farmersdelight", "cooked_rice"));
        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModFoodItems.COOKED_RICE_BOWL.get())
                .requires(ModItems.RICE_BOWL.get())
                .requires(cookedRice)
                .unlockedBy("has_rice_bowl", has(ModItems.RICE_BOWL.get()))
                .save(output, modRecipe("cooked_rice_bowl"));
        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, cookedRice)
                .requires(ModFoodItems.COOKED_RICE_BOWL.get()).requires(Items.BOWL)
                .unlockedBy("has_cooked_rice_bowl", has(ModFoodItems.COOKED_RICE_BOWL.get()))
                .save(output, modRecipe("cooked_rice_from_rice_bowl"));

        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModItems.RAW_KIMCHI_JEON.get())
                .requires(Items.WHEAT)
                .requires(Items.EGG)
                .requires(ModFoodItems.KIMCHI.get())
                .requires(ModItems.SOY_SAUCE_BOTTLE.get())
                .unlockedBy("has_kimchi", has(ModFoodItems.KIMCHI.get()))
                .save(output, modRecipe("raw_kimchi_jeon"));

        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModItems.RAW_KIMCHI_JEON.get(), 2)
                .requires(WHEAT_DOUGH)
                .requires(Items.EGG)
                .requires(ModFoodItems.KIMCHI.get())
                .requires(ModItems.SOY_SAUCE_BOTTLE.get())
                .unlockedBy("has_kimchi", has(ModFoodItems.KIMCHI.get()))
                .save(output, modRecipe("raw_kimchi_jeon_from_wheat_dough"));

        cookFood(output, ModFoodItems.BEAN.get(), ModItems.BOILED_BEANS.get(), "bean", "boiled_beans");

        cookFood(output, ModItems.RAW_KIMCHI_JEON.get(), ModFoodItems.KIMCHI_JEON.get(), "raw_kimchi_jeon", "kimchi_jeon");

        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModFoodItems.MEAT_SSAM.get())
                .requires(COOKED_MEATS)
                .requires(ModFoodItems.SSAMJANG.get())
                .requires(ModItems.GARLIC.get())
                .requires(ModFoodItems.LETTUCE.get())
                .unlockedBy("has_lettuce", has(ModFoodItems.LETTUCE.get()))
                .save(output, modRecipe("meat_ssam"));

        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModFoodItems.LETTUCE_GEOTJEORI.get())
                .requires(ModFoodItems.LETTUCE.get())
                .requires(ModItems.RED_PEPPER_POWDER.get())
                .requires(ModItems.MINCED_GARLIC.get())
                .requires(ModItems.SOY_SAUCE_BOTTLE.get())
                .unlockedBy("has_lettuce", has(ModFoodItems.LETTUCE.get()))
                .save(output, modRecipe("lettuce_geotjeori"));

        Item friedEgg = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("farmersdelight", "fried_egg"));
        ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, ModFoodItems.BIBIMBAP.get())
                .requires(COOKED_RICE)
                .requires(friedEgg)
                .requires(Items.CARROT)
                .requires(ModFoodItems.LETTUCE.get())
                .requires(ModItems.GOCHUJANG.get())
                .requires(ModItems.SOY_SAUCE_BOTTLE.get())
                .requires(ModItems.RICE_BOWL.get())
                .unlockedBy("has_gochujang", has(ModItems.GOCHUJANG.get()))
                .save(output, modRecipe("bibimbap"));
    }

    private static void cookFood(RecipeOutput output, Item raw, Item cooked, String rawName, String cookedName) {
        Ingredient ingredient = Ingredient.of(raw);
        SimpleCookingRecipeBuilder.smelting(ingredient, RecipeCategory.FOOD, cooked, 0.35F, 200)
                .unlockedBy("has_" + rawName, has(raw))
                .save(output, modRecipe(cookedName + "_from_smelting"));
        SimpleCookingRecipeBuilder.smoking(ingredient, RecipeCategory.FOOD, cooked, 0.35F, 100)
                .unlockedBy("has_" + rawName, has(raw))
                .save(output, modRecipe(cookedName + "_from_smoking"));
        SimpleCookingRecipeBuilder.campfireCooking(ingredient, RecipeCategory.FOOD, cooked, 0.35F, 600)
                .unlockedBy("has_" + rawName, has(raw))
                .save(output, modRecipe(cookedName + "_from_campfire_cooking"));
    }

    private static ResourceLocation modRecipe(String name) {
        return ResourceLocation.fromNamespaceAndPath(Koreandelight.MODID, name);
    }

    private static void seedFromCrop(RecipeOutput output, Item crop, Item seeds, String name) {
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, seeds)
                .requires(crop)
                .unlockedBy("has_" + name, has(crop))
                .save(output, modRecipe(name + "_seeds"));
    }
}
