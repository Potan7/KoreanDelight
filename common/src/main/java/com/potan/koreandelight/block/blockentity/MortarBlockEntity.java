package com.potan.koreandelight.block.blockentity;

import com.potan.koreandelight.block.ModBlockEntityTypes;
import com.potan.koreandelight.recipe.ModRecipes;
import com.potan.koreandelight.recipe.MortarRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;

public class MortarBlockEntity extends BlockEntity {
    private final NonNullList<ItemStack> items = NonNullList.withSize(1, ItemStack.EMPTY);
    private int progress;
    private boolean finished;

    public MortarBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntityTypes.MORTAR.get(), pos, state);
    }

    public ItemStack getStack() {
        return items.get(0);
    }

    public boolean isFinished() {
        return finished;
    }

    private Optional<MortarRecipe> findRecipe(ItemStack stack) {
        if (level == null || stack.isEmpty()) {
            return Optional.empty();
        }
        return level.getRecipeManager()
                .getRecipeFor(ModRecipes.MORTAR_RECIPE_TYPE.get(), new SingleRecipeInput(stack), level)
                .map(RecipeHolder::value);
    }

    public int insert(ItemStack held) {
        ItemStack current = getStack();
        if (finished || (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current, held))) {
            return 0;
        }
        Optional<MortarRecipe> match = findRecipe(held);
        if (match.isEmpty()) {
            return 0;
        }
        MortarRecipe recipe = match.get();
        int count = Math.min(recipe.maxInsertable(held) - current.getCount(), held.getCount());
        if (count <= 0) {
            return 0;
        }
        if (current.isEmpty()) {
            items.set(0, held.copyWithCount(count));
        } else {
            current.grow(count);
        }
        progress = 0;
        sync();
        return count;
    }

    public boolean strike(int amount) {
        ItemStack stack = getStack();
        if (finished || stack.isEmpty()) {
            return false;
        }
        Optional<MortarRecipe> match = findRecipe(stack);
        if (match.isEmpty()) {
            return false;
        }
        MortarRecipe recipe = match.get();
        if (!recipe.canStrike(stack)) {
            return false;
        }
        progress += amount;
        if (progress >= recipe.getStrikes()) {
            int remainder = recipe.remainderCount(stack);
            ItemStack output = recipe.assembleForStack(stack);
            if (output.isEmpty()) {
                return false;
            }
            ItemStack container = stack.getCraftingRemainingItem();
            if (remainder != 0 && level != null) {
                Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.7,
                        worldPosition.getZ() + 0.5, stack.copyWithCount(remainder));
            }
            if (!container.isEmpty() && level != null) {
                int returned = stack.getCount() - remainder;
                int max = container.getMaxStackSize();
                while (returned > 0) {
                    int dropCount = Math.min(returned, max);
                    Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.7,
                            worldPosition.getZ() + 0.5, container.copyWithCount(dropCount));
                    returned -= dropCount;
                }
            }
            items.set(0, output);
            finished = true;
            progress = 0;
        }
        sync();
        return true;
    }

    public ItemStack take() {
        ItemStack stack = getStack();
        items.set(0, ItemStack.EMPTY);
        progress = 0;
        finished = false;
        sync();
        return stack;
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putInt("Progress", progress);
        tag.putBoolean("Finished", finished);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        loadItems(tag, items, registries);
        progress = tag.getInt("Progress");
        finished = tag.getBoolean("Finished");
    }

    static void loadItems(CompoundTag tag, NonNullList<ItemStack> items, HolderLookup.Provider registries) {
        items.clear();
        ContainerHelper.loadAllItems(tag, items, registries);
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
