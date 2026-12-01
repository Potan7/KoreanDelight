package com.potan.koreandelight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.potan.koreandelight.block.blockentity.OnggiBlockEntity;
import com.potan.koreandelight.block.custom.OnggiBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;

/**
 * 옹기 블록 엔티티의 렌더러입니다.
 * 뚜껑이 열려 있을 때 옹기 내부에 담긴 모든 아이템과 유체를 동적 레이아웃으로 렌더링합니다.
 */
public class OnggiRenderer implements BlockEntityRenderer<OnggiBlockEntity> {
    private static final ResourceLocation WATER_STILL = ResourceLocation.withDefaultNamespace("block/water_still");

    // 옹기 모델(onggi_block.json) 내부 공간: X/Z [2..14]/16 (0.125..0.875), Y [2..14]/16 (0.125..0.875)
    private static final float INTERIOR_FLOOR_Y = 0.132F;
    private static final float INTERIOR_RIM_Y = 0.85F;
    private static final float MAX_STACK_HEIGHT = INTERIOR_RIM_Y - INTERIOR_FLOOR_Y;

    private static final float FLUID_MIN_Y = 0.16F;
    private static final float FLUID_MAX_Y = 0.82F;
    private static final float FLUID_MIN_XZ = 0.132F;
    private static final float FLUID_MAX_XZ = 0.868F;

    // 1개 단독 적재 시 중앙을 꽉 채우는 크기
    private static final float FLAT_SINGLE_SCALE = 0.60F;
    private static final float FLAT_SINGLE_HALF_HEIGHT = 0.020F;
    private static final float SINGLE_BLOCK_TARGET_WIDTH = 0.62F;
    private static final float SINGLE_BLOCK_TARGET_HEIGHT = 0.70F;

    // 2개 이상 적재 시 4분할(2x2) 적층 크기 (수량이 늘어도 크기 변화 없이 위로 쌓임)
    private static final float FLAT_GRID_SCALE = 0.36F;
    private static final float FLAT_GRID_HALF_HEIGHT = 0.014F;
    private static final float FLAT_GRID_VISUAL_HEIGHT = 0.028F;
    private static final float FLAT_GRID_STEP_Y = 0.048F;
    private static final float GRID_BLOCK_TARGET_WIDTH = 0.30F;
    private static final float GRID_BLOCK_TARGET_HEIGHT = 0.54F;
    private static final float BLOCK_LAYER_GAP_Y = 0.006F;

    private static final float FLAT_JITTER_RANGE = 0.012F;
    private static final float BLOCK_JITTER_RANGE = 0.006F;
    private static final int COLUMN_COUNT = 4;

    // 옹기 내부 4분할 적층 컬럼 오프셋 (인접 블록 겹침 방지 및 대각선 균형 배치)
    private static final float[][] COLUMN_OFFSETS = {
            {-0.172F, -0.172F},
            { 0.172F,  0.172F},
            { 0.172F, -0.172F},
            {-0.172F,  0.172F}
    };

    private record ModelMetrics(boolean flat, float visWidth, float visHeight, float bottomOffsetY) {
    }

    private final ItemRenderer itemRenderer;
    private final Map<BakedModel, ModelMetrics> modelMetricsCache = new WeakHashMap<>();

    // 렌더 스레드 전용 재사용 버퍼 (프레임당 힙 할당 방지)
    private final float[] columnHeights = new float[COLUMN_COUNT];
    private final float[] columnTopFullHeight = new float[COLUMN_COUNT];
    private final float[] columnTopStep = new float[COLUMN_COUNT];
    private final int[] columnLayerCounts = new int[COLUMN_COUNT];
    private final ModelMetrics[] slotMetrics = new ModelMetrics[OnggiBlockEntity.INGREDIENT_SLOTS];

    public OnggiRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(
            OnggiBlockEntity blockEntity,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int combinedLight,
            int combinedOverlay
    ) {
        BlockState state = blockEntity.getBlockState();

        // 뚜껑이 닫혀 있을 때는 내부 렌더링을 생략합니다.
        if (state.hasProperty(OnggiBlock.HAS_LID) && state.getValue(OnggiBlock.HAS_LID)) {
            return;
        }

        Level level = blockEntity.getLevel();
        BlockPos pos = blockEntity.getBlockPos();

        // 1. 옹기 내부의 모든 아이템을 1개 중앙/2개+ 4분할 동적 레이아웃으로 적층 렌더링
        boolean hasItems = renderStackedItems(blockEntity.getInventory(), level, pos, poseStack, bufferSource, combinedLight, combinedOverlay);

        // 2. 유체(액체) 표면 렌더링 (모든 바닐라/모드 유체 공통 처리)
        Fluid storedFluid = blockEntity.getStoredFluid();
        int fluidAmount = blockEntity.getStoredFluidAmount();
        if (storedFluid != Fluids.EMPTY && fluidAmount > 0) {
            float fillRatio = computeFluidFillRatio(fluidAmount);
            float fluidY = FLUID_MIN_Y + fillRatio * (FLUID_MAX_Y - FLUID_MIN_Y);
            renderFluidSurface(storedFluid, fluidY, hasItems, level, pos, poseStack, bufferSource, combinedLight, combinedOverlay);
        }
    }

    private static float computeFluidFillRatio(int fluidAmount) {
        int firstBucket = OnggiBlockEntity.BUCKET_VOLUME;
        if (fluidAmount <= firstBucket) {
            return 0.5F * ((float) fluidAmount / firstBucket);
        }
        int remainingCapacity = Math.max(1, OnggiBlockEntity.TANK_CAPACITY - firstBucket);
        return 0.5F + 0.5F * Math.min(1.0F, (float) (fluidAmount - firstBucket) / remainingCapacity);
    }

    private boolean renderStackedItems(
            SimpleContainer inventory,
            @Nullable Level level,
            BlockPos pos,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int combinedLight,
            int combinedOverlay
    ) {
        int totalItems = 0;
        int singleSlot = -1;

        for (int slot = 0; slot < OnggiBlockEntity.INGREDIENT_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) {
                slotMetrics[slot] = null;
                continue;
            }
            slotMetrics[slot] = measureModel(stack, level);
            totalItems += stack.getCount();
            singleSlot = slot;
        }

        if (totalItems == 0) {
            return false;
        }

        int posSeed = pos.getX() * 31 + pos.getZ() * 17 + pos.getY() * 13;

        // 1개만 들어 있을 때는 옹기 중앙을 꽉 채워 크게 표시
        if (totalItems == 1) {
            ItemStack stack = inventory.getItem(singleSlot);
            ModelMetrics m = slotMetrics[singleSlot];
            poseStack.pushPose();
            if (m.flat()) {
                poseStack.translate(0.5F, INTERIOR_FLOOR_Y + FLAT_SINGLE_HALF_HEIGHT, 0.5F);
                poseStack.scale(FLAT_SINGLE_SCALE, FLAT_SINGLE_SCALE, FLAT_SINGLE_SCALE);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                float rotZ = Math.floorMod(posSeed, 4) * 90.0F + (Math.floorMod(posSeed >>> 2, 21) - 10.0F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(rotZ));
            } else {
                float scale = Math.min(SINGLE_BLOCK_TARGET_WIDTH / m.visWidth(), SINGLE_BLOCK_TARGET_HEIGHT / m.visHeight());
                float posY = INTERIOR_FLOOR_Y - m.bottomOffsetY() * scale;
                poseStack.translate(0.5F, posY, 0.5F);
                poseStack.scale(scale, scale, scale);
                float rotY = Math.floorMod(posSeed, 21) - 10.0F;
                poseStack.mulPose(Axis.YP.rotationDegrees(rotY));
            }
            this.itemRenderer.renderStatic(
                    stack,
                    ItemDisplayContext.FIXED,
                    combinedLight,
                    combinedOverlay,
                    poseStack,
                    bufferSource,
                    level,
                    0
            );
            poseStack.popPose();
            return true;
        }

        // 2개 이상: 4분할 컬럼 기반 고정 크기 적층 계산
        Arrays.fill(columnHeights, 0.0F);
        Arrays.fill(columnTopFullHeight, 0.0F);
        Arrays.fill(columnTopStep, 0.0F);

        for (int slot = 0; slot < OnggiBlockEntity.INGREDIENT_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            ModelMetrics m = slotMetrics[slot];
            if (stack.isEmpty() || m == null) {
                continue;
            }
            float step;
            float visualHeight;
            if (m.flat()) {
                step = FLAT_GRID_STEP_Y;
                visualHeight = FLAT_GRID_VISUAL_HEIGHT;
            } else {
                float scale = Math.min(GRID_BLOCK_TARGET_WIDTH / m.visWidth(), GRID_BLOCK_TARGET_HEIGHT / m.visHeight());
                visualHeight = m.visHeight() * scale;
                step = visualHeight + BLOCK_LAYER_GAP_Y;
            }

            int count = stack.getCount();
            for (int c = 0; c < count; c++) {
                int col = shortestColumn(columnHeights);
                columnHeights[col] += step;
                columnTopStep[col] = step;
                columnTopFullHeight[col] = visualHeight;
            }
        }

        // 아이템 자체 크기는 유지하고, 옹기 입구를 넘는 극단적 적층 시에만 층간 간격을 압축
        float yCompression = 1.0F;
        for (int col = 0; col < COLUMN_COUNT; col++) {
            if (columnHeights[col] <= 0.0F) {
                continue;
            }
            float baseBeforeLast = columnHeights[col] - columnTopStep[col];
            float topFull = columnTopFullHeight[col];
            if (baseBeforeLast > 0.0F && baseBeforeLast + topFull > MAX_STACK_HEIGHT) {
                float available = Math.max(0.02F, MAX_STACK_HEIGHT - topFull);
                yCompression = Math.min(yCompression, available / baseBeforeLast);
            }
        }

        // 2패스: 모든 아이템을 4분할 컬럼에 개별 적층 렌더링
        Arrays.fill(columnHeights, 0.0F);
        Arrays.fill(columnLayerCounts, 0);
        int renderIndex = 0;

        for (int slot = 0; slot < OnggiBlockEntity.INGREDIENT_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            ModelMetrics m = slotMetrics[slot];
            if (stack.isEmpty() || m == null) {
                continue;
            }
            float baseStep = m.flat()
                    ? FLAT_GRID_STEP_Y
                    : m.visHeight() * Math.min(GRID_BLOCK_TARGET_WIDTH / m.visWidth(), GRID_BLOCK_TARGET_HEIGHT / m.visHeight()) + BLOCK_LAYER_GAP_Y;
            float step = baseStep * yCompression;
            float blockScale = m.flat()
                    ? FLAT_GRID_SCALE
                    : Math.min(GRID_BLOCK_TARGET_WIDTH / m.visWidth(), GRID_BLOCK_TARGET_HEIGHT / m.visHeight());
            float jitterRange = m.flat() ? FLAT_JITTER_RANGE : BLOCK_JITTER_RANGE;

            int count = stack.getCount();
            for (int c = 0; c < count; c++) {
                int col = shortestColumn(columnHeights);
                int layer = columnLayerCounts[col]++;
                float relativeY = columnHeights[col];
                columnHeights[col] = relativeY + step;

                float baseX = 0.5F + COLUMN_OFFSETS[col][0];
                float baseZ = 0.5F + COLUMN_OFFSETS[col][1];
                int hash = posSeed + col * 37 + layer * 73 + slot * 19;
                float jitterX = ((Math.floorMod(hash, 8) / 7.0F) - 0.5F) * jitterRange;
                float jitterZ = ((Math.floorMod(hash >>> 3, 8) / 7.0F) - 0.5F) * jitterRange;
                float columnFloorY = INTERIOR_FLOOR_Y + col * 0.0015F;

                poseStack.pushPose();
                if (m.flat()) {
                    poseStack.translate(baseX + jitterX, columnFloorY + relativeY + FLAT_GRID_HALF_HEIGHT, baseZ + jitterZ);
                    poseStack.scale(blockScale, blockScale, blockScale);
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                    float rotZ = Math.floorMod(hash, 4) * 90.0F + (Math.floorMod(hash >>> 2, 25) - 12.0F);
                    poseStack.mulPose(Axis.ZP.rotationDegrees(rotZ));
                } else {
                    float layerScale = blockScale * (1.0F - Math.min(layer, 6) * 0.008F);
                    float posY = columnFloorY + relativeY - m.bottomOffsetY() * layerScale;
                    poseStack.translate(baseX + jitterX, posY, baseZ + jitterZ);
                    poseStack.scale(layerScale, layerScale, layerScale);
                    float rotY = ((layer & 1) == 0 ? 1.0F : -1.0F) * (4.0F + Math.floorMod(hash, 6));
                    poseStack.mulPose(Axis.YP.rotationDegrees(rotY));
                }

                this.itemRenderer.renderStatic(
                        stack,
                        ItemDisplayContext.FIXED,
                        combinedLight,
                        combinedOverlay,
                        poseStack,
                        bufferSource,
                        level,
                        renderIndex++
                );
                poseStack.popPose();
            }
        }

        return true;
    }

    private ModelMetrics measureModel(ItemStack stack, @Nullable Level level) {
        BakedModel model = this.itemRenderer.getModel(stack, level, null, 0);
        return modelMetricsCache.computeIfAbsent(model, OnggiRenderer::computeModelMetrics);
    }

    private static ModelMetrics computeModelMetrics(BakedModel model) {
        boolean flat = !model.isGui3d() || (model.isCustomRenderer() && !model.usesBlockLight());
        if (flat) {
            return new ModelMetrics(true, 1.0F, 0.0625F, -0.03125F);
        }

        ItemTransform fixed = model.getTransforms().fixed;
        float fixedScaleX = fixed == ItemTransform.NO_TRANSFORM ? 1.0F : Math.abs(fixed.scale.x());
        float fixedScaleY = fixed == ItemTransform.NO_TRANSFORM ? 1.0F : Math.abs(fixed.scale.y());
        float fixedScaleZ = fixed == ItemTransform.NO_TRANSFORM ? 1.0F : Math.abs(fixed.scale.z());
        if (fixedScaleX <= 1.0E-4F) {
            fixedScaleX = 1.0F;
        }
        if (fixedScaleY <= 1.0E-4F) {
            fixedScaleY = 1.0F;
        }
        if (fixedScaleZ <= 1.0E-4F) {
            fixedScaleZ = 1.0F;
        }
        float fixedTransY = fixed == ItemTransform.NO_TRANSFORM ? 0.0F : fixed.translation.y();

        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        boolean foundVertex = false;

        try {
            RandomSource random = RandomSource.create(42L);
            for (BakedQuad quad : model.getQuads(null, null, random)) {
                int[] verts = quad.getVertices();
                int stride = verts.length / 4;
                if (stride < 3) {
                    continue;
                }
                for (int v = 0; v < 4; v++) {
                    float x = Float.intBitsToFloat(verts[v * stride]);
                    float y = Float.intBitsToFloat(verts[v * stride + 1]);
                    float z = Float.intBitsToFloat(verts[v * stride + 2]);
                    if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) {
                        continue;
                    }
                    minX = Math.min(minX, x);
                    minY = Math.min(minY, y);
                    minZ = Math.min(minZ, z);
                    maxX = Math.max(maxX, x);
                    maxY = Math.max(maxY, y);
                    maxZ = Math.max(maxZ, z);
                    foundVertex = true;
                }
            }
            for (Direction dir : Direction.values()) {
                List<BakedQuad> quads = model.getQuads(null, dir, RandomSource.create(42L));
                for (BakedQuad quad : quads) {
                    int[] verts = quad.getVertices();
                    int stride = verts.length / 4;
                    if (stride < 3) {
                        continue;
                    }
                    for (int v = 0; v < 4; v++) {
                        float x = Float.intBitsToFloat(verts[v * stride]);
                        float y = Float.intBitsToFloat(verts[v * stride + 1]);
                        float z = Float.intBitsToFloat(verts[v * stride + 2]);
                        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) {
                            continue;
                        }
                        minX = Math.min(minX, x);
                        minY = Math.min(minY, y);
                        minZ = Math.min(minZ, z);
                        maxX = Math.max(maxX, x);
                        maxY = Math.max(maxY, y);
                        maxZ = Math.max(maxZ, z);
                        foundVertex = true;
                    }
                }
            }
        } catch (RuntimeException ignored) {
            foundVertex = false;
        }

        if (!foundVertex) {
            minX = 0.0F;
            minY = 0.0F;
            minZ = 0.0F;
            maxX = 1.0F;
            maxY = 1.0F;
            maxZ = 1.0F;
        }

        float rawWidth = Math.max(maxX - minX, maxZ - minZ);
        float rawHeight = maxY - minY;
        float visWidth = Math.max(0.16F, rawWidth * Math.max(fixedScaleX, fixedScaleZ));
        float visHeight = Math.max(0.12F, rawHeight * fixedScaleY);
        float bottomOffsetY = fixedTransY + (minY - 0.5F) * fixedScaleY;
        return new ModelMetrics(false, visWidth, visHeight, bottomOffsetY);
    }

    private static int shortestColumn(float[] heights) {
        int best = 0;
        float bestHeight = heights[0];
        for (int i = 1; i < heights.length; i++) {
            if (heights[i] + 1.0E-4F < bestHeight) {
                bestHeight = heights[i];
                best = i;
            }
        }
        return best;
    }

    private void renderFluidSurface(
            Fluid fluid,
            float yLevel,
            boolean hasItems,
            @Nullable Level level,
            BlockPos pos,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int combinedLight,
            int combinedOverlay
    ) {
        IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid);
        FluidState fluidState = fluid.defaultFluidState();

        ResourceLocation textureLocation = level != null
                ? extensions.getStillTexture(fluidState, level, pos)
                : extensions.getStillTexture();
        if (textureLocation == null) {
            textureLocation = extensions.getStillTexture();
        }
        if (textureLocation == null) {
            textureLocation = WATER_STILL;
        }

        int tint = level != null
                ? extensions.getTintColor(fluidState, level, pos)
                : extensions.getTintColor();

        int rawAlpha = (tint >>> 24) & 0xFF;
        float r;
        float g;
        float b;
        if (tint == 0) {
            r = 1.0F;
            g = 1.0F;
            b = 1.0F;
        } else {
            r = ((tint >>> 16) & 0xFF) / 255.0F;
            g = ((tint >>> 8) & 0xFF) / 255.0F;
            b = (tint & 0xFF) / 255.0F;
        }

        int fluidLightLevel = fluid.getFluidType().getLightLevel();
        float a;
        if (rawAlpha == 0) {
            a = hasItems ? 0.72F : 0.85F;
        } else if (rawAlpha == 255 && fluidLightLevel == 0) {
            // 바닐라 물 등 알파가 255로 반환되는 비발광 유체는 내부 아이템이 비쳐 보이도록 반투명 처리
            a = hasItems ? 0.70F : 0.82F;
        } else {
            float parsedAlpha = rawAlpha / 255.0F;
            a = (hasItems && fluidLightLevel == 0) ? Math.min(parsedAlpha, 0.78F) : parsedAlpha;
        }

        int blockLight = Math.max(LightTexture.block(combinedLight), fluidLightLevel);
        int fluidLight = LightTexture.pack(blockLight, LightTexture.sky(combinedLight));

        Function<ResourceLocation, TextureAtlasSprite> atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        TextureAtlasSprite sprite = atlas.apply(textureLocation);
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose pose = poseStack.last();
        Matrix4f matrix = pose.pose();

        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();

        // entityTranslucent은 양면(NO_CULL)으로 렌더되므로 단일 윗면 쿼드만 그려 동일 평면 Z-fighting을 방지
        consumer.addVertex(matrix, FLUID_MIN_XZ, yLevel, FLUID_MIN_XZ).setColor(r, g, b, a).setUv(u0, v0).setOverlay(combinedOverlay).setLight(fluidLight).setNormal(pose, 0, 1, 0);
        consumer.addVertex(matrix, FLUID_MIN_XZ, yLevel, FLUID_MAX_XZ).setColor(r, g, b, a).setUv(u0, v1).setOverlay(combinedOverlay).setLight(fluidLight).setNormal(pose, 0, 1, 0);
        consumer.addVertex(matrix, FLUID_MAX_XZ, yLevel, FLUID_MAX_XZ).setColor(r, g, b, a).setUv(u1, v1).setOverlay(combinedOverlay).setLight(fluidLight).setNormal(pose, 0, 1, 0);
        consumer.addVertex(matrix, FLUID_MAX_XZ, yLevel, FLUID_MIN_XZ).setColor(r, g, b, a).setUv(u1, v0).setOverlay(combinedOverlay).setLight(fluidLight).setNormal(pose, 0, 1, 0);
    }
}
