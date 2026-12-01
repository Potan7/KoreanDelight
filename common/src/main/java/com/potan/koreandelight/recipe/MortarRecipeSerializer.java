package com.potan.koreandelight.recipe;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * {@link MortarRecipe}용 JSON Codec 및 네트워크 StreamCodec 직렬화기입니다.
 */
public class MortarRecipeSerializer implements RecipeSerializer<MortarRecipe> {
    private static final MapCodec<ItemStack> RESULT_CODEC = RecordCodecBuilder.mapCodec(inst ->
            inst.group(
                    ItemStack.ITEM_NON_AIR_CODEC.fieldOf("id").forGetter(ItemStack::getItemHolder),
                    ExtraCodecs.intRange(1, 99).optionalFieldOf("count", 1).forGetter(ItemStack::getCount),
                    DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY)
                            .forGetter(ItemStack::getComponentsPatch)
            ).apply(inst, ItemStack::new)
    );

    private static final MapCodec<MortarRecipe> CODEC = RecordCodecBuilder.<MortarRecipe>mapCodec(inst ->
            inst.group(
                    Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(MortarRecipe::getIngredient),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("input_count", 1).forGetter(MortarRecipe::getInputCount),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("max_input", 16).forGetter(MortarRecipe::getMaxInput),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("strikes", 8).forGetter(MortarRecipe::getStrikes),
                    RESULT_CODEC.codec().fieldOf("result").forGetter(MortarRecipe::getResult)
            ).apply(inst, MortarRecipe::new)
    ).validate(recipe -> recipe.getMaxInput() >= recipe.getInputCount()
            ? DataResult.success(recipe)
            : DataResult.error(() -> "Mortar recipe max_input must be >= input_count"));

    private static final StreamCodec<RegistryFriendlyByteBuf, MortarRecipe> STREAM_CODEC = StreamCodec.of(
            MortarRecipeSerializer::encode,
            MortarRecipeSerializer::decode
    );

    private static void encode(RegistryFriendlyByteBuf buf, MortarRecipe recipe) {
        Ingredient.CONTENTS_STREAM_CODEC.encode(buf, recipe.getIngredient());
        ByteBufCodecs.VAR_INT.encode(buf, recipe.getInputCount());
        ByteBufCodecs.VAR_INT.encode(buf, recipe.getMaxInput());
        ByteBufCodecs.VAR_INT.encode(buf, recipe.getStrikes());
        ItemStack.STREAM_CODEC.encode(buf, recipe.getResult());
    }

    private static MortarRecipe decode(RegistryFriendlyByteBuf buf) {
        Ingredient ingredient = Ingredient.CONTENTS_STREAM_CODEC.decode(buf);
        int inputCount = ByteBufCodecs.VAR_INT.decode(buf);
        int maxInput = ByteBufCodecs.VAR_INT.decode(buf);
        int strikes = ByteBufCodecs.VAR_INT.decode(buf);
        ItemStack result = ItemStack.STREAM_CODEC.decode(buf);
        return new MortarRecipe(ingredient, inputCount, maxInput, strikes, result);
    }

    @Override
    public MapCodec<MortarRecipe> codec() {
        return CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, MortarRecipe> streamCodec() {
        return STREAM_CODEC;
    }
}
