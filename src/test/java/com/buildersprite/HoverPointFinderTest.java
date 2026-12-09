package com.buildersprite;

import com.buildersprite.server.entity.BuilderSpriteRuntime;
import com.buildersprite.server.entity.HoverPointFinder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

	@Test
	void travelProgressTracksOscillationWithoutResettingNoProgressCounter() {
		BuilderSpriteRuntime runtime = new BuilderSpriteRuntime();
		Vec3 target = new Vec3(10.0, 65.0, 10.0);

		runtime.recordTravelTick(new Vec3(0.0, 65.0, 10.0), target);
		runtime.recordTravelTick(new Vec3(0.3, 65.0, 10.3), target);
		runtime.recordTravelTick(new Vec3(-0.2, 65.0, 9.8), target);

		assertEquals(3, runtime.getTravelTicks());
		assertTrue(runtime.getNoProgressTicks() >= 1, "Oscillating around same distance must not reset noProgressTicks");

		runtime.recordTravelTick(new Vec3(4.0, 65.0, 10.0), target);
		assertEquals(0, runtime.getNoProgressTicks(), "Genuine progress toward target must reset noProgressTicks");
	}
}
