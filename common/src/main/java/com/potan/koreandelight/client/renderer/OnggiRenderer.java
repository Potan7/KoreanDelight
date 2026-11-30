package com.potan.koreandelight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.potan.koreandelight.block.ModBlocks;
import com.potan.koreandelight.block.blockentity.OnggiBlockEntity;
import com.potan.koreandelight.block.custom.OnggiBlock;
import com.potan.koreandelight.fluid.ModFluids;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import org.joml.Matrix4f;

import java.util.function.Function;

/**
 * 옹기 블록 엔티티의 렌더러입니다.
 * 뚜껑이 열려 있을 때 옹기 내부의 아이템 및 액체 표면을 렌더링합니다.
 */
public class OnggiRenderer implements BlockEntityRenderer<OnggiBlockEntity> {
    private static final ResourceLocation WATER_STILL = ResourceLocation.withDefaultNamespace("block/water_still");
    private static final ResourceLocation LAVA_STILL = ResourceLocation.withDefaultNamespace("block/lava_still");

    private final ItemRenderer itemRenderer;

    // 4개 슬롯 아이템 분산 배치 오프셋 (X, Z)
    private static final float[][] ITEM_OFFSETS = {
            {-0.13F, -0.13F},
            {0.13F, -0.13F},
            {-0.13F, 0.13F},
            {0.13F, 0.13F}
    };

    public OnggiRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(OnggiBlockEntity blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int combinedLight, int combinedOverlay) {
        BlockState state = blockEntity.getBlockState();

        // 뚜껑이 닫혀 있을 때는 내부 렌더링을 완전히 생략합니다.
        if (state.hasProperty(OnggiBlock.HAS_LID) && state.getValue(OnggiBlock.HAS_LID)) {
            return;
        }

        Fluid storedFluid = blockEntity.getStoredFluid();
        int fluidAmount = blockEntity.getStoredFluidAmount();
        float fluidY = 0.15F; // 기본 바닥 높이

        // 1. 유체(액체) 표면 렌더링
        if (storedFluid != Fluids.EMPTY && fluidAmount > 0) {
            float minFluidY = 0.15F;
            float maxFluidY = 0.82F;
            float fillRatio = Math.min(1.0F, (float) fluidAmount / OnggiBlockEntity.TANK_CAPACITY);
            fluidY = minFluidY + fillRatio * (maxFluidY - minFluidY);

            renderFluidSurface(storedFluid, fluidY, poseStack, bufferSource, combinedLight, combinedOverlay);
        }

        // 2. 아이템 3D 렌더링
        float itemBaseY = (storedFluid != Fluids.EMPTY && fluidAmount > 0) ? (fluidY + 0.02F) : 0.15F;

        // A single block item fills the jar, scaling subtly with stack count.
        for (int i = 0; i < OnggiBlockEntity.INGREDIENT_SLOTS; i++) {
            ItemStack stack = blockEntity.getInventory().getItem(i);
            if (stack.getItem() instanceof BlockItem) {
                renderFilledBlock(stack, poseStack, bufferSource, combinedLight, combinedOverlay);
                return;
            }
        }
        // 재료 슬롯(0..3)의 아이템들을 수량에 따라 층별로 분산 렌더링
        for (int i = 0; i < OnggiBlockEntity.INGREDIENT_SLOTS; i++) {
            ItemStack ingredientStack = blockEntity.getInventory().getItem(i);
            if (!ingredientStack.isEmpty()) {
                float ox = ITEM_OFFSETS[i][0];
                float oz = ITEM_OFFSETS[i][1];
                float baseRot = (i * 57.0F + (blockEntity.getBlockPos().getX() * 31 + blockEntity.getBlockPos().getZ() * 17)) % 360.0F;
                int layers = Math.min(4, (ingredientStack.getCount() + 1) / 2);

                for (int layer = 0; layer < layers; layer++) {
                    poseStack.pushPose();
                    poseStack.translate(0.5F + ox, itemBaseY + 0.02F + layer * 0.045F, 0.5F + oz);
                    poseStack.scale(0.32F, 0.32F, 0.32F);
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                    poseStack.mulPose(Axis.ZP.rotationDegrees((baseRot + layer * 23.0F) % 360.0F));
                    this.itemRenderer.renderStatic(ingredientStack, ItemDisplayContext.FIXED, combinedLight, combinedOverlay, poseStack, bufferSource, blockEntity.getLevel(), i * 4 + layer);
                    poseStack.popPose();
                }
            }
        }
    }

    private void renderFilledBlock(ItemStack stack, PoseStack poseStack, MultiBufferSource bufferSource, int light, int overlay) {
        BlockState state = ((BlockItem) stack.getItem()).getBlock().defaultBlockState();
        boolean isMeju = state.is(ModBlocks.MEJU_BLOCK.get()) || state.is(ModBlocks.FERMENTED_MEJU_BLOCK.get());
        int maxStack = OnggiBlockEntity.isMejuItem(stack) ? OnggiBlockEntity.MAX_MEJU_STACK : OnggiBlockEntity.MAX_INGREDIENT_STACK;
        float countRatio = Math.min(stack.getCount(), maxStack) / (float) maxStack;
        float xzScale = isMeju ? (1.10F + 0.15F * countRatio) : (0.55F + 0.10F * countRatio);
        float yScale = isMeju ? (0.95F + 0.35F * countRatio) : (0.55F + 0.35F * countRatio);
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.13F, 0.5F);
        // Meju's model is half a block wide; compensate to fill the interior.
        poseStack.scale(xzScale, yScale, xzScale);
        poseStack.translate(-0.5F, 0.0F, -0.5F);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, poseStack, bufferSource, light, overlay);
        poseStack.popPose();
    }

    private void renderFluidSurface(Fluid fluid, float yLevel, PoseStack poseStack, MultiBufferSource bufferSource, int combinedLight, int combinedOverlay) {
        Function<ResourceLocation, TextureAtlasSprite> atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        ResourceLocation textureLocation = WATER_STILL;
        float r = 0.25F, g = 0.46F, b = 0.89F, a = 0.80F; // 기본 물 색상

        if (fluid.isSame(ModFluids.SOURCE_SOY_SAUCE.get()) || fluid.isSame(ModFluids.FLOWING_SOY_SAUCE.get())) {
            textureLocation = WATER_STILL;
            r = 65.0F / 255.0F;
            g = 32.0F / 255.0F;
            b = 16.0F / 255.0F;
            a = 0.95F;
        } else if (fluid.isSame(ModFluids.SOURCE_FISH_SAUCE.get()) || fluid.isSame(ModFluids.FLOWING_FISH_SAUCE.get())) {
            textureLocation = WATER_STILL;
            r = 0.65F;
            g = 0.34F;
            b = 0.12F;
            a = 0.90F;
        } else if (fluid.isSame(Fluids.LAVA)) {
            textureLocation = LAVA_STILL;
            r = 1.0F;
            g = 1.0F;
            b = 1.0F;
            a = 1.0F;
        } else if (fluid.isSame(Fluids.WATER)) {
            textureLocation = WATER_STILL;
            r = 0.25F;
            g = 0.46F;
            b = 0.89F;
            a = 0.80F;
        } else {
            IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid);
            ResourceLocation still = extensions.getStillTexture();
            if (still != null) {
                textureLocation = still;
            }
            int tint = extensions.getTintColor();
            float alpha = ((tint >>> 24) & 0xFF) / 255.0F;
            r = ((tint >>> 16) & 0xFF) / 255.0F;
            g = ((tint >>> 8) & 0xFF) / 255.0F;
            b = (tint & 0xFF) / 255.0F;
            a = alpha > 0.0F ? Math.max(alpha, 0.85F) : 0.90F;
        }

        TextureAtlasSprite sprite = atlas.apply(textureLocation);
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose pose = poseStack.last();
        Matrix4f matrix = pose.pose();

        float x0 = 0.13F;
        float x1 = 0.87F;
        float z0 = 0.13F;
        float z1 = 0.87F;

        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();

        // 윗면 (Top)
        consumer.addVertex(matrix, x0, yLevel, z0).setColor(r, g, b, a).setUv(u0, v0).setOverlay(combinedOverlay).setLight(combinedLight).setNormal(pose, 0, 1, 0);
        consumer.addVertex(matrix, x0, yLevel, z1).setColor(r, g, b, a).setUv(u0, v1).setOverlay(combinedOverlay).setLight(combinedLight).setNormal(pose, 0, 1, 0);
        consumer.addVertex(matrix, x1, yLevel, z1).setColor(r, g, b, a).setUv(u1, v1).setOverlay(combinedOverlay).setLight(combinedLight).setNormal(pose, 0, 1, 0);
        consumer.addVertex(matrix, x1, yLevel, z0).setColor(r, g, b, a).setUv(u1, v0).setOverlay(combinedOverlay).setLight(combinedLight).setNormal(pose, 0, 1, 0);

        // 아랫면 (Bottom)
        consumer.addVertex(matrix, x1, yLevel, z0).setColor(r, g, b, a).setUv(u1, v0).setOverlay(combinedOverlay).setLight(combinedLight).setNormal(pose, 0, -1, 0);
        consumer.addVertex(matrix, x1, yLevel, z1).setColor(r, g, b, a).setUv(u1, v1).setOverlay(combinedOverlay).setLight(combinedLight).setNormal(pose, 0, -1, 0);
        consumer.addVertex(matrix, x0, yLevel, z1).setColor(r, g, b, a).setUv(u0, v1).setOverlay(combinedOverlay).setLight(combinedLight).setNormal(pose, 0, -1, 0);
        consumer.addVertex(matrix, x0, yLevel, z0).setColor(r, g, b, a).setUv(u0, v0).setOverlay(combinedOverlay).setLight(combinedLight).setNormal(pose, 0, -1, 0);
    }
}
