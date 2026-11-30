package com.potan.koreandelight.block;

import com.potan.koreandelight.block.custom.KimjangBasinBlock;
import com.potan.koreandelight.block.custom.MejuBaseBlock;
import com.potan.koreandelight.block.custom.MejuBlock;
import com.potan.koreandelight.block.custom.OnggiBlock;
import com.potan.koreandelight.block.custom.RiceBowlBlock;
import com.potan.koreandelight.fluid.ModFluids;
import com.potan.koreandelight.platform.RegistrationProvider;
import com.potan.koreandelight.platform.Services;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

import java.util.function.Supplier;

public class ModBlocks {
    public static final RegistrationProvider<Block> BLOCKS = Services.PLATFORM.getProvider(Registries.BLOCK);

    public static final Supplier<Block> RICE_BOWL = BLOCKS.register("rice_bowl",
            () -> new RiceBowlBlock(BlockBehaviour.Properties.of().noOcclusion().strength(0.2F).sound(SoundType.DECORATED_POT)));
    public static final Supplier<Block> COOKED_RICE_BOWL = BLOCKS.register("cooked_rice_bowl",
            () -> new RiceBowlBlock(BlockBehaviour.Properties.of().noOcclusion().strength(0.2F).sound(SoundType.DECORATED_POT),
                    RiceBowlBlock.DEFAULT_SHAPE, RiceBowlBlock.DISH_SERVINGS));

    // 간장 액체 블록
    public static final Supplier<LiquidBlock> SOY_SAUCE_BLOCK = BLOCKS.register(
            "soy_sauce_block",
            () -> new com.potan.koreandelight.block.custom.ModLiquidBlock(
                    ModFluids.SOURCE_SOY_SAUCE.get(),
                    BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.WATER).noLootTable()
            )
    );

    // 액젓 액체 블록
    public static final Supplier<LiquidBlock> FISH_SAUCE_BLOCK = BLOCKS.register(
            "fish_sauce_block",
            () -> new com.potan.koreandelight.block.custom.ModLiquidBlock(
                    ModFluids.SOURCE_FISH_SAUCE.get(),
                    BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.WATER).noLootTable()
            )
    );

    public static final Supplier<Block> MORTAR = BLOCKS.register("mortar",
            () -> new com.potan.koreandelight.block.custom.MortarBlock(BlockBehaviour.Properties.of().noOcclusion().strength(2.0F).sound(SoundType.STONE)));

    public static final Supplier<Block> KIMJANG_BASIN = BLOCKS.register("kimjang_basin",
            () -> new KimjangBasinBlock(BlockBehaviour.Properties.of().noOcclusion().strength(0.8F)
                    .sound(SoundType.BAMBOO_WOOD).pushReaction(PushReaction.BLOCK)));

    // 옹기 블록
    public static final Supplier<Block> ONGGI_BLOCK = BLOCKS.register(
            "onggi_block",
            () -> new OnggiBlock(BlockBehaviour.Properties.of().noOcclusion().strength(0.5f))
    );

    // 메주 블록
    public static final Supplier<Block> MEJU_BLOCK = BLOCKS.register(
            "meju_block",
            () -> new MejuBlock(BlockBehaviour.Properties.of().noOcclusion().strength(0.2f))
    );

    // 발효된 메주 블록
    public static final Supplier<Block> FERMENTED_MEJU_BLOCK = BLOCKS.register(
            "fermented_meju_block",
            () -> new MejuBaseBlock(BlockBehaviour.Properties.of().noOcclusion().strength(0.2f))
    );

    // 된장 블록
    public static final Supplier<Block> DOENJANG_BLOCK = BLOCKS.register(
            "doenjang_block",
            () -> new Block(BlockBehaviour.Properties.of().noOcclusion().strength(0.5f))
    );

    public static void init() {
        ModCropBlocks.init();
    }
}
