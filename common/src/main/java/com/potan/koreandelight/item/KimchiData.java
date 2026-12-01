package com.potan.koreandelight.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Stores the source vegetable, aging state, and seasoning tier for dynamic kimchi items.
 */
public record KimchiData(ResourceLocation baseItem, boolean aged, int spicyLevel, int spicyDurationSeconds) {
    public static final Codec<KimchiData> CODEC = RecordCodecBuilder.create(inst ->
            inst.group(
                    ResourceLocation.CODEC.fieldOf("base_item").forGetter(KimchiData::baseItem),
                    Codec.BOOL.optionalFieldOf("aged", false).forGetter(KimchiData::aged),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("spicy_level", 1).forGetter(KimchiData::spicyLevel),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("spicy_duration", 30).forGetter(KimchiData::spicyDurationSeconds)
            ).apply(inst, KimchiData::new)
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, KimchiData> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, KimchiData::baseItem,
            ByteBufCodecs.BOOL, KimchiData::aged,
            ByteBufCodecs.VAR_INT, KimchiData::spicyLevel,
            ByteBufCodecs.VAR_INT, KimchiData::spicyDurationSeconds,
            KimchiData::new
    );

    public Item resolveBaseItem() {
        return BuiltInRegistries.ITEM.getOptional(baseItem)
                .filter(item -> item != Items.AIR)
                .orElse(Items.CARROT);
    }
}
