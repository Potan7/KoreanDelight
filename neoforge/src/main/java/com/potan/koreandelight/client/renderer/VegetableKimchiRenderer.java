package com.potan.koreandelight.client.renderer;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.potan.koreandelight.item.KimchiData;
import com.potan.koreandelight.item.ModDataComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Renders generic vegetable kimchi items using a dynamically seasoned version of the base vegetable's sprite.
 */
public class VegetableKimchiRenderer extends BlockEntityWithoutLevelRenderer {
    private static @Nullable VegetableKimchiRenderer instance;

    private record TextureKey(ResourceLocation spriteId, boolean aged) {
    }

    private record CachedSprite(ResourceLocation textureId, int size, boolean[] opaque) {
        boolean isOpaque(int x, int y) {
            if (x < 0 || y < 0 || x >= size || y >= size) {
                return false;
            }
            return opaque[y * size + x];
        }
    }

    private static final Map<TextureKey, CachedSprite> CACHE = new HashMap<>();

    private VegetableKimchiRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static VegetableKimchiRenderer getInstance() {
        if (instance == null) {
            instance = new VegetableKimchiRenderer();
        }
        return instance;
    }

    public static void clearCache() {
        Minecraft minecraft = Minecraft.getInstance();
        for (CachedSprite sprite : CACHE.values()) {
            minecraft.getTextureManager().release(sprite.textureId());
        }
        CACHE.clear();
    }

    @Override
    public void renderByItem(
            ItemStack stack,
            ItemDisplayContext context,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int combinedLight,
            int combinedOverlay
    ) {
        KimchiData data = stack.get(ModDataComponents.KIMCHI_DATA.get());
        Item baseItem = data != null ? data.resolveBaseItem() : Items.CARROT;
        boolean aged = data != null && data.aged();
        ItemStack baseStack = new ItemStack(baseItem);

        Minecraft minecraft = Minecraft.getInstance();
        ItemRenderer itemRenderer = minecraft.getItemRenderer();
        BakedModel baseModel = itemRenderer.getModel(baseStack, null, null, 0);

        if (!baseModel.isGui3d()) {
            ResourceLocation spriteId = baseModel.getParticleIcon().contents().name();
            CachedSprite seasoned = getOrCreateSeasonedSprite(minecraft, spriteId, aged);
            if (seasoned != null) {
                renderSprite(seasoned, context, poseStack, bufferSource, combinedLight, combinedOverlay);
                return;
            }
        }

        renderTintedFallback(itemRenderer, baseModel, baseStack, aged, poseStack, bufferSource, combinedLight, combinedOverlay);
    }

    private static @Nullable CachedSprite getOrCreateSeasonedSprite(Minecraft minecraft, ResourceLocation spriteId, boolean aged) {
        TextureKey key = new TextureKey(spriteId, aged);
        if (CACHE.containsKey(key)) {
            return CACHE.get(key);
        }
        ResourceLocation texturePath = ResourceLocation.fromNamespaceAndPath(
                spriteId.getNamespace(),
                "textures/" + spriteId.getPath() + ".png"
        );
        Optional<Resource> resource = minecraft.getResourceManager().getResource(texturePath);
        if (resource.isEmpty()) {
            CACHE.put(key, null);
            return null;
        }
        try (InputStream stream = resource.get().open(); NativeImage src = NativeImage.read(stream)) {
            int size = Math.min(src.getWidth(), src.getHeight());
            if (size <= 0) {
                CACHE.put(key, null);
                return null;
            }
            NativeImage dest = new NativeImage(NativeImage.Format.RGBA, size, size, false);
            boolean[] opaque = new boolean[size * size];
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int abgr = src.getPixelRGBA(x, y);
                    int a = (abgr >>> 24) & 0xFF;
                    if (a < 16) {
                        dest.setPixelRGBA(x, y, 0);
                        continue;
                    }
                    opaque[y * size + x] = true;
                    dest.setPixelRGBA(x, y, seasonPixel(abgr, x, y, aged));
                }
            }
            ResourceLocation dynId = minecraft.getTextureManager().register("koreandelight_kimchi", new DynamicTexture(dest));
            CachedSprite cached = new CachedSprite(dynId, size, opaque);
            CACHE.put(key, cached);
            return cached;
        } catch (IOException e) {
            CACHE.put(key, null);
            return null;
        }
    }

    private static int seasonPixel(int abgr, int x, int y, boolean aged) {
        int r = abgr & 0xFF;
        int g = (abgr >>> 8) & 0xFF;
        int b = (abgr >>> 16) & 0xFF;
        int a = (abgr >>> 24) & 0xFF;

        float lum = (0.299F * r + 0.587F * g + 0.114F * b) / 255.0F;
        float outR;
        float outG;
        float outB;
        if (lum < 0.20F) {
            // Preserve dark silhouettes with a subtle crimson border shift.
            outR = r * 0.72F + (aged ? 34.0F : 46.0F);
            outG = g * 0.55F;
            outB = b * 0.55F;
        } else {
            float targetR = aged ? 168.0F : 225.0F;
            float targetG = aged ? 48.0F : 58.0F;
            float targetB = aged ? 26.0F : 34.0F;
            float mix = aged ? 0.68F : 0.58F;
            float shade = 0.65F + 0.45F * lum;
            if (aged) {
                shade *= 0.88F;
            }
            outR = Mth.lerp(mix, r, targetR * shade);
            outG = Mth.lerp(mix, g, targetG * shade);
            outB = Mth.lerp(mix, b, targetB * shade);

            int hash = (x * 73856093 ^ y * 19349663) & 0xFF;
            if (hash < 38) {
                // Sparse chili-flake speckles across interior pixels.
                outR = Math.min(255.0F, outR * 1.15F + 18.0F);
                outG *= 0.45F;
                outB *= 0.45F;
            }
        }
        int ir = Mth.clamp(Math.round(outR), 0, 255);
        int ig = Mth.clamp(Math.round(outG), 0, 255);
        int ib = Mth.clamp(Math.round(outB), 0, 255);
        return (a << 24) | (ib << 16) | (ig << 8) | ir;
    }

    private static void renderSprite(
            CachedSprite sprite,
            ItemDisplayContext context,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int light,
            int overlay
    ) {
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(sprite.textureId()));
        PoseStack.Pose pose = poseStack.last();
        Matrix4f matrix = pose.pose();

        if (context == ItemDisplayContext.GUI) {
            float z = 0.5F;
            emitQuad(consumer, matrix, pose, 0.0F, 0.0F, z, 1.0F, 0.0F, z, 1.0F, 1.0F, z, 0.0F, 1.0F, z,
                    0.0F, 1.0F, 1.0F, 0.0F, 0, 0, 1, light, overlay);
            return;
        }

        float zFront = 0.53125F;
        float zBack = 0.46875F;
        emitQuad(consumer, matrix, pose, 0.0F, 0.0F, zFront, 1.0F, 0.0F, zFront, 1.0F, 1.0F, zFront, 0.0F, 1.0F, zFront,
                0.0F, 1.0F, 1.0F, 0.0F, 0, 0, 1, light, overlay);
        emitQuad(consumer, matrix, pose, 0.0F, 1.0F, zBack, 1.0F, 1.0F, zBack, 1.0F, 0.0F, zBack, 0.0F, 0.0F, zBack,
                0.0F, 0.0F, 1.0F, 1.0F, 0, 0, -1, light, overlay);

        int size = sprite.size();
        float step = 1.0F / size;
        for (int py = 0; py < size; py++) {
            float yTop = 1.0F - py * step;
            float yBot = 1.0F - (py + 1) * step;
            float v0 = py * step;
            float v1 = (py + 1) * step;
            for (int px = 0; px < size; px++) {
                if (!sprite.isOpaque(px, py)) {
                    continue;
                }
                float x0 = px * step;
                float x1 = (px + 1) * step;
                float u0 = px * step;
                float u1 = (px + 1) * step;
                if (!sprite.isOpaque(px - 1, py)) {
                    emitQuad(consumer, matrix, pose, x0, yBot, zBack, x0, yBot, zFront, x0, yTop, zFront, x0, yTop, zBack,
                            u0, v1, u1, v0, -1, 0, 0, light, overlay);
                }
                if (!sprite.isOpaque(px + 1, py)) {
                    emitQuad(consumer, matrix, pose, x1, yTop, zBack, x1, yTop, zFront, x1, yBot, zFront, x1, yBot, zBack,
                            u0, v0, u1, v1, 1, 0, 0, light, overlay);
                }
                if (!sprite.isOpaque(px, py - 1)) {
                    emitQuad(consumer, matrix, pose, x0, yTop, zBack, x0, yTop, zFront, x1, yTop, zFront, x1, yTop, zBack,
                            u0, v0, u1, v1, 0, 1, 0, light, overlay);
                }
                if (!sprite.isOpaque(px, py + 1)) {
                    emitQuad(consumer, matrix, pose, x0, yBot, zBack, x1, yBot, zBack, x1, yBot, zFront, x0, yBot, zFront,
                            u0, v0, u1, v1, 0, -1, 0, light, overlay);
                }
            }
        }
    }

    private static void emitQuad(
            VertexConsumer consumer,
            Matrix4f matrix,
            PoseStack.Pose pose,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float uA, float vA, float uB, float vB,
            float nx, float ny, float nz,
            int light,
            int overlay
    ) {
        consumer.addVertex(matrix, x0, y0, z0).setColor(255, 255, 255, 255).setUv(uA, vA).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        consumer.addVertex(matrix, x1, y1, z1).setColor(255, 255, 255, 255).setUv(uB, vA).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        consumer.addVertex(matrix, x2, y2, z2).setColor(255, 255, 255, 255).setUv(uB, vB).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        consumer.addVertex(matrix, x3, y3, z3).setColor(255, 255, 255, 255).setUv(uA, vB).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }

    private static void renderTintedFallback(
            ItemRenderer itemRenderer,
            BakedModel model,
            ItemStack baseStack,
            boolean aged,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int light,
            int overlay
    ) {
        VertexConsumer base = bufferSource.getBuffer(RenderType.cutout());
        VertexConsumer tinted = new TintingVertexConsumer(
                base,
                aged ? 190 : 245,
                aged ? 95 : 120,
                aged ? 75 : 95
        );
        itemRenderer.renderModelLists(model, baseStack, light, overlay, poseStack, tinted);
    }

    private static final class TintingVertexConsumer implements VertexConsumer {
        private final VertexConsumer delegate;
        private final int r;
        private final int g;
        private final int b;

        TintingVertexConsumer(VertexConsumer delegate, int r, int g, int b) {
            this.delegate = delegate;
            this.r = r;
            this.g = g;
            this.b = b;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            delegate.setColor(red * r / 255, green * g / 255, blue * b / 255, alpha);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float normalX, float normalY, float normalZ) {
            delegate.setNormal(normalX, normalY, normalZ);
            return this;
        }
    }
}
