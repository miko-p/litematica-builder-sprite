package com.buildersprite;

import com.buildersprite.server.task.BuildTask;
import com.buildersprite.server.task.BuildTaskQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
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
	void skipToFirstAvailableMovesMatchingMaterialToFront() {
		BuildTaskQueue queue = new BuildTaskQueue();
		BuildTask stone = new BuildTask(new BlockPos(0, 64, 0), Blocks.STONE.defaultBlockState());
		BuildTask oak = new BuildTask(new BlockPos(0, 65, 0), Blocks.OAK_PLANKS.defaultBlockState());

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
}
