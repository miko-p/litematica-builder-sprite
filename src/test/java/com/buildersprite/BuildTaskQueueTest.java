package com.buildersprite;

import com.buildersprite.server.task.BuildTask;
import com.buildersprite.server.task.BuildTaskQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BuildTaskQueueTest {

	@BeforeAll
	static void setup() {
		TestBootstrap.ensureBootstrapped();
	}

	@Test
	void sortsByYAscendingThenNearestDistance() {
		BuildTaskQueue queue = new BuildTaskQueue();
		BlockPos ref = new BlockPos(0, 64, 0);

		BuildTask highNear = new BuildTask(new BlockPos(1, 66, 0), Blocks.STONE.defaultBlockState());
		BuildTask lowFar = new BuildTask(new BlockPos(10, 64, 0), Blocks.STONE.defaultBlockState());
		BuildTask lowNear = new BuildTask(new BlockPos(2, 64, 0), Blocks.STONE.defaultBlockState());

		queue.loadTasks(List.of(highNear, lowFar, lowNear), ref, true);

		assertEquals(lowNear.pos(), queue.poll().pos());
		assertEquals(lowFar.pos(), queue.poll().pos());
		assertEquals(highNear.pos(), queue.poll().pos());
	}

	@Test
	void skipToFirstAvailableMovesMatchingMaterialToFrontWithinSameLayer() {
		BuildTaskQueue queue = new BuildTaskQueue();
		BuildTask stone = new BuildTask(new BlockPos(0, 64, 0), Blocks.STONE.defaultBlockState());
		BuildTask oak = new BuildTask(new BlockPos(1, 64, 0), Blocks.OAK_PLANKS.defaultBlockState());

		queue.loadTasks(List.of(stone, oak), BlockPos.ZERO, true);
		boolean skipped = queue.skipToFirstAvailable(item -> item == Items.OAK_PLANKS);

		assertTrue(skipped);
		assertEquals(oak.pos(), queue.peek().pos());
	}

	@Test
	void deferCapsAfterMaxPasses() {
		BuildTaskQueue queue = new BuildTaskQueue();
		BuildTask task = new BuildTask(BlockPos.ZERO, Blocks.TORCH.defaultBlockState());

		for (int i = 0; i < BuildTaskQueue.MAX_DEFER_PASSES; i++) {
			assertTrue(queue.defer(task));
			assertTrue(queue.promoteDeferred());
			task = queue.poll();
		}
		assertFalse(queue.defer(task));
	}

	@Test
	void sweepsNearestWallConsecutivelyInHollowBuilding() {
		BuildTaskQueue queue = new BuildTaskQueue();
		BuildTask west1 = new BuildTask(new BlockPos(0, 64, 0), Blocks.STONE.defaultBlockState());
		BuildTask west2 = new BuildTask(new BlockPos(0, 64, 2), Blocks.STONE.defaultBlockState());
		BuildTask east1 = new BuildTask(new BlockPos(20, 64, 0), Blocks.STONE.defaultBlockState());
		BuildTask east2 = new BuildTask(new BlockPos(20, 64, 2), Blocks.STONE.defaultBlockState());

		// Reference pos is equidistant (x=10) so static load order alternates or mixes sides
		queue.loadTasks(List.of(east1, west1, east2, west2), new BlockPos(10, 64, 1), true);

		// Sprite starts near west wall (x=1, z=0) -> must finish both west blocks before crossing to east wall
		Vec3 spritePos = new Vec3(1.0, 65.0, 0.5);
		BuildTask first = queue.pollNearestInLowestLayer(spritePos, 4.5, t -> true);
		assertEquals(west1.pos(), first.pos());

		BuildTask second = queue.pollNearestInLowestLayer(Vec3.atCenterOf(first.pos()).add(0, 1, 0), 4.5, t -> true);
		assertEquals(west2.pos(), second.pos());
	}

	@Test
	void strictBottomUpNeverJumpsToHigherLayerWhenLowestHasMissingMaterial() {
		BuildTaskQueue queue = new BuildTaskQueue();
		BuildTask layer64Missing = new BuildTask(new BlockPos(0, 64, 0), Blocks.STONE.defaultBlockState());
		BuildTask layer65Available = new BuildTask(new BlockPos(0, 65, 0), Blocks.OAK_PLANKS.defaultBlockState());

		queue.loadTasks(List.of(layer64Missing, layer65Available), BlockPos.ZERO, true);

		BuildTask found = queue.pollSupplyableInLowestLayer(
				Vec3.ZERO,
				4.5,
				t -> t.targetState().getBlock().asItem() == Items.OAK_PLANKS,
				t -> t.targetState().getBlock().asItem() == Items.OAK_PLANKS
		);
		assertNull(found, "Must NOT jump to Y=65 while Y=64 still has tasks");
	}

	@Test
	void deferredLowestLayerTasksPromoteBeforeAdvancingToNextY() {
		BuildTaskQueue queue = new BuildTaskQueue();
		BuildTask layer64Torch = new BuildTask(new BlockPos(0, 64, 0), Blocks.TORCH.defaultBlockState());
		BuildTask layer65Stone = new BuildTask(new BlockPos(0, 65, 0), Blocks.STONE.defaultBlockState());

		queue.loadTasks(List.of(layer64Torch, layer65Stone), BlockPos.ZERO, true);

		BuildTask polled = queue.pollNearestInLowestLayer(Vec3.ZERO, 4.5, t -> true);
		assertEquals(layer64Torch.pos(), polled.pos());
		assertTrue(queue.defer(polled));

		BuildTask next = queue.pollNearestInLowestLayer(Vec3.ZERO, 4.5, t -> true);
		assertEquals(layer64Torch.pos(), next.pos(), "Deferred Y=64 task must retry before advancing to Y=65");
	}

	@Test
	void finishesCachedMaterialsInLayerBeforeSwitchingToSixthMaterial() {
		BuildTaskQueue queue = new BuildTaskQueue();
		BuildTask uncachedNearby = new BuildTask(new BlockPos(1, 64, 0), Blocks.GLASS.defaultBlockState());
		BuildTask cachedFarther = new BuildTask(new BlockPos(12, 64, 0), Blocks.STONE.defaultBlockState());
		BuildTask higherLayer = new BuildTask(new BlockPos(1, 65, 0), Blocks.STONE.defaultBlockState());

		queue.loadTasks(List.of(uncachedNearby, cachedFarther, higherLayer), BlockPos.ZERO, true);

		BuildTask chosen = queue.pollNearestInLowestLayer(
				new Vec3(0.5, 65.0, 0.5),
				4.5,
				t -> t.targetState().getBlock().asItem() == Items.STONE
		);
		assertEquals(cachedFarther.pos(), chosen.pos(), "Should drain cached materials on Y=64 before fetching uncached 6th material");
	}
}
