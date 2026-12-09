package com.buildersprite;

import com.buildersprite.server.inventory.SpriteCacheInventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SpriteCacheInventoryTest {

	@BeforeAll
	static void setup() {
		TestBootstrap.ensureBootstrapped();
	}

	@Test
	void insertConsumeAndDrainAllPreserveExactCounts() {
		SpriteCacheInventory cache = new SpriteCacheInventory();
		ItemStack leftover1 = cache.insertStack(new ItemStack(Items.OAK_PLANKS, 40));
		ItemStack leftover2 = cache.insertStack(new ItemStack(Items.OAK_PLANKS, 30));

		assertTrue(leftover1.isEmpty());
		assertTrue(leftover2.isEmpty());
		assertEquals(70, cache.countItem(Items.OAK_PLANKS));

		assertTrue(cache.consumeItem(Items.OAK_PLANKS, 65));
		assertEquals(5, cache.countItem(Items.OAK_PLANKS));
		assertFalse(cache.consumeItem(Items.OAK_PLANKS, 10));

		List<ItemStack> drained = cache.drainAll();
		assertEquals(1, drained.size());
		assertEquals(5, drained.get(0).getCount());
		assertEquals(0, cache.countItem(Items.OAK_PLANKS));
	}

	@Test
	void enforcesFiveSlotCapacity() {
		assertEquals(5, SpriteCacheInventory.CAPACITY);
		SpriteCacheInventory cache = new SpriteCacheInventory();

		assertTrue(cache.insertStack(new ItemStack(Items.STONE, 64)).isEmpty());
		assertTrue(cache.insertStack(new ItemStack(Items.OAK_PLANKS, 64)).isEmpty());
		assertTrue(cache.insertStack(new ItemStack(Items.GLASS, 64)).isEmpty());
		assertTrue(cache.insertStack(new ItemStack(Items.COBBLESTONE, 64)).isEmpty());
		assertTrue(cache.insertStack(new ItemStack(Items.BRICKS, 64)).isEmpty());

		ItemStack sixthOverflow = cache.insertStack(new ItemStack(Items.DIRT, 16));
		assertEquals(16, sixthOverflow.getCount());
		assertEquals(0, cache.countItem(Items.DIRT));
	}

	@Test
	void evictionPrefersUnneededLeftoversAndNeverEvictsNeededItem() {
		SpriteCacheInventory cache = new SpriteCacheInventory();
		cache.insertStack(new ItemStack(Items.BRICKS, 12));      // slot 0: needed in higher layer only
		cache.insertStack(new ItemStack(Items.COBBLESTONE, 30)); // slot 1: needed in current layer
		cache.insertStack(new ItemStack(Items.OAK_PLANKS, 8));   // slot 2: completely unneeded leftover

		int evict1 = cache.findEvictionSlotIndex(
				Items.GLASS,
				Set.of(Items.COBBLESTONE, Items.GLASS),
				Set.of(Items.COBBLESTONE, Items.GLASS, Items.BRICKS)
		);
		assertEquals(2, evict1, "Should evict completely unneeded leftover (OAK_PLANKS) first");

		cache.extractSlot(2);
		int evict2 = cache.findEvictionSlotIndex(
				Items.GLASS,
				Set.of(Items.COBBLESTONE, Items.GLASS),
				Set.of(Items.COBBLESTONE, Items.GLASS, Items.BRICKS)
		);
		assertEquals(0, evict2, "Should evict higher-layer-only item (BRICKS) before current-layer item");

		List<Integer> ordered = cache.getEvictionCandidateIndices(
				Items.GLASS,
				Set.of(Items.COBBLESTONE, Items.GLASS),
				Set.of(Items.COBBLESTONE, Items.GLASS, Items.BRICKS)
		);
		assertEquals(List.of(0, 1), ordered);
	}
}
