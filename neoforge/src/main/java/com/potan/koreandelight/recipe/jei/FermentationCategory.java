package com.potan.koreandelight.recipe.jei;

import com.potan.koreandelight.Koreandelight;
import com.potan.koreandelight.block.ModBlocks;
import com.potan.koreandelight.block.blockentity.OnggiBlockEntity;
import com.potan.koreandelight.item.ModFoodItems;
import com.potan.koreandelight.item.VegetableKimchiItem;
import com.potan.koreandelight.recipe.FermentationRecipe;
import com.potan.koreandelight.recipe.FluidStackData;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

public class FermentationCategory implements IRecipeCategory<FermentationRecipe> {
    public static final RecipeType<FermentationRecipe> TYPE =
            RecipeType.create(Koreandelight.MODID, "fermentation", FermentationRecipe.class);

    private static final int WIDTH = 176;
    private static final int HEIGHT = 122;
    private static final int SPACING = 36;
    private final IDrawable icon;
    private final IDrawable slot;
    private final List<String> amounts = new ArrayList<>();

    public FermentationCategory(IGuiHelper helper) {
        this.icon = helper.createDrawableIngredient(VanillaTypes.ITEM_STACK, new ItemStack(ModBlocks.ONGGI_BLOCK.get()));
        this.slot = helper.getSlotDrawable();
    }

    @Override
    public RecipeType<FermentationRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.koreandelight.category.fermentation");
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, FermentationRecipe recipe, IFocusGroup focuses) {
        boolean dynamicVegetableKimchi = recipe.getItemOutput().isPresent()
                && recipe.getItemOutput().get().stack().is(ModFoodItems.VEGETABLE_KIMCHI.get());
        List<FermentationRecipe.ItemInput> inputs = recipe.getItemInputs();
        int inputCount = inputs.size() + (recipe.getFluidInput().isPresent() ? 1 : 0);
        for (int i = 0; i < inputs.size(); i++) {
            var slotBuilder = builder.addSlot(RecipeIngredientRole.INPUT, slotX(inputCount, i), 14);
            if (dynamicVegetableKimchi) {
                slotBuilder.addItemStack(VegetableKimchiItem.create(Items.CARROT, 1, 1, 30, false));
            } else {
                slotBuilder.addIngredients(inputs.get(i).ingredient());
            }
        }
        recipe.getFluidInput().ifPresent(fluid -> addFluidSlot(builder, RecipeIngredientRole.INPUT,
                slotX(inputCount, inputs.size()), 14, fluid.fluid()));

        int itemOutputs = recipe.getItemOutput().isPresent() ? 1 : 0;
        int outputCount = itemOutputs + (recipe.getFluidOutput().isPresent() ? 1 : 0);
        recipe.getItemOutput().ifPresent(out -> {
            ItemStack displayOut = dynamicVegetableKimchi
                    ? VegetableKimchiItem.create(Items.CARROT, 1, 1, 30, true)
                    : out.stack().copyWithCount(1);
            builder.addSlot(RecipeIngredientRole.OUTPUT, slotX(outputCount, 0), 80).addItemStack(displayOut);
        });
        recipe.getFluidOutput().ifPresent(fluid -> {
            addFluidSlot(builder, RecipeIngredientRole.OUTPUT, slotX(outputCount, itemOutputs), 80, fluid.fluid());
            ItemStack bottle = OnggiBlockEntity.filledBottle(fluid.fluid().fluid());
            if (!bottle.isEmpty()) {
                builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT).addItemStack(bottle);
            }
        });
    }

    @Override
    public void draw(FermentationRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        amounts.clear();
        recipe.getItemInputs().forEach(input ->
                amounts.add(input.count() + (recipe.isInputScaled(input.key()) ? "+" : "")));
        recipe.getFluidInput().ifPresent(fluid ->
                amounts.add(fluidAmount(fluid.fluid()) + (recipe.isInputScaled(fluid.key()) ? "+" : "")));
        drawRatio(graphics, amounts, 14);

        amounts.clear();
        recipe.getItemOutput().ifPresent(out ->
                amounts.add(out.stack().getCount() + (recipe.isItemOutputScaled() ? "+" : "")));
        recipe.getFluidOutput().ifPresent(fluid ->
                amounts.add(fluidAmount(fluid.fluid()) + (recipe.isFluidOutputScaled() ? "+" : "")));
        drawRatio(graphics, amounts, 80);

        // A downward arrow connects the complete input ratio to the complete output ratio.
        int center = WIDTH / 2;
        graphics.fill(center - 1, 53, center + 2, 67, 0xFF000000);
        for (int i = 0; i < 5; i++) {
            graphics.fill(center - 5 + i, 65 + i, center + 6 - i, 66 + i, 0xFF000000);
        }
    }

    private void drawRatio(GuiGraphics graphics, List<String> amounts, int y) {
        Font font = Minecraft.getInstance().font;
        for (int i = 0; i < amounts.size(); i++) {
            int x = slotX(amounts.size(), i);
            slot.draw(graphics, x - 1, y - 1);
            drawCenteredText(graphics, font, amounts.get(i), x + 8, y + 22);
            if (i + 1 < amounts.size()) {
                drawCenteredText(graphics, font, ":", x + 8 + SPACING / 2, y + 5);
            }
        }
    }

    private static void drawCenteredText(GuiGraphics graphics, Font font, String text, int centerX, int y) {
        graphics.drawString(font, text, centerX - font.width(text) / 2, y, 0x000000, false);
    }

    private static int slotX(int count, int index) {
        return WIDTH / 2 - 8 - (count - 1) * SPACING / 2 + index * SPACING;
    }

    private static String fluidAmount(FluidStackData fluid) {
        return fluid.amount() + " mB";
    }

    private static void addFluidSlot(IRecipeLayoutBuilder builder, RecipeIngredientRole role, int x, int y, FluidStackData fluid) {
        builder.addSlot(role, x, y)
                .setFluidRenderer(fluid.amount(), false, 16, 16)
                .addFluidStack(fluid.fluid(), fluid.amount());
    }
}
