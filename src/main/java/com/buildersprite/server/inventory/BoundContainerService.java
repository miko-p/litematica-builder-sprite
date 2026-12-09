package com.buildersprite.server.inventory;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoubleBlockCombiner;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class BoundContainerService {
	private static final int SHULKER_SLOTS = 27;

	private BoundContainerService() {
	}

	public static boolean isSupportedContainer(Level level, BlockPos pos) {
		if (!level.isLoaded(pos)) {
			return false;
		}
		BlockEntity be = level.getBlockEntity(pos);
		return be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity || be instanceof ShulkerBoxBlockEntity;
	}

	public static BlockPos canonicalizeContainerPos(Level level, BlockPos pos) {
		if (!level.isLoaded(pos)) {
			return pos.immutable();
		}
		BlockState state = level.getBlockState(pos);
		if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)) {
			ChestType type = state.getValue(ChestBlock.TYPE);
			if (type != ChestType.SINGLE) {
				Direction otherDir = ChestBlock.getConnectedDirection(state);
				BlockPos otherPos = pos.relative(otherDir);
				if (otherPos.compareTo(pos) < 0) {
					return otherPos.immutable();
				}
			}
		}
		return pos.immutable();
	}

	public static Container resolveContainer(ServerLevel level, BlockPos pos) {
		if (!level.isLoaded(pos)) {
			return null;
		}
		BlockState state = level.getBlockState(pos);
		if (state.getBlock() instanceof ChestBlock chestBlock) {
			return ChestBlock.getContainer(chestBlock, state, level, pos, true);
		}
		BlockEntity be = level.getBlockEntity(pos);
		if (be instanceof BarrelBlockEntity barrel) {
			return barrel;
		}
		if (be instanceof ShulkerBoxBlockEntity shulker) {
			return shulker;
		}
		return null;
	}

	public static int countAvailable(ServerLevel level, BlockPos pos, Item item) {
		Container container = resolveContainer(level, pos);
		if (container == null) {
			return 0;
		}
		int total = 0;
		for (int i = 0; i < container.getContainerSize(); i++) {
			ItemStack stack = container.getItem(i);
			if (stack.isEmpty()) {
				continue;
			}
			if (stack.is(item) && SpriteCacheInventory.isPlainMaterialStack(stack)) {
				total += stack.getCount();
			} else if (isShulkerItem(stack)) {
				ItemContainerContents contents = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
				for (ItemStack nested : contents.nonEmptyItemCopyStream().toList()) {
					if (nested.is(item) && SpriteCacheInventory.isPlainMaterialStack(nested)) {
						total += nested.getCount();
					}
				}
			}
		}
		return total;
	}

	public static int extractBatch(
			ServerLevel level,
			BlockPos pos,
			Map<Item, Integer> needed,
			SpriteCacheInventory cache
	) {
		Container container = resolveContainer(level, pos);
		if (container == null || needed.isEmpty()) {
			return 0;
		}
		int totalExtracted = 0;
		boolean dirty = false;

		// Pass 1: direct container slots
		for (int i = 0; i < container.getContainerSize(); i++) {
			ItemStack slotStack = container.getItem(i);
			if (slotStack.isEmpty() || !SpriteCacheInventory.isPlainMaterialStack(slotStack)) {
				continue;
			}
			Integer want = needed.get(slotStack.getItem());
			if (want == null || want <= 0) {
				continue;
			}
			if (!cache.hasSpaceFor(slotStack.getItem())) {
				continue;
			}
			int take = Math.min(want, slotStack.getCount());
			ItemStack moving = slotStack.copyWithCount(take);
			ItemStack leftover = cache.insertStack(moving);
			int actuallyMoved = take - leftover.getCount();
			if (actuallyMoved > 0) {
				slotStack.shrink(actuallyMoved);
				if (slotStack.isEmpty()) {
					container.setItem(i, ItemStack.EMPTY);
				}
				needed.put(moving.getItem(), want - actuallyMoved);
				totalExtracted += actuallyMoved;
				dirty = true;
			}
		}

		// Pass 2: nested shulker boxes inside container
		for (int i = 0; i < container.getContainerSize(); i++) {
			ItemStack shulkerStack = container.getItem(i);
			if (shulkerStack.isEmpty() || !isShulkerItem(shulkerStack)) {
				continue;
			}
			ItemContainerContents contents = shulkerStack.get(DataComponents.CONTAINER);
			if (contents == null) {
				continue;
			}
			NonNullList<ItemStack> nestedSlots = NonNullList.withSize(SHULKER_SLOTS, ItemStack.EMPTY);
			contents.copyInto(nestedSlots);
			boolean shulkerModified = false;

			for (int s = 0; s < nestedSlots.size(); s++) {
				ItemStack nested = nestedSlots.get(s);
				if (nested.isEmpty() || !SpriteCacheInventory.isPlainMaterialStack(nested)) {
					continue;
				}
				Integer want = needed.get(nested.getItem());
				if (want == null || want <= 0 || !cache.hasSpaceFor(nested.getItem())) {
					continue;
				}
				int take = Math.min(want, nested.getCount());
				ItemStack moving = nested.copyWithCount(take);
				ItemStack leftover = cache.insertStack(moving);
				int actuallyMoved = take - leftover.getCount();
				if (actuallyMoved > 0) {
					nested.shrink(actuallyMoved);
					if (nested.isEmpty()) {
						nestedSlots.set(s, ItemStack.EMPTY);
					}
					needed.put(moving.getItem(), want - actuallyMoved);
					totalExtracted += actuallyMoved;
					shulkerModified = true;
				}
			}

			if (shulkerModified) {
				shulkerStack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(nestedSlots));
				dirty = true;
			}
		}

		if (dirty) {
			container.setChanged();
		}
		return totalExtracted;
	}

	public static int extractSingleItem(
			ServerLevel level,
			BlockPos pos,
			Item targetItem,
			int maxAmount,
			SpriteCacheInventory cache
	) {
		if (targetItem == null || maxAmount <= 0) {
			return 0;
		}
		Map<Item, Integer> single = new java.util.HashMap<>();
		single.put(targetItem, maxAmount);
		return extractBatch(level, pos, single, cache);
	}

	public static boolean canFitEntireStack(ServerLevel level, BlockPos pos, ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return false;
		}
		Container container = resolveContainer(level, pos);
		if (container == null) {
			return false;
		}
		int needed = stack.getCount();
		int capacity = 0;
		for (int i = 0; i < container.getContainerSize(); i++) {
			ItemStack slot = container.getItem(i);
			if (slot.isEmpty() && container.canPlaceItem(i, stack)) {
				capacity += Math.min(container.getMaxStackSize(), stack.getMaxStackSize());
			} else if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, stack)) {
				int max = Math.min(container.getMaxStackSize(), slot.getMaxStackSize());
				if (slot.getCount() < max) {
					capacity += (max - slot.getCount());
				}
			}
			if (capacity >= needed) {
				return true;
			}
		}
		return false;
	}

	public static ItemStack depositSingleStack(ServerLevel level, BlockPos pos, ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return ItemStack.EMPTY;
		}
		Container container = resolveContainer(level, pos);
		if (container == null) {
			return stack;
		}
		ItemStack remaining = insertIntoContainer(container, stack);
		if (remaining.getCount() != stack.getCount()) {
			container.setChanged();
		}
		return remaining;
	}

	public static boolean hasFreeSpaceFor(ServerLevel level, BlockPos pos, ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return false;
		}
		Container container = resolveContainer(level, pos);
		if (container == null) {
			return false;
		}
		for (int i = 0; i < container.getContainerSize(); i++) {
			ItemStack slot = container.getItem(i);
			if (slot.isEmpty() && container.canPlaceItem(i, stack)) {
				return true;
			}
			if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, stack)) {
				int max = Math.min(container.getMaxStackSize(), slot.getMaxStackSize());
				if (slot.getCount() < max) {
					return true;
				}
			}
		}
		return false;
	}

	public static List<ItemStack> returnItemsToBoundChests(
			ServerLevel level,
			List<BlockPos> boundChests,
			List<ItemStack> stacks
	) {
		List<ItemStack> remaining = new ArrayList<>();
		for (ItemStack stack : stacks) {
			if (!stack.isEmpty()) {
				remaining.add(stack.copy());
			}
		}
		for (BlockPos chestPos : boundChests) {
			if (remaining.isEmpty()) {
				break;
			}
			Container container = resolveContainer(level, chestPos);
			if (container == null) {
				continue;
			}
			boolean dirty = false;
			List<ItemStack> nextRemaining = new ArrayList<>();
			for (ItemStack item : remaining) {
				ItemStack left = insertIntoContainer(container, item);
				if (left.getCount() != item.getCount()) {
					dirty = true;
				}
				if (!left.isEmpty()) {
					nextRemaining.add(left);
				}
			}
			if (dirty) {
				container.setChanged();
			}
			remaining = nextRemaining;
		}
		return remaining;
	}

	private static ItemStack insertIntoContainer(Container container, ItemStack incoming) {
		ItemStack remaining = incoming.copy();
		for (int i = 0; i < container.getContainerSize() && !remaining.isEmpty(); i++) {
			ItemStack slot = container.getItem(i);
			if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, remaining)) {
				int max = Math.min(container.getMaxStackSize(), slot.getMaxStackSize());
				int space = max - slot.getCount();
				if (space > 0) {
					int add = Math.min(space, remaining.getCount());
					slot.grow(add);
					remaining.shrink(add);
				}
			}
		}
		for (int i = 0; i < container.getContainerSize() && !remaining.isEmpty(); i++) {
			if (container.getItem(i).isEmpty() && container.canPlaceItem(i, remaining)) {
				int max = Math.min(container.getMaxStackSize(), remaining.getMaxStackSize());
				int add = Math.min(max, remaining.getCount());
				container.setItem(i, remaining.copyWithCount(add));
				remaining.shrink(add);
			}
		}
		return remaining;
	}

	private static boolean isShulkerItem(ItemStack stack) {
		return Block.byItem(stack.getItem()) instanceof ShulkerBoxBlock;
	}
}
