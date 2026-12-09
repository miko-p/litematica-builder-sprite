package com.buildersprite.server.inventory;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SpriteCacheInventory {
	public static final int CAPACITY = 5;

	private final NonNullList<ItemStack> slots = NonNullList.withSize(CAPACITY, ItemStack.EMPTY);

	public SpriteCacheInventory() {
	}

	public SpriteCacheInventory(List<ItemStack> initial) {
		loadFrom(initial);
	}

	public void loadFrom(List<ItemStack> items) {
		for (int i = 0; i < CAPACITY; i++) {
			slots.set(i, ItemStack.EMPTY);
		}
		int idx = 0;
		for (ItemStack stack : items) {
			if (idx >= CAPACITY) {
				break;
			}
			if (stack != null && !stack.isEmpty()) {
				slots.set(idx++, stack.copy());
			}
		}
	}

	public ItemStack getSlot(int index) {
		if (index < 0 || index >= CAPACITY) {
			return ItemStack.EMPTY;
		}
		return slots.get(index);
	}

	public void setSlot(int index, ItemStack stack) {
		if (index < 0 || index >= CAPACITY) {
			return;
		}
		slots.set(index, stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
	}

	public List<ItemStack> toPersistentList() {
		List<ItemStack> out = new ArrayList<>();
		for (ItemStack stack : slots) {
			if (!stack.isEmpty()) {
				out.add(stack.copy());
			}
		}
		return out;
	}

	public int countItem(Item item) {
		int total = 0;
		for (ItemStack stack : slots) {
			if (!stack.isEmpty() && stack.is(item) && isPlainMaterialStack(stack)) {
				total += stack.getCount();
			}
		}
		return total;
	}

	public boolean consumeItem(Item item, int amount) {
		if (amount <= 0) {
			return true;
		}
		if (countItem(item) < amount) {
			return false;
		}
		int remaining = amount;
		for (int i = 0; i < CAPACITY && remaining > 0; i++) {
			ItemStack stack = slots.get(i);
			if (!stack.isEmpty() && stack.is(item) && isPlainMaterialStack(stack)) {
				int take = Math.min(remaining, stack.getCount());
				stack.shrink(take);
				remaining -= take;
				if (stack.isEmpty()) {
					slots.set(i, ItemStack.EMPTY);
				}
			}
		}
		return true;
	}

	public ItemStack insertStack(ItemStack incoming) {
		if (incoming.isEmpty()) {
			return ItemStack.EMPTY;
		}
		ItemStack remaining = incoming.copy();
		// Pass 1: merge with existing compatible stacks
		for (int i = 0; i < CAPACITY && !remaining.isEmpty(); i++) {
			ItemStack existing = slots.get(i);
			if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, remaining)) {
				int space = existing.getMaxStackSize() - existing.getCount();
				if (space > 0) {
					int add = Math.min(space, remaining.getCount());
					existing.grow(add);
					remaining.shrink(add);
				}
			}
		}
		// Pass 2: fill empty slots
		for (int i = 0; i < CAPACITY && !remaining.isEmpty(); i++) {
			if (slots.get(i).isEmpty()) {
				int add = Math.min(remaining.getMaxStackSize(), remaining.getCount());
				ItemStack placed = remaining.copyWithCount(add);
				slots.set(i, placed);
				remaining.shrink(add);
			}
		}
		return remaining;
	}

	public boolean hasSpaceFor(Item item) {
		for (ItemStack stack : slots) {
			if (stack.isEmpty()) {
				return true;
			}
			if (stack.is(item) && isPlainMaterialStack(stack) && stack.getCount() < stack.getMaxStackSize()) {
				return true;
			}
		}
		return false;
	}

	public int freeSlotCount() {
		int free = 0;
		for (ItemStack stack : slots) {
			if (stack.isEmpty()) {
				free++;
			}
		}
		return free;
	}

	public ItemStack peekDisplayStack(Item item) {
		for (ItemStack stack : slots) {
			if (!stack.isEmpty() && stack.is(item)) {
				return stack.copyWithCount(1);
			}
		}
		return new ItemStack(item);
	}

	public List<ItemStack> drainAll() {
		List<ItemStack> drained = new ArrayList<>();
		for (int i = 0; i < CAPACITY; i++) {
			ItemStack stack = slots.get(i);
			if (!stack.isEmpty()) {
				drained.add(stack.copy());
				slots.set(i, ItemStack.EMPTY);
			}
		}
		return drained;
	}

	public Map<Item, Integer> summarize() {
		Map<Item, Integer> summary = new LinkedHashMap<>();
		for (ItemStack stack : slots) {
			if (!stack.isEmpty()) {
				summary.merge(stack.getItem(), stack.getCount(), Integer::sum);
			}
		}
		return summary;
	}

	public ItemStack extractSlot(int index) {
		if (index < 0 || index >= CAPACITY) {
			return ItemStack.EMPTY;
		}
		ItemStack existing = slots.get(index);
		slots.set(index, ItemStack.EMPTY);
		return existing;
	}

	/**
	 * Returns slot indices ordered by eviction priority when making space for {@code neededItem}:
	 * 1. Items no longer needed anywhere in the queue.
	 * 2. Items not needed in the current lowest Y layer.
	 * 3. Remaining slots != {@code neededItem}, sorted ascending by stack count.
	 */
	public List<Integer> getEvictionCandidateIndices(Item neededItem, Set<Item> lowestLayerNeeded, Set<Item> anyQueueNeeded) {
		List<Integer> tier1 = new ArrayList<>();
		List<Integer> tier2 = new ArrayList<>();
		List<Integer> tier3 = new ArrayList<>();

		for (int i = 0; i < CAPACITY; i++) {
			ItemStack stack = slots.get(i);
			if (stack.isEmpty()) {
				continue;
			}
			Item item = stack.getItem();
			if (item == neededItem) {
				continue;
			}
			if (!anyQueueNeeded.contains(item)) {
				tier1.add(i);
			} else if (!lowestLayerNeeded.contains(item)) {
				tier2.add(i);
			} else {
				tier3.add(i);
			}
		}
		tier3.sort((a, b) -> Integer.compare(slots.get(a).getCount(), slots.get(b).getCount()));

		List<Integer> ordered = new ArrayList<>(tier1.size() + tier2.size() + tier3.size());
		ordered.addAll(tier1);
		ordered.addAll(tier2);
		ordered.addAll(tier3);
		return ordered;
	}

	public int findEvictionSlotIndex(Item neededItem, Set<Item> lowestLayerNeeded, Set<Item> anyQueueNeeded) {
		List<Integer> candidates = getEvictionCandidateIndices(neededItem, lowestLayerNeeded, anyQueueNeeded);
		return candidates.isEmpty() ? -1 : candidates.get(0);
	}

	public static boolean isPlainMaterialStack(ItemStack stack) {
		ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
		if (contents != null && contents.nonEmptyItemCopyStream().findAny().isPresent()) {
			return false;
		}
		return true;
	}
}
