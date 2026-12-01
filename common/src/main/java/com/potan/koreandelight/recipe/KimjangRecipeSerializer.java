package com.potan.koreandelight.recipe;

import com.mojang.serialization.Codec;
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
 * {@link KimjangRecipe}용 JSON Codec 및 네트워크 StreamCodec 직렬화기입니다.
 */
public class KimjangRecipeSerializer implements RecipeSerializer<KimjangRecipe> {
    private static Codec<KimjangRecipe.IngredientSlot> slotCodec(int defaultCount) {
        return RecordCodecBuilder.create(inst ->
                inst.group(
                        Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(KimjangRecipe.IngredientSlot::ingredient),
                        ExtraCodecs.POSITIVE_INT.optionalFieldOf("count", defaultCount).forGetter(KimjangRecipe.IngredientSlot::count)
                ).apply(inst, KimjangRecipe.IngredientSlot::new)
        );
    }

    private static Codec<KimjangRecipe.TieredIngredientSlot> tieredSlotCodec(int defaultCount, int defaultMaxTiers, int defaultSecondsPerTier) {
        return RecordCodecBuilder.create(inst ->
                inst.group(
                        Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(KimjangRecipe.TieredIngredientSlot::ingredient),
                        ExtraCodecs.POSITIVE_INT.optionalFieldOf("count", defaultCount).forGetter(KimjangRecipe.TieredIngredientSlot::count),
                        ExtraCodecs.POSITIVE_INT.optionalFieldOf("max_tiers", defaultMaxTiers).forGetter(KimjangRecipe.TieredIngredientSlot::maxTiers),
                        ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("seconds_per_tier", defaultSecondsPerTier).forGetter(KimjangRecipe.TieredIngredientSlot::secondsPerTier)
                ).apply(inst, KimjangRecipe.TieredIngredientSlot::new)
        );
    }

    private static final Codec<ItemStack> RESULT_CODEC = RecordCodecBuilder.create(inst ->
            inst.group(
                    ItemStack.ITEM_NON_AIR_CODEC.fieldOf("id").forGetter(ItemStack::getItemHolder),
                    ExtraCodecs.intRange(1, 99).optionalFieldOf("count", 16).forGetter(ItemStack::getCount),
                    DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY)
                            .forGetter(ItemStack::getComponentsPatch)
            ).apply(inst, ItemStack::new)
    );

    private static final MapCodec<KimjangRecipe> CODEC = RecordCodecBuilder.mapCodec(inst ->
            inst.group(
                    slotCodec(16).fieldOf("base").forGetter(KimjangRecipe::getBase),
                    slotCodec(1).fieldOf("green_onion").forGetter(KimjangRecipe::getGreenOnion),
                    slotCodec(1).fieldOf("sugar").forGetter(KimjangRecipe::getSugar),
                    slotCodec(1).fieldOf("fish_sauce").forGetter(KimjangRecipe::getFishSauce),
                    tieredSlotCodec(2, 3, 0).fieldOf("pepper").forGetter(KimjangRecipe::getPepper),
                    tieredSlotCodec(2, 5, 30).fieldOf("garlic").forGetter(KimjangRecipe::getGarlic),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("max_batches", 4).forGetter(KimjangRecipe::getMaxBatches),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("mixes", 3).forGetter(KimjangRecipe::getMixes),
                    RESULT_CODEC.fieldOf("result").forGetter(KimjangRecipe::getResult),
                    Codec.BOOL.optionalFieldOf("dynamic_vegetable_kimchi", false).forGetter(KimjangRecipe::isDynamicVegetableKimchi),
                    Codec.BOOL.optionalFieldOf("apply_spicy_data", true).forGetter(KimjangRecipe::isApplySpicyData)
            ).apply(inst, KimjangRecipe::new)
    );

    private static final StreamCodec<RegistryFriendlyByteBuf, KimjangRecipe> STREAM_CODEC = StreamCodec.of(
            KimjangRecipeSerializer::encode,
            KimjangRecipeSerializer::decode
    );

    private static void encodeSlot(RegistryFriendlyByteBuf buf, KimjangRecipe.IngredientSlot slot) {
        Ingredient.CONTENTS_STREAM_CODEC.encode(buf, slot.ingredient());
        ByteBufCodecs.VAR_INT.encode(buf, slot.count());
    }

    private static KimjangRecipe.IngredientSlot decodeSlot(RegistryFriendlyByteBuf buf) {
        return new KimjangRecipe.IngredientSlot(
                Ingredient.CONTENTS_STREAM_CODEC.decode(buf),
                ByteBufCodecs.VAR_INT.decode(buf)
        );
    }

    private static void encodeTieredSlot(RegistryFriendlyByteBuf buf, KimjangRecipe.TieredIngredientSlot slot) {
        Ingredient.CONTENTS_STREAM_CODEC.encode(buf, slot.ingredient());
        ByteBufCodecs.VAR_INT.encode(buf, slot.count());
        ByteBufCodecs.VAR_INT.encode(buf, slot.maxTiers());
        ByteBufCodecs.VAR_INT.encode(buf, slot.secondsPerTier());
    }

    private static KimjangRecipe.TieredIngredientSlot decodeTieredSlot(RegistryFriendlyByteBuf buf) {
        return new KimjangRecipe.TieredIngredientSlot(
                Ingredient.CONTENTS_STREAM_CODEC.decode(buf),
                ByteBufCodecs.VAR_INT.decode(buf),
                ByteBufCodecs.VAR_INT.decode(buf),
                ByteBufCodecs.VAR_INT.decode(buf)
        );
    }

    private static void encode(RegistryFriendlyByteBuf buf, KimjangRecipe recipe) {
        encodeSlot(buf, recipe.getBase());
        encodeSlot(buf, recipe.getGreenOnion());
        encodeSlot(buf, recipe.getSugar());
        encodeSlot(buf, recipe.getFishSauce());
        encodeTieredSlot(buf, recipe.getPepper());
        encodeTieredSlot(buf, recipe.getGarlic());
        ByteBufCodecs.VAR_INT.encode(buf, recipe.getMaxBatches());
        ByteBufCodecs.VAR_INT.encode(buf, recipe.getMixes());
        ItemStack.STREAM_CODEC.encode(buf, recipe.getResult());
        buf.writeBoolean(recipe.isDynamicVegetableKimchi());
        buf.writeBoolean(recipe.isApplySpicyData());
    }

    private static KimjangRecipe decode(RegistryFriendlyByteBuf buf) {
        KimjangRecipe.IngredientSlot base = decodeSlot(buf);
        KimjangRecipe.IngredientSlot greenOnion = decodeSlot(buf);
        KimjangRecipe.IngredientSlot sugar = decodeSlot(buf);
        KimjangRecipe.IngredientSlot fishSauce = decodeSlot(buf);
        KimjangRecipe.TieredIngredientSlot pepper = decodeTieredSlot(buf);
        KimjangRecipe.TieredIngredientSlot garlic = decodeTieredSlot(buf);
        int maxBatches = ByteBufCodecs.VAR_INT.decode(buf);
        int mixes = ByteBufCodecs.VAR_INT.decode(buf);
        ItemStack result = ItemStack.STREAM_CODEC.decode(buf);
        boolean dynamicVegetableKimchi = buf.readBoolean();
        boolean applySpicyData = buf.readBoolean();
        return new KimjangRecipe(
                base, greenOnion, sugar, fishSauce, pepper, garlic,
                maxBatches, mixes, result, dynamicVegetableKimchi, applySpicyData
        );
    }

    @Override
    public MapCodec<KimjangRecipe> codec() {
        return CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, KimjangRecipe> streamCodec() {
        return STREAM_CODEC;
    }
}
