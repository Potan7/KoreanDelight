package com.potan.koreandelight.recipe;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Codec and stream serializer for {@link FermentationRecipe}.
 */
public class FermentationRecipeSerializer implements RecipeSerializer<FermentationRecipe> {
    private static final Codec<String> NON_BLANK_KEY_CODEC = Codec.STRING.validate(
            key -> !key.isBlank() ? DataResult.success(key) : DataResult.error(() -> "key must not be blank")
    );

    private static final Codec<List<String>> SCALE_WITH_CODEC = Codec.either(NON_BLANK_KEY_CODEC, NON_BLANK_KEY_CODEC.listOf())
            .xmap(
                    either -> either.map(List::of, List::copyOf),
                    list -> list.size() == 1 ? Either.left(list.getFirst()) : Either.right(list)
            );

    private static final Codec<Fluid> NON_EMPTY_FLUID_CODEC = BuiltInRegistries.FLUID.byNameCodec().validate(
            fluid -> fluid != Fluids.EMPTY ? DataResult.success(fluid) : DataResult.error(() -> "fluid must not be empty")
    );

    private static final Codec<FermentationRecipe.ItemInput> ITEM_INPUT_CODEC = RecordCodecBuilder.create(inst ->
            inst.group(
                    NON_BLANK_KEY_CODEC.optionalFieldOf("key").forGetter(FermentationRecipe.ItemInput::key),
                    Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(FermentationRecipe.ItemInput::ingredient),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("count", 1).forGetter(FermentationRecipe.ItemInput::count)
            ).apply(inst, FermentationRecipe.ItemInput::new)
    );

    private static final Codec<FermentationRecipe.FluidInput> FLUID_INPUT_CODEC = RecordCodecBuilder.create(inst ->
            inst.group(
                    NON_BLANK_KEY_CODEC.optionalFieldOf("key").forGetter(FermentationRecipe.FluidInput::key),
                    NON_EMPTY_FLUID_CODEC.fieldOf("fluid").forGetter(in -> in.fluid().fluid()),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("amount", 1000).forGetter(in -> in.fluid().amount())
            ).apply(inst, (key, fluid, amount) -> new FermentationRecipe.FluidInput(key, new FluidStackData(fluid, amount)))
    );

    private static final Codec<FermentationRecipe.ItemOutput> ITEM_OUTPUT_CODEC = RecordCodecBuilder.create(inst ->
            inst.group(
                    ItemStack.ITEM_NON_AIR_CODEC.fieldOf("id").forGetter(out -> out.stack().getItemHolder()),
                    ExtraCodecs.intRange(1, 99).optionalFieldOf("count", 1).forGetter(out -> out.stack().getCount()),
                    DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY)
                            .forGetter(out -> out.stack().getComponentsPatch()),
                    SCALE_WITH_CODEC.optionalFieldOf("scale_with", List.of()).forGetter(FermentationRecipe.ItemOutput::scaleWith)
            ).apply(inst, (item, count, components, scaleWith) ->
                    new FermentationRecipe.ItemOutput(new ItemStack(item, count, components), scaleWith))
    );

    private static final Codec<FermentationRecipe.FluidOutput> FLUID_OUTPUT_CODEC = RecordCodecBuilder.create(inst ->
            inst.group(
                    NON_EMPTY_FLUID_CODEC.fieldOf("fluid").forGetter(out -> out.fluid().fluid()),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("amount", 1000).forGetter(out -> out.fluid().amount()),
                    SCALE_WITH_CODEC.optionalFieldOf("scale_with", List.of()).forGetter(FermentationRecipe.FluidOutput::scaleWith)
            ).apply(inst, (fluid, amount, scaleWith) ->
                    new FermentationRecipe.FluidOutput(new FluidStackData(fluid, amount), scaleWith))
    );

    private static final MapCodec<FermentationRecipe> CODEC = RecordCodecBuilder.<FermentationRecipe>mapCodec(inst ->
            inst.group(
                    ITEM_INPUT_CODEC.listOf().optionalFieldOf("ingredients", List.of()).forGetter(FermentationRecipe::getItemInputs),
                    FLUID_INPUT_CODEC.optionalFieldOf("fluid").forGetter(FermentationRecipe::getFluidInput),
                    ITEM_OUTPUT_CODEC.optionalFieldOf("result").forGetter(FermentationRecipe::getItemOutput),
                    FLUID_OUTPUT_CODEC.optionalFieldOf("result_fluid").forGetter(FermentationRecipe::getFluidOutput),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("fermentation_time", 200)
                            .forGetter(FermentationRecipe::getFermentationTime)
            ).apply(inst, FermentationRecipe::new)
    ).validate(FermentationRecipeSerializer::validateRecipe);

    private static final StreamCodec<RegistryFriendlyByteBuf, FermentationRecipe> STREAM_CODEC = StreamCodec.of(
            FermentationRecipeSerializer::encodeRecipe,
            FermentationRecipeSerializer::decodeRecipe
    );

    private static DataResult<FermentationRecipe> validateRecipe(FermentationRecipe recipe) {
        if (recipe.getItemInputs().isEmpty() && recipe.getFluidInput().isEmpty()) {
            return DataResult.error(() -> "Fermentation recipe needs at least one item or fluid input");
        }
        if (recipe.getItemOutput().isEmpty() && recipe.getFluidOutput().isEmpty()) {
            return DataResult.error(() -> "Fermentation recipe needs an item or fluid result");
        }
        Set<String> declaredKeys = new HashSet<>();
        for (FermentationRecipe.ItemInput input : recipe.getItemInputs()) {
            if (input.key().isPresent() && !declaredKeys.add(input.key().get())) {
                return DataResult.error(() -> "Duplicate fermentation input key: " + input.key().get());
            }
        }
        if (recipe.getFluidInput().isPresent()) {
            Optional<String> fluidKey = recipe.getFluidInput().get().key();
            if (fluidKey.isPresent() && !declaredKeys.add(fluidKey.get())) {
                return DataResult.error(() -> "Duplicate fermentation input key: " + fluidKey.get());
            }
        }
        DataResult<Set<String>> itemScale = validateScaleWith(
                "result",
                recipe.getItemOutput().map(FermentationRecipe.ItemOutput::scaleWith).orElse(List.of()),
                declaredKeys
        );
        if (itemScale.isError()) {
            return DataResult.error(() -> itemScale.error().orElseThrow().message());
        }
        DataResult<Set<String>> fluidScale = validateScaleWith(
                "result_fluid",
                recipe.getFluidOutput().map(FermentationRecipe.FluidOutput::scaleWith).orElse(List.of()),
                declaredKeys
        );
        if (fluidScale.isError()) {
            return DataResult.error(() -> fluidScale.error().orElseThrow().message());
        }
        Set<String> itemKeys = itemScale.getOrThrow();
        Set<String> fluidKeys = fluidScale.getOrThrow();
        if (!itemKeys.isEmpty() && !fluidKeys.isEmpty()
                && !itemKeys.equals(fluidKeys) && !Collections.disjoint(itemKeys, fluidKeys)) {
            return DataResult.error(() -> "result.scale_with and result_fluid.scale_with must either be disjoint or identical");
        }
        return DataResult.success(recipe);
    }

    private static DataResult<Set<String>> validateScaleWith(String field, List<String> keys, Set<String> declaredKeys) {
        Set<String> unique = new HashSet<>();
        for (String key : keys) {
            if (!declaredKeys.contains(key)) {
                return DataResult.error(() -> field + ".scale_with references unknown input key: " + key);
            }
            if (!unique.add(key)) {
                return DataResult.error(() -> field + ".scale_with contains duplicate key: " + key);
            }
        }
        return DataResult.success(unique);
    }

    private static void encodeRecipe(RegistryFriendlyByteBuf buf, FermentationRecipe recipe) {
        buf.writeVarInt(recipe.getItemInputs().size());
        for (FermentationRecipe.ItemInput input : recipe.getItemInputs()) {
            writeOptionalKey(buf, input.key());
            Ingredient.CONTENTS_STREAM_CODEC.encode(buf, input.ingredient());
            buf.writeVarInt(input.count());
        }
        buf.writeBoolean(recipe.getFluidInput().isPresent());
        recipe.getFluidInput().ifPresent(fluid -> {
            writeOptionalKey(buf, fluid.key());
            FluidStackData.STREAM_CODEC.encode(buf, fluid.fluid());
        });
        buf.writeBoolean(recipe.getItemOutput().isPresent());
        recipe.getItemOutput().ifPresent(out -> {
            ItemStack.STREAM_CODEC.encode(buf, out.stack());
            writeScaleWith(buf, out.scaleWith());
        });
        buf.writeBoolean(recipe.getFluidOutput().isPresent());
        recipe.getFluidOutput().ifPresent(out -> {
            FluidStackData.STREAM_CODEC.encode(buf, out.fluid());
            writeScaleWith(buf, out.scaleWith());
        });
        ByteBufCodecs.VAR_INT.encode(buf, recipe.getFermentationTime());
    }

    private static FermentationRecipe decodeRecipe(RegistryFriendlyByteBuf buf) {
        int inputSize = buf.readVarInt();
        List<FermentationRecipe.ItemInput> itemInputs = new ArrayList<>(inputSize);
        for (int i = 0; i < inputSize; i++) {
            Optional<String> key = readOptionalKey(buf);
            Ingredient ingredient = Ingredient.CONTENTS_STREAM_CODEC.decode(buf);
            int count = buf.readVarInt();
            itemInputs.add(new FermentationRecipe.ItemInput(key, ingredient, count));
        }
        Optional<FermentationRecipe.FluidInput> fluidInput = buf.readBoolean()
                ? Optional.of(new FermentationRecipe.FluidInput(readOptionalKey(buf), FluidStackData.STREAM_CODEC.decode(buf)))
                : Optional.empty();
        Optional<FermentationRecipe.ItemOutput> itemOutput = buf.readBoolean()
                ? Optional.of(new FermentationRecipe.ItemOutput(ItemStack.STREAM_CODEC.decode(buf), readScaleWith(buf)))
                : Optional.empty();
        Optional<FermentationRecipe.FluidOutput> fluidOutput = buf.readBoolean()
                ? Optional.of(new FermentationRecipe.FluidOutput(FluidStackData.STREAM_CODEC.decode(buf), readScaleWith(buf)))
                : Optional.empty();
        int time = ByteBufCodecs.VAR_INT.decode(buf);
        return new FermentationRecipe(itemInputs, fluidInput, itemOutput, fluidOutput, time);
    }

    private static void writeOptionalKey(RegistryFriendlyByteBuf buf, Optional<String> key) {
        buf.writeBoolean(key.isPresent());
        key.ifPresent(value -> ByteBufCodecs.STRING_UTF8.encode(buf, value));
    }

    private static Optional<String> readOptionalKey(RegistryFriendlyByteBuf buf) {
        return buf.readBoolean() ? Optional.of(ByteBufCodecs.STRING_UTF8.decode(buf)) : Optional.empty();
    }

    private static void writeScaleWith(RegistryFriendlyByteBuf buf, List<String> keys) {
        buf.writeVarInt(keys.size());
        for (String key : keys) {
            ByteBufCodecs.STRING_UTF8.encode(buf, key);
        }
    }

    private static List<String> readScaleWith(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        List<String> keys = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            keys.add(ByteBufCodecs.STRING_UTF8.decode(buf));
        }
        return keys;
    }

    @Override
    public MapCodec<FermentationRecipe> codec() {
        return CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, FermentationRecipe> streamCodec() {
        return STREAM_CODEC;
    }
}
