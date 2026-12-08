package com.buildersprite;

import com.buildersprite.server.entity.HoverPointFinder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class HoverPointFinderTest {

	@Test
	void prefersElevatedHoverPointsOverSameLevelOrBelow() {
		BlockPos target = new BlockPos(10, 64, 10);
		Vec3 spritePos = new Vec3(10.5, 65.0, 10.5);

		double aboveOne = HoverPointFinder.scoreCandidate(target, target.above(1), spritePos, true);
		double aboveTwo = HoverPointFinder.scoreCandidate(target, target.above(2), spritePos, true);
		double sameLevel = HoverPointFinder.scoreCandidate(target, target.east(1), spritePos, true);
		double below = HoverPointFinder.scoreCandidate(target, target.below(1).east(1), spritePos, true);

		assertTrue(aboveOne < sameLevel, "dy=1 should score better (lower) than dy=0");
		assertTrue(aboveTwo < sameLevel, "dy=2 should score better (lower) than dy=0");
		assertTrue(sameLevel < below, "dy=0 should score better than dy=-1");
	}

	@Test
	void rewardsCandidatesWithHeadroom() {
		BlockPos target = new BlockPos(0, 64, 0);
		BlockPos cand = target.above(1);
		Vec3 spritePos = new Vec3(0.5, 65.5, 0.5);

		double withHeadroom = HoverPointFinder.scoreCandidate(target, cand, spritePos, true);
		double withoutHeadroom = HoverPointFinder.scoreCandidate(target, cand, spritePos, false);

		assertTrue(withHeadroom < withoutHeadroom);
	}
}
