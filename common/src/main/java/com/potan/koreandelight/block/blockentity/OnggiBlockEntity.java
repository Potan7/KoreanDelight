package com.potan.koreandelight.block.blockentity;

import com.potan.koreandelight.block.ModBlockEntityTypes;
import com.potan.koreandelight.block.custom.OnggiBlock;
import com.potan.koreandelight.fluid.ModFluids;
import com.potan.koreandelight.item.FluidBottleItem;
import com.potan.koreandelight.item.KimchiData;
import com.potan.koreandelight.item.ModDataComponents;
import com.potan.koreandelight.item.ModFoodItems;
import com.potan.koreandelight.item.ModFoodProperties;
import com.potan.koreandelight.item.ModItems;
import com.potan.koreandelight.item.VegetableKimchiItem;
import com.potan.koreandelight.mobeffect.ModEffects;
import com.potan.koreandelight.recipe.FermentationRecipe;
import com.potan.koreandelight.recipe.FluidStackData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MilkBucketItem;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public class OnggiBlockEntity extends BlockEntity {
    public static final int INGREDIENT_SLOTS = 4;
    public static final int TOTAL_SLOTS = INGREDIENT_SLOTS;
    public static final int MAX_INGREDIENT_STACK = 4;
    public static final int BUCKET_VOLUME = 1000;
    public static final int BOTTLE_VOLUME = 250;
    public static final int TANK_CAPACITY = 16 * BUCKET_VOLUME;

    public record FluidInteraction(ItemStack resultItem, SoundEvent sound) {
    }

    private final SimpleContainer inventory = new SimpleContainer(TOTAL_SLOTS) {
        @Override
        public int getMaxStackSize() {
            return MAX_INGREDIENT_STACK;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            if (!suppressInventoryUpdates) {
                fermentation.invalidate();
                syncChanged();
            }
        }
    };

    // 멀티로더 공통 모듈 레벨에서 플랫폼 독립적으로 유체 저장을 수행하기 위한 상태 변수
    private Fluid storedFluid = Fluids.EMPTY;
    private int storedFluidAmount = 0;

    private int agingProgress = 0;
    private int maxProgress = 0;
    private final CachedFermentation fermentation = new CachedFermentation();
    private boolean suppressInventoryUpdates;
    private boolean kimchiReady;
    private boolean completedParticlesPending;
    private int lastComparatorSignal = 0;

    public OnggiBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntityTypes.ONGGI_BLOCK_ENTITY.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, OnggiBlockEntity jar) {
        if (level.isClientSide) {
            if (state.hasProperty(OnggiBlock.HAS_LID) && !state.getValue(OnggiBlock.HAS_LID)) {
                jar.spawnParticles(level, pos);
            }
            return;
        }

        if (jar.kimchiReady) {
            return;
        }
        jar.refreshFermentation();
        if (!jar.fermentation.ready
                || (state.hasProperty(OnggiBlock.HAS_LID) && !state.getValue(OnggiBlock.HAS_LID))) {
            return;
        }

        int prevStage = progressStage(jar.agingProgress, jar.maxProgress);
        jar.agingProgress++;
        // Progress needs saving, but only syncs across stage boundaries or completion.
        level.blockEntityChanged(pos);
        jar.updateComparatorSignal();
        if (jar.agingProgress >= jar.maxProgress) {
            jar.kimchiReady = jar.fermentation.recipe.getOutput().is(ModFoodItems.KIMCHI.get());
            jar.completedParticlesPending = true;
            jar.suppressInventoryUpdates = true;
            try {
                jar.storedFluid = jar.fermentation.fluid.fluid();
                jar.storedFluidAmount = jar.fermentation.fluid.amount();
                for (int slot = 0; slot < INGREDIENT_SLOTS; slot++) {
                    jar.inventory.setItem(slot, jar.fermentation.contents.getItem(slot));
                }
            } finally {
                jar.suppressInventoryUpdates = false;
            }
            jar.fermentation.invalidate();
            jar.resetProgress();
            jar.syncChanged();
            level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.7F, 1.0F);
        } else if (progressStage(jar.agingProgress, jar.maxProgress) != prevStage) {
            jar.syncChanged();
        }
    }

    private static int progressStage(int progress, int max) {
        if (progress <= 0 || max <= 0) {
            return 0;
        }
        double ratio = (double) progress / max;
        if (ratio < 0.5D) {
            return 1;
        }
        return ratio < 0.9D ? 2 : 3;
    }

    private void refreshFermentation() {
        if (level == null) {
            return;
        }
        FermentationRecipe previous = fermentation.recipe;
        if (!fermentation.update(level.getRecipeManager().getRecipes(), inventory, storedFluid, storedFluidAmount)) {
            return;
        }
        if ((previous != null && previous != fermentation.recipe) || !fermentation.ready) {
            resetProgress();
        }
        maxProgress = fermentation.ready ? fermentation.duration : 0;
        updateComparatorSignal();
    }

    public int getComparatorSignal() {
        if (maxProgress <= 0 || agingProgress <= 0) {
            return 0;
        }
        return Mth.clamp(agingProgress * 15 / maxProgress, 0, 15);
    }

    private void updateComparatorSignal() {
        int signal = getComparatorSignal();
        if (signal != lastComparatorSignal) {
            lastComparatorSignal = signal;
            if (level != null && !level.isClientSide) {
                level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
            }
        }
    }

    // RecipeManager replaces this immutable collection on /reload; reference changes invalidate the plan.
    static final class CachedFermentation {
        private Collection<RecipeHolder<?>> recipes;
        private boolean dirty = true;
        FermentationRecipe recipe;
        boolean ready;
        SimpleContainer contents;
        FluidStackData fluid;
        int duration;

        void invalidate() {
            dirty = true;
        }

        boolean update(Collection<RecipeHolder<?>> snapshot, SimpleContainer inventory, Fluid storedFluid, int amount) {
            if (!dirty && recipes == snapshot) {
                return false;
            }
            recipes = snapshot;
            dirty = false;
            recipe = null;
            ready = false;
            contents = null;
            fluid = null;
            duration = 0;
            boolean hasItems = false;
            for (int slot = 0; slot < INGREDIENT_SLOTS; slot++) {
                if (!inventory.getItem(slot).isEmpty()) {
                    hasItems = true;
                    break;
                }
            }
            if (!hasItems && amount <= 0) {
                return true;
            }
            for (RecipeHolder<?> holder : snapshot) {
                if (!(holder.value() instanceof FermentationRecipe candidate)) {
                    continue;
                }
                FermentationPlan plan = resolveFermentation(candidate, inventory, storedFluid, amount);
                if (plan != null) {
                    recipe = candidate;
                    ready = true;
                    fluid = plan.fluid();
                    contents = plan.contents();
                    duration = candidate.getFermentationTime();
                    return true;
                }
            }
            return true;
        }
    }

    public static boolean isBucketItem(ItemStack stack) {
        return stack.getItem() instanceof BucketItem || stack.getItem() instanceof MilkBucketItem
                || stack.is(Items.BUCKET) || stack.is(Items.POWDER_SNOW_BUCKET);
    }

    public static boolean isFluidContainer(ItemStack stack) {
        return isBucketItem(stack) || stack.is(Items.GLASS_BOTTLE)
                || stack.getItem() instanceof FluidBottleItem || isWaterBottle(stack);
    }

    private static boolean isWaterBottle(ItemStack stack) {
        return stack.is(Items.POTION) && stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER);
    }

    public static ItemStack filledBottle(Fluid fluid) {
        if (fluid.isSame(Fluids.WATER)) {
            return PotionContents.createItemStack(Items.POTION, Potions.WATER);
        }
        if (BuiltInRegistries.FLUID.getKey(fluid).getNamespace().equals("koreandelight")) {
            if (fluid.isSame(ModFluids.SOURCE_SOY_SAUCE.get())) {
                return new ItemStack(ModItems.SOY_SAUCE_BOTTLE.get());
            }
            if (fluid.isSame(ModFluids.SOURCE_FISH_SAUCE.get())) {
                return new ItemStack(ModItems.FISH_SAUCE_BOTTLE.get());
            }
            if (fluid.isSame(ModFluids.SOURCE_SIKHYE.get())) {
                return new ItemStack(ModFoodItems.SIKHYE.get());
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * Handles fluid container right-click interaction with the jar's internal tank.
     * Supports any vanilla or modded BucketItem; bucket extraction requires the fluid to have a bucket item.
     */
    public @Nullable FluidInteraction interactFluid(ItemStack held) {
        if (held.isEmpty() || !isFluidContainer(held)) {
            return null;
        }
        if (held.is(Items.GLASS_BOTTLE)) {
            ItemStack bottle = storedFluidAmount >= BOTTLE_VOLUME ? filledBottle(storedFluid) : ItemStack.EMPTY;
            if (!bottle.isEmpty()) {
                int nextAmount = storedFluidAmount - BOTTLE_VOLUME;
                setStoredFluid(nextAmount == 0 ? Fluids.EMPTY : storedFluid, nextAmount);
                return new FluidInteraction(bottle, SoundEvents.BOTTLE_FILL);
            }
            return null;
        }
        if (held.getItem() instanceof FluidBottleItem || isWaterBottle(held)) {
            Fluid bottleFluid = held.getItem() instanceof FluidBottleItem bottle ? bottle.getFluid() : Fluids.WATER;
            if (storedFluidAmount + BOTTLE_VOLUME <= TANK_CAPACITY
                    && (storedFluidAmount == 0 || storedFluid.isSame(bottleFluid))) {
                setStoredFluid(bottleFluid, storedFluidAmount + BOTTLE_VOLUME);
                return new FluidInteraction(new ItemStack(Items.GLASS_BOTTLE), SoundEvents.BOTTLE_EMPTY);
            }
            return null;
        }
        if (held.is(Items.BUCKET)) {
            if (storedFluidAmount >= BUCKET_VOLUME && storedFluid != Fluids.EMPTY && storedFluid.getBucket() != Items.AIR) {
                ItemStack filledBucket = new ItemStack(storedFluid.getBucket());
                int nextAmount = storedFluidAmount - BUCKET_VOLUME;
                setStoredFluid(nextAmount == 0 ? Fluids.EMPTY : storedFluid, nextAmount);
                return new FluidInteraction(filledBucket, SoundEvents.BUCKET_FILL);
            }
            return null;
        }
        if (held.getItem() instanceof BucketItem bucket
                && !(bucket instanceof MobBucketItem)
                && !held.is(Items.POWDER_SNOW_BUCKET)
                && bucket.content != Fluids.EMPTY
                && storedFluidAmount + BUCKET_VOLUME <= TANK_CAPACITY
                && (storedFluidAmount == 0 || storedFluid.isSame(bucket.content))) {
            setStoredFluid(bucket.content, storedFluidAmount + BUCKET_VOLUME);
            return new FluidInteraction(new ItemStack(Items.BUCKET), SoundEvents.BUCKET_EMPTY);
        }
        return null;
    }

    record FermentationPlan(SimpleContainer contents, FluidStackData fluid) {
    }

    private record RemainderEntry(ItemStack stack, long count) {
    }

    private record ConsumedItems(SimpleContainer remaining, List<ItemStack> consumed, List<RemainderEntry> remainders) {
    }

    static @Nullable FermentationPlan resolveFermentation(
            FermentationRecipe recipe,
            SimpleContainer inventory,
            Fluid storedFluid,
            int storedFluidAmount
    ) {
        Optional<FermentationRecipe.FluidInput> fluidInput = recipe.getFluidInput();
        if (fluidInput.isPresent()) {
            FluidStackData req = fluidInput.get().fluid();
            if (!storedFluid.isSame(req.fluid()) || storedFluidAmount < req.amount()) {
                return null;
            }
        } else if (storedFluidAmount != 0) {
            return null;
        }

        Optional<FermentationRecipe.ItemOutput> itemOutput = recipe.getItemOutput();
        boolean rejectAgedVegetableKimchi = itemOutput.isPresent()
                && itemOutput.get().stack().is(ModFoodItems.VEGETABLE_KIMCHI.get());
        List<FermentationRecipe.ItemInput> itemInputs = recipe.getItemInputs();
        if (!validateItemsMatchRecipe(inventory, itemInputs, rejectAgedVegetableKimchi)) {
            return null;
        }

        Optional<FermentationRecipe.FluidOutput> fluidOutput = recipe.getFluidOutput();
        Optional<String> fluidKey = fluidInput.flatMap(FermentationRecipe.FluidInput::key);
        List<String> itemScaleKeys = itemOutput.map(FermentationRecipe.ItemOutput::scaleWith).orElse(List.of());
        List<String> fluidScaleKeys = fluidOutput.map(FermentationRecipe.FluidOutput::scaleWith).orElse(List.of());
        Set<String> itemScaleSet = Set.copyOf(itemScaleKeys);
        Set<String> fluidScaleSet = Set.copyOf(fluidScaleKeys);

        boolean sharedScale = !itemScaleSet.isEmpty() && !fluidScaleSet.isEmpty() && itemScaleSet.equals(fluidScaleSet);
        boolean proportionalFluid = !sharedScale && fluidOutput.isPresent()
                && fluidScaleKeys.size() == 1 && fluidKey.isPresent() && fluidScaleKeys.getFirst().equals(fluidKey.get());

        if (sharedScale) {
            int max = maxScale(itemScaleSet, itemInputs, fluidInput, inventory, storedFluidAmount);
            if (fluidOutput.isPresent()) {
                max = Math.min(max, TANK_CAPACITY / fluidOutput.get().fluid().amount());
            }
            for (int scale = max; scale >= 1; scale--) {
                FermentationPlan plan = tryBuildPlan(
                        recipe, inventory, storedFluid, storedFluidAmount,
                        itemScaleSet, fluidScaleSet, fluidKey, scale, scale, false
                );
                if (plan != null) {
                    return plan;
                }
            }
            return null;
        }

        int itemMin = itemOutput.isPresent() ? 1 : 0;
        int itemMax = 0;
        if (itemOutput.isPresent()) {
            itemMax = itemScaleSet.isEmpty() ? 1 : maxScale(itemScaleSet, itemInputs, fluidInput, inventory, storedFluidAmount);
            if (itemMax < 1) {
                return null;
            }
        }

        int fluidMin = fluidOutput.isPresent() ? 1 : 0;
        int fluidMax = 0;
        if (fluidOutput.isPresent()) {
            if (proportionalFluid || fluidScaleSet.isEmpty()) {
                fluidMax = 1;
            } else {
                fluidMax = Math.min(
                        maxScale(fluidScaleSet, itemInputs, fluidInput, inventory, storedFluidAmount),
                        TANK_CAPACITY / fluidOutput.get().fluid().amount()
                );
                if (fluidMax < 1) {
                    return null;
                }
            }
        }

        for (int itemScale = itemMax; itemScale >= itemMin; itemScale--) {
            for (int fluidScale = fluidMax; fluidScale >= fluidMin; fluidScale--) {
                FermentationPlan plan = tryBuildPlan(
                        recipe, inventory, storedFluid, storedFluidAmount,
                        itemScaleSet, fluidScaleSet, fluidKey, itemScale, fluidScale, proportionalFluid
                );
                if (plan != null) {
                    return plan;
                }
            }
        }
        return null;
    }

    private static boolean validateItemsMatchRecipe(
            SimpleContainer inventory,
            List<FermentationRecipe.ItemInput> itemInputs,
            boolean rejectAgedVegetableKimchi
    ) {
        if (itemInputs.isEmpty()) {
            for (int slot = 0; slot < INGREDIENT_SLOTS; slot++) {
                if (!inventory.getItem(slot).isEmpty()) {
                    return false;
                }
            }
            return true;
        }
        boolean hasAny = false;
        for (int slot = 0; slot < INGREDIENT_SLOTS; slot++) {
            ItemStack stored = inventory.getItem(slot);
            if (stored.isEmpty()) {
                continue;
            }
            if (rejectAgedVegetableKimchi
                    && stored.is(ModFoodItems.VEGETABLE_KIMCHI.get())
                    && VegetableKimchiItem.isAged(stored)) {
                return false;
            }
            hasAny = true;
            boolean matched = false;
            for (FermentationRecipe.ItemInput input : itemInputs) {
                if (input.ingredient().test(stored)) {
                    matched = true;
                    break;
                }
            }
            if (!matched) {
                return false;
            }
        }
        return hasAny;
    }

    private static int maxScale(
            Set<String> keys,
            List<FermentationRecipe.ItemInput> itemInputs,
            Optional<FermentationRecipe.FluidInput> fluidInput,
            SimpleContainer inventory,
            int storedFluidAmount
    ) {
        int max = Integer.MAX_VALUE;
        Optional<String> fluidKey = fluidInput.flatMap(FermentationRecipe.FluidInput::key);
        for (String key : keys) {
            if (fluidKey.isPresent() && fluidKey.get().equals(key)) {
                max = Math.min(max, storedFluidAmount / fluidInput.get().fluid().amount());
                continue;
            }
            int keyMax = 0;
            for (FermentationRecipe.ItemInput input : itemInputs) {
                if (input.key().isPresent() && input.key().get().equals(key)) {
                    keyMax = totalMatchingCount(inventory, input.ingredient()) / input.count();
                    break;
                }
            }
            max = Math.min(max, keyMax);
        }
        return Math.max(0, max);
    }

    private static int totalMatchingCount(SimpleContainer inventory, Ingredient ingredient) {
        int total = 0;
        for (int slot = 0; slot < INGREDIENT_SLOTS; slot++) {
            ItemStack stored = inventory.getItem(slot);
            if (!stored.isEmpty() && ingredient.test(stored)) {
                total += stored.getCount();
            }
        }
        return total;
    }

    private static @Nullable FermentationPlan tryBuildPlan(
            FermentationRecipe recipe,
            SimpleContainer inventory,
            Fluid storedFluid,
            int storedFluidAmount,
            Set<String> itemScaleSet,
            Set<String> fluidScaleSet,
            Optional<String> fluidKey,
            int itemScale,
            int fluidScale,
            boolean proportionalFluid
    ) {
        Optional<FermentationRecipe.FluidInput> fluidInput = recipe.getFluidInput();
        Optional<FermentationRecipe.ItemOutput> itemOutput = recipe.getItemOutput();
        Optional<FermentationRecipe.FluidOutput> fluidOutput = recipe.getFluidOutput();

        int fluidConsumed = 0;
        if (fluidInput.isPresent()) {
            int reqAmount = fluidInput.get().fluid().amount();
            if (proportionalFluid) {
                fluidConsumed = storedFluidAmount;
            } else if (fluidKey.isPresent() && itemScaleSet.contains(fluidKey.get())) {
                fluidConsumed = itemScale * reqAmount;
            } else if (fluidKey.isPresent() && fluidScaleSet.contains(fluidKey.get())) {
                fluidConsumed = fluidScale * reqAmount;
            } else {
                fluidConsumed = reqAmount;
            }
        }
        int remainingInputFluid = storedFluidAmount - fluidConsumed;
        if (remainingInputFluid < 0) {
            return null;
        }

        FluidStackData resultFluid;
        if (fluidOutput.isPresent()) {
            FermentationRecipe.FluidOutput fo = fluidOutput.get();
            long produced = proportionalFluid
                    ? (long) storedFluidAmount * fo.fluid().amount() / fluidInput.get().fluid().amount()
                    : (long) fo.fluid().amount() * fluidScale;
            if (produced <= 0 || produced > TANK_CAPACITY) {
                return null;
            }
            if (remainingInputFluid == 0) {
                resultFluid = new FluidStackData(fo.fluid().fluid(), (int) produced);
            } else if (storedFluid.isSame(fo.fluid().fluid()) && remainingInputFluid + produced <= TANK_CAPACITY) {
                resultFluid = new FluidStackData(fo.fluid().fluid(), remainingInputFluid + (int) produced);
            } else {
                return null;
            }
        } else {
            resultFluid = remainingInputFluid > 0
                    ? new FluidStackData(storedFluid, remainingInputFluid)
                    : new FluidStackData(Fluids.EMPTY, 0);
        }

        List<FermentationRecipe.ItemInput> itemInputs = recipe.getItemInputs();
        int[] needed = new int[itemInputs.size()];
        for (int i = 0; i < itemInputs.size(); i++) {
            FermentationRecipe.ItemInput input = itemInputs.get(i);
            long multiplier = 1;
            if (input.key().isPresent()) {
                String key = input.key().get();
                if (itemScaleSet.contains(key)) {
                    multiplier = itemScale;
                } else if (fluidScaleSet.contains(key)) {
                    multiplier = fluidScale;
                }
            }
            long totalNeeded = (long) input.count() * multiplier;
            if (totalNeeded <= 0 || totalNeeded > INGREDIENT_SLOTS * 64L) {
                return null;
            }
            needed[i] = (int) totalNeeded;
        }

        ConsumedItems consumed = tryConsumeItems(inventory, itemInputs, needed);
        if (consumed == null) {
            return null;
        }
        SimpleContainer resultContents = consumed.remaining();
        if (itemOutput.isPresent()) {
            ItemStack outTemplate = itemOutput.get().stack();
            if (outTemplate.is(ModFoodItems.VEGETABLE_KIMCHI.get())) {
                for (ItemStack src : consumed.consumed()) {
                    if (!addStacks(resultContents, VegetableKimchiItem.toAged(src), src.getCount())) {
                        return null;
                    }
                }
            } else if (outTemplate.is(ModFoodItems.AGED_KIMCHI.get())) {
                for (ItemStack src : consumed.consumed()) {
                    if (!addStacks(resultContents, upgradeAgedCabbageKimchi(src), src.getCount())) {
                        return null;
                    }
                }
            } else if (!addStacks(resultContents, outTemplate, (long) outTemplate.getCount() * itemScale)) {
                return null;
            }
        }
        for (RemainderEntry entry : consumed.remainders()) {
            if (!addStacks(resultContents, entry.stack(), entry.count())) {
                return null;
            }
        }
        return new FermentationPlan(resultContents, resultFluid);
    }

    private static ItemStack upgradeAgedCabbageKimchi(ItemStack freshStack) {
        ItemStack result = new ItemStack(ModFoodItems.AGED_KIMCHI.get());
        KimchiData data = freshStack.get(ModDataComponents.KIMCHI_DATA.get());
        if (data != null) {
            FoodProperties baseAged = ModFoodProperties.AGED_KIMCHI_FOOD;
            int durationTicks = Mth.clamp(data.spicyDurationSeconds() * 20 * 2, 2400, 3000);
            int amplifier = Mth.clamp(data.spicyLevel(), 0, KimjangBasinBlockEntity.MAX_SPICY_LEVEL - 1);
            result.set(DataComponents.FOOD, new FoodProperties(
                    baseAged.nutrition(), baseAged.saturation(), baseAged.canAlwaysEat(),
                    baseAged.eatSeconds(), baseAged.usingConvertsTo(),
                    List.of(new FoodProperties.PossibleEffect(
                            () -> new MobEffectInstance(ModEffects.SPICY_HOLDER, durationTicks, amplifier), 1.0F))
            ));
        }
        return result;
    }

    private static @Nullable ConsumedItems tryConsumeItems(
            SimpleContainer inventory,
            List<FermentationRecipe.ItemInput> itemInputs,
            int[] needed
    ) {
        SimpleContainer copy = new SimpleContainer(INGREDIENT_SLOTS) {
            @Override
            public int getMaxStackSize() {
                return MAX_INGREDIENT_STACK;
            }
        };
        for (int slot = 0; slot < INGREDIENT_SLOTS; slot++) {
            copy.setItem(slot, inventory.getItem(slot).copy());
        }
        List<ItemStack> consumed = new ArrayList<>();
        List<RemainderEntry> remainders = new ArrayList<>();
        if (!consumeRequiredItems(copy, itemInputs, needed, 0, consumed, remainders)) {
            return null;
        }
        return new ConsumedItems(copy, consumed, remainders);
    }

    private static boolean consumeRequiredItems(
            SimpleContainer container,
            List<FermentationRecipe.ItemInput> itemInputs,
            int[] needed,
            int index,
            List<ItemStack> consumed,
            List<RemainderEntry> remainders
    ) {
        if (index == itemInputs.size()) {
            return true;
        }
        return consumeAmount(container, itemInputs, needed, index, 0, needed[index], consumed, remainders);
    }

    private static boolean consumeAmount(
            SimpleContainer container,
            List<FermentationRecipe.ItemInput> itemInputs,
            int[] needed,
            int index,
            int startSlot,
            int remaining,
            List<ItemStack> consumed,
            List<RemainderEntry> remainders
    ) {
        if (remaining == 0) {
            return consumeRequiredItems(container, itemInputs, needed, index + 1, consumed, remainders);
        }
        Ingredient ingredient = itemInputs.get(index).ingredient();
        for (int slot = startSlot; slot < INGREDIENT_SLOTS; slot++) {
            ItemStack stored = container.getItem(slot);
            if (stored.isEmpty() || !ingredient.test(stored)) {
                continue;
            }
            int maxTake = Math.min(stored.getCount(), remaining);
            int minTake = matchesLaterInput(stored, itemInputs, index + 1) ? 1 : maxTake;
            ItemStack previous = stored.copy();
            ItemStack remainder = stored.getCraftingRemainingItem();
            for (int take = maxTake; take >= minTake; take--) {
                container.setItem(slot, previous.copy());
                ItemStack working = container.getItem(slot);
                working.shrink(take);
                if (working.isEmpty()) {
                    container.setItem(slot, ItemStack.EMPTY);
                }
                int prevConsumed = consumed.size();
                int prevRemainders = remainders.size();
                consumed.add(previous.copyWithCount(take));
                if (!remainder.isEmpty()) {
                    remainders.add(new RemainderEntry(remainder.copy(), (long) remainder.getCount() * take));
                }
                if (consumeAmount(container, itemInputs, needed, index, slot + 1, remaining - take, consumed, remainders)) {
                    return true;
                }
                while (consumed.size() > prevConsumed) {
                    consumed.removeLast();
                }
                while (remainders.size() > prevRemainders) {
                    remainders.removeLast();
                }
            }
            container.setItem(slot, previous);
        }
        return false;
    }

    private static boolean matchesLaterInput(ItemStack stack, List<FermentationRecipe.ItemInput> itemInputs, int fromIndex) {
        for (int i = fromIndex; i < itemInputs.size(); i++) {
            if (itemInputs.get(i).ingredient().test(stack)) {
                return true;
            }
        }
        return false;
    }

    private static boolean addStacks(SimpleContainer container, ItemStack template, long totalCount) {
        if (totalCount <= 0) {
            return true;
        }
        int stackLimit = Math.min(template.getMaxStackSize(), container.getMaxStackSize());
        long remaining = totalCount;
        while (remaining > 0) {
            int portion = (int) Math.min(remaining, stackLimit);
            if (!container.addItem(template.copyWithCount(portion)).isEmpty()) {
                return false;
            }
            remaining -= portion;
        }
        return true;
    }

    private void spawnParticles(Level level, BlockPos pos) {
        if (agingProgress <= 0 || maxProgress <= 0) {
            return;
        }
        double progressRatio = (double) agingProgress / maxProgress;
        RandomSource random = level.getRandom();

        if (random.nextFloat() < 0.2F + (progressRatio * 0.3F)) {
            double x = pos.getX() + 0.3D + random.nextDouble() * 0.4D;
            double y = pos.getY() + 0.98D + random.nextDouble() * 0.2D;
            double z = pos.getZ() + 0.3D + random.nextDouble() * 0.4D;

            if (progressRatio < 0.5D) {
                level.addParticle(ParticleTypes.SMOKE, x, y, z, 0.0D, 0.02D, 0.0D);
            } else if (progressRatio < 0.9D) {
                level.addParticle(ParticleTypes.EFFECT, x, y, z, 0.0D, 0.05D, 0.0D);
            } else {
                level.addParticle(ParticleTypes.BUBBLE_POP, x, y, z, 0.0D, 0.08D, 0.0D);
            }
        }
    }

    private void resetProgress() {
        if (agingProgress != 0 || maxProgress != 0) {
            agingProgress = 0;
            maxProgress = 0;
            setChanged();
        }
        updateComparatorSignal();
    }

    private void syncChanged() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public void onLidClosed() {
        if (kimchiReady) {
            kimchiReady = false;
            setChanged();
        }
    }

    public void onLidOpened() {
        if (completedParticlesPending) {
            completedParticlesPending = false;
            setChanged();
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                        worldPosition.getX() + 0.5D, worldPosition.getY() + 1.05D, worldPosition.getZ() + 0.5D,
                        8, 0.25D, 0.12D, 0.25D, 0.02D);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("aging_progress", this.agingProgress);
        tag.putInt("max_progress", this.maxProgress);
        tag.putBoolean("kimchi_ready", kimchiReady);
        tag.putBoolean("completed_particles_pending", completedParticlesPending);

        // 1.21.1 사양: 유체 NBT 상태 저장
        if (this.storedFluid != Fluids.EMPTY) {
            tag.putString("stored_fluid", BuiltInRegistries.FLUID.getKey(this.storedFluid).toString());
        }
        tag.putInt("stored_fluid_amount", this.storedFluidAmount);

        NonNullList<ItemStack> list = NonNullList.withSize(TOTAL_SLOTS, ItemStack.EMPTY);
        for (int i = 0; i < TOTAL_SLOTS; i++) {
            list.set(i, inventory.getItem(i));
        }
        ContainerHelper.saveAllItems(tag, list, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.agingProgress = tag.getInt("aging_progress");
        this.maxProgress = tag.getInt("max_progress");
        kimchiReady = tag.getBoolean("kimchi_ready");
        completedParticlesPending = tag.getBoolean("completed_particles_pending");

        // 1.21.1 사양: 유체 NBT 상태 로드
        if (tag.contains("stored_fluid")) {
            this.storedFluid = BuiltInRegistries.FLUID.get(
                    ResourceLocation.parse(tag.getString("stored_fluid"))
            );
        } else {
            this.storedFluid = Fluids.EMPTY;
        }
        this.storedFluidAmount = tag.getInt("stored_fluid_amount");

        NonNullList<ItemStack> list = NonNullList.withSize(TOTAL_SLOTS, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, list, registries);
        suppressInventoryUpdates = true;
        try {
            for (int i = 0; i < TOTAL_SLOTS; i++) {
                inventory.setItem(i, list.get(i));
            }
        } finally {
            suppressInventoryUpdates = false;
        }
        fermentation.invalidate();
        lastComparatorSignal = getComparatorSignal();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    public SimpleContainer getInventory() {
        return inventory;
    }

    public boolean insertItem(ItemStack stack) {
        if (!insertItem(inventory, stack)) {
            return false;
        }
        completedParticlesPending = false;
        resetProgress();
        inventory.setChanged();
        return true;
    }

    public ItemStack extractLastItem() {
        for (int i = INGREDIENT_SLOTS - 1; i >= 0; i--) {
            ItemStack stored = inventory.getItem(i);
            if (!stored.isEmpty()) {
                ItemStack extracted = stored.copy();
                inventory.setItem(i, ItemStack.EMPTY);
                completedParticlesPending = false;
                resetProgress();
                inventory.setChanged();
                return extracted;
            }
        }
        return ItemStack.EMPTY;
    }

    static boolean insertItem(SimpleContainer inventory, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        // Merge first, so repeated clicks do not occupy every ingredient slot.
        for (int i = 0; i < INGREDIENT_SLOTS; i++) {
            ItemStack stored = inventory.getItem(i);
            if (ItemStack.isSameItemSameComponents(stored, stack)
                    && stored.getCount() < Math.min(stored.getMaxStackSize(), MAX_INGREDIENT_STACK)) {
                stored.grow(1);
                return true;
            }
        }
        for (int i = 0; i < INGREDIENT_SLOTS; i++) {
            if (inventory.getItem(i).isEmpty()) {
                inventory.setItem(i, stack.copyWithCount(1));
                return true;
            }
        }
        return false;
    }

    public Fluid getStoredFluid() {
        return storedFluid;
    }

    public int getStoredFluidAmount() {
        return storedFluidAmount;
    }

    public void setStoredFluid(Fluid fluid, int amount) {
        this.storedFluid = fluid;
        this.storedFluidAmount = amount;
        this.completedParticlesPending = false;
        fermentation.invalidate();
        resetProgress();
        syncChanged();
    }
}
