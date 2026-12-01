package com.potan.koreandelight.block.blockentity;

import com.potan.koreandelight.block.ModBlockEntityTypes;
import com.potan.koreandelight.item.ModFoodItems;
import com.potan.koreandelight.recipe.KimjangRecipe;
import com.potan.koreandelight.recipe.ModRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.ToIntFunction;

public class KimjangBasinBlockEntity extends BlockEntity {
    public static final int MAX_SPICY_LEVEL = 3;
    private static final int CABBAGE = 0;
    private static final int GREEN_ONION = 1;
    private static final int PEPPER = 2;
    private static final int GARLIC = 3;
    private static final int SUGAR = 4;
    private static final int FISH_SAUCE = 5;

    private final NonNullList<ItemStack> items = NonNullList.withSize(6, ItemStack.EMPTY);
    private int mixes;
    private boolean finished;

    public KimjangBasinBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntityTypes.KIMJANG_BASIN.get(), pos, state);
    }

    public ItemStack cabbage() {
        return items.get(CABBAGE);
    }

    private boolean isFinished() {
        return finished;
    }

    private List<KimjangRecipe> prioritizedRecipes() {
        if (level == null) {
            return List.of();
        }
        List<KimjangRecipe> specific = new ArrayList<>();
        List<KimjangRecipe> dynamic = new ArrayList<>();
        for (RecipeHolder<KimjangRecipe> holder : level.getRecipeManager().getAllRecipesFor(ModRecipes.KIMJANG_RECIPE_TYPE.get())) {
            KimjangRecipe recipe = holder.value();
            if (recipe.isDynamicVegetableKimchi()) {
                dynamic.add(recipe);
            } else {
                specific.add(recipe);
            }
        }
        specific.addAll(dynamic);
        return specific;
    }

    private boolean matchesCurrentSeasonings(KimjangRecipe recipe) {
        return matchesSlotIfPresent(GREEN_ONION, recipe.getGreenOnion().ingredient())
                && matchesSlotIfPresent(SUGAR, recipe.getSugar().ingredient())
                && matchesSlotIfPresent(FISH_SAUCE, recipe.getFishSauce().ingredient())
                && matchesSlotIfPresent(PEPPER, recipe.getPepper().ingredient())
                && matchesSlotIfPresent(GARLIC, recipe.getGarlic().ingredient());
    }

    private boolean matchesSlotIfPresent(int slot, Ingredient ingredient) {
        ItemStack stored = items.get(slot);
        return stored.isEmpty() || ingredient.test(stored);
    }

    private List<KimjangRecipe> compatibleRecipes() {
        List<KimjangRecipe> result = new ArrayList<>();
        ItemStack base = cabbage();
        for (KimjangRecipe recipe : prioritizedRecipes()) {
            if (!matchesCurrentSeasonings(recipe)) {
                continue;
            }
            if (!base.isEmpty() && !recipe.matchesBase(base)) {
                continue;
            }
            result.add(recipe);
        }
        return result;
    }

    private static Optional<KimjangRecipe> firstMatching(
            List<KimjangRecipe> recipes,
            Function<KimjangRecipe, Ingredient> getter,
            ItemStack held
    ) {
        for (KimjangRecipe recipe : recipes) {
            if (getter.apply(recipe).test(held)) {
                return Optional.of(recipe);
            }
        }
        return Optional.empty();
    }

    public void insert(Player player, InteractionHand hand, ItemStack held) {
        if (level == null) {
            return;
        }
        if (isFinished()) {
            showStatus(player);
            return;
        }
        List<KimjangRecipe> candidates = compatibleRecipes();
        if (candidates.isEmpty()) {
            showStatus(player);
            return;
        }

        Optional<KimjangRecipe> sugarMatch = firstMatching(candidates, r -> r.getSugar().ingredient(), held);
        if (sugarMatch.isPresent()) {
            KimjangRecipe recipe = sugarMatch.get();
            add(player, held, SUGAR, recipe.getSugar().count() * recipe.getMaxBatches());
        } else if (tryInsertSimpleSeasoning(player, held, candidates, FISH_SAUCE,
                r -> r.getFishSauce().ingredient(), r -> r.getFishSauce().count() * r.getMaxBatches())) {
            // inserted into fish sauce slot
        } else if (tryInsertSimpleSeasoning(player, held, candidates, PEPPER,
                r -> r.getPepper().ingredient(), r -> r.getPepper().count() * r.getMaxBatches() * r.getPepper().maxTiers())) {
            // inserted into pepper slot
        } else if (tryInsertSimpleSeasoning(player, held, candidates, GARLIC,
                r -> r.getGarlic().ingredient(), r -> r.getGarlic().count() * r.getMaxBatches() * r.getGarlic().maxTiers())) {
            // inserted into garlic slot
        } else {
            Optional<KimjangRecipe> greenOnionMatch = firstMatching(candidates, r -> r.getGreenOnion().ingredient(), held);
            if (greenOnionMatch.isPresent()) {
                insertGreenOnion(player, held, greenOnionMatch.get(), candidates);
            } else {
                for (KimjangRecipe recipe : candidates) {
                    if (recipe.matchesBase(held)) {
                        add(player, held, CABBAGE, recipe.getBase().count() * recipe.getMaxBatches());
                        break;
                    }
                }
            }
        }
        showStatus(player);
    }

    private boolean tryInsertSimpleSeasoning(
            Player player,
            ItemStack held,
            List<KimjangRecipe> candidates,
            int slot,
            Function<KimjangRecipe, Ingredient> ingredientGetter,
            ToIntFunction<KimjangRecipe> limitGetter
    ) {
        Optional<KimjangRecipe> match = firstMatching(candidates, ingredientGetter, held);
        if (match.isEmpty()) {
            return false;
        }
        add(player, held, slot, limitGetter.applyAsInt(match.get()));
        return true;
    }

    private void insertGreenOnion(Player player, ItemStack held, KimjangRecipe seasoningRecipe, List<KimjangRecipe> candidates) {
        KimjangRecipe baseRecipe = null;
        for (KimjangRecipe candidate : candidates) {
            if (candidate.matchesBase(held)) {
                baseRecipe = candidate;
                break;
            }
        }
        int greenOnionCount = seasoningRecipe.getGreenOnion().count();
        int greenOnionLimit = greenOnionCount * seasoningRecipe.getMaxBatches();
        if (baseRecipe == null) {
            add(player, held, GREEN_ONION, greenOnionLimit);
            return;
        }
        int baseCount = baseRecipe.getBase().count();
        int baseLimit = baseCount * baseRecipe.getMaxBatches();

        if (!cabbage().isEmpty() && !ItemStack.isSameItemSameComponents(cabbage(), held)) {
            add(player, held, GREEN_ONION, greenOnionLimit);
            return;
        }
        if (!cabbage().isEmpty() && ItemStack.isSameItemSameComponents(cabbage(), held)) {
            int seasoningTarget = Math.max(1, cabbage().getCount() / baseCount) * greenOnionCount;
            if (items.get(GREEN_ONION).getCount() < seasoningTarget) {
                add(player, held, GREEN_ONION, seasoningTarget);
            } else {
                add(player, held, CABBAGE, baseLimit);
            }
            return;
        }
        if (held.getCount() >= baseCount) {
            add(player, held, CABBAGE, baseLimit);
        } else {
            add(player, held, GREEN_ONION, greenOnionLimit);
        }
    }

    private void add(Player player, ItemStack held, int slot, int limit) {
        ItemStack stored = items.get(slot);
        if (!stored.isEmpty() && !ItemStack.isSameItemSameComponents(stored, held)) {
            return;
        }
        int count = Math.min(held.getCount(), Math.min(limit, held.getMaxStackSize()) - stored.getCount());
        if (count > 0) {
            items.set(slot, held.copyWithCount(stored.getCount() + count));
            if (!player.isCreative()) {
                held.shrink(count);
            }
            mixes = 0;
            sync();
        }
    }

    public void use(Player player) {
        if (player.isShiftKeyDown() || isFinished()) {
            for (ItemStack stack : takeContents()) {
                if (!stack.isEmpty() && !player.getInventory().add(stack)) {
                    player.drop(stack, false);
                }
            }
            sync();
            showStatus(player);
            return;
        }
        Optional<KimjangRecipe> ready = findReadyRecipe();
        if (ready.isEmpty()) {
            showStatus(player);
            return;
        }
        KimjangRecipe recipe = ready.get();
        mixes++;
        if (mixes >= recipe.getMixes()) {
            int batches = cabbage().getCount() / recipe.getBase().count();
            int spicyLevel = Math.min(
                    recipe.getPepper().maxTiers(),
                    items.get(PEPPER).getCount() / (recipe.getPepper().count() * batches)
            );
            int duration = Math.min(
                    recipe.getGarlic().maxTiers() * recipe.getGarlic().secondsPerTier(),
                    items.get(GARLIC).getCount() / (recipe.getGarlic().count() * batches) * recipe.getGarlic().secondsPerTier()
            );

            List<ItemStack> remainders = collectRemainders();
            ItemStack result = recipe.assembleResult(cabbage(), batches, spicyLevel, duration);
            items.clear();
            items.set(CABBAGE, result);
            mixes = 0;
            finished = true;

            for (ItemStack remainder : remainders) {
                if (!player.getInventory().add(remainder)) {
                    player.drop(remainder, false);
                }
            }
        }
        play(SoundEvents.MUD_STEP);
        sync();
        showStatus(player);
    }

    private List<ItemStack> collectRemainders() {
        List<ItemStack> remainders = new ArrayList<>();
        for (int slot = 0; slot < items.size(); slot++) {
            ItemStack stored = items.get(slot);
            if (stored.isEmpty()) {
                continue;
            }
            ItemStack remainder = stored.getCraftingRemainingItem();
            if (remainder.isEmpty()) {
                continue;
            }
            int remainingCount = stored.getCount();
            int maxStack = remainder.getMaxStackSize();
            while (remainingCount > 0) {
                int count = Math.min(remainingCount, maxStack);
                remainders.add(remainder.copyWithCount(count));
                remainingCount -= count;
            }
        }
        return remainders;
    }

    private Optional<KimjangRecipe> findReadyRecipe() {
        if (isFinished()) {
            return Optional.empty();
        }
        for (KimjangRecipe recipe : prioritizedRecipes()) {
            if (isReadyForRecipe(recipe)) {
                return Optional.of(recipe);
            }
        }
        return Optional.empty();
    }

    private boolean isReadyForRecipe(KimjangRecipe recipe) {
        ItemStack base = cabbage();
        int baseUnit = recipe.getBase().count();
        if (!recipe.matchesBase(base) || base.getCount() <= 0 || base.getCount() % baseUnit != 0) {
            return false;
        }
        int batches = base.getCount() / baseUnit;
        if (batches > recipe.getMaxBatches()) {
            return false;
        }
        return matchesExactSlot(GREEN_ONION, recipe.getGreenOnion(), batches)
                && matchesExactSlot(SUGAR, recipe.getSugar(), batches)
                && matchesExactSlot(FISH_SAUCE, recipe.getFishSauce(), batches)
                && matchesTieredSlot(PEPPER, recipe.getPepper(), batches)
                && matchesTieredSlot(GARLIC, recipe.getGarlic(), batches);
    }

    private boolean matchesExactSlot(int slot, KimjangRecipe.IngredientSlot req, int batches) {
        ItemStack stack = items.get(slot);
        return req.ingredient().test(stack) && stack.getCount() == batches * req.count();
    }

    private boolean matchesTieredSlot(int slot, KimjangRecipe.TieredIngredientSlot req, int batches) {
        ItemStack stack = items.get(slot);
        int unit = batches * req.count();
        return req.ingredient().test(stack)
                && stack.getCount() >= unit
                && stack.getCount() % unit == 0
                && stack.getCount() <= unit * req.maxTiers();
    }

    public NonNullList<ItemStack> takeContents() {
        NonNullList<ItemStack> contents = NonNullList.create();
        contents.addAll(items);
        items.clear();
        mixes = 0;
        finished = false;
        return contents;
    }

    private void showStatus(Player player) {
        String prefix = "block.koreandelight.kimjang_basin.";
        Component status;
        if (isFinished()) {
            status = Component.translatable(prefix + "finished");
        } else {
            Optional<KimjangRecipe> ready = findReadyRecipe();
            if (ready.isPresent()) {
                status = Component.translatable(prefix + "mix", mixes, ready.get().getMixes());
            } else {
                status = Component.translatable(prefix + "ratio", cabbage().getCount(),
                        items.get(GREEN_ONION).getCount(), items.get(SUGAR).getCount(),
                        items.get(FISH_SAUCE).getCount(),
                        items.get(PEPPER).getCount(), items.get(GARLIC).getCount());
            }
        }
        player.displayClientMessage(status, true);
    }

    private void play(SoundEvent sound) {
        level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, 0.7F, 1.0F);
    }

    private void sync() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putInt("mixes", mixes);
        tag.putBoolean("finished", finished);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items.clear();
        ContainerHelper.loadAllItems(tag, items, registries);
        mixes = tag.getInt("mixes");
        finished = tag.contains("finished")
                ? tag.getBoolean("finished")
                : (cabbage().is(ModFoodItems.KIMCHI.get()) || cabbage().is(ModFoodItems.VEGETABLE_KIMCHI.get()));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
