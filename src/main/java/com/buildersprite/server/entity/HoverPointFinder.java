package com.buildersprite.server.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class HoverPointFinder {
	private HoverPointFinder() {
	}

	private record ScoredCandidate(Vec3 pos, double score) {
	}

	public static double scoreCandidate(BlockPos targetPos, BlockPos candPos, Vec3 currentPos, boolean hasHeadroom) {
		int dy = candPos.getY() - targetPos.getY();
		double heightScore;
		if (dy == 1 || dy == 2) {
			heightScore = -24.0;
		} else if (dy == 3) {
			heightScore = -14.0;
		} else if (dy == 0) {
			heightScore = 8.0;
		} else if (dy > 3) {
			heightScore = -6.0;
		} else {
			heightScore = 18.0;
		}

		double headroomBonus = hasHeadroom ? -3.0 : 0.0;
		Vec3 candCenter = new Vec3(candPos.getX() + 0.5, candPos.getY() + 0.35, candPos.getZ() + 0.5);
		double distCost = candCenter.distanceToSqr(currentPos) * 0.35;
		return heightScore + headroomBonus + distCost;
	}

	public static Vec3 findHoverPoint(
			Level level,
			Allay allay,
			BlockPos targetPos,
			BlockPos secondaryPos,
			double reachDistance
	) {
		double safeReach = Math.max(1.5, reachDistance - 0.35);
		double safeReachSq = safeReach * safeReach;
		Vec3 center = Vec3.atCenterOf(targetPos);
		Vec3 current = allay.position();
		EntityDimensions dims = allay.getDimensions(allay.getPose());

		AABB targetBox = new AABB(targetPos);
		AABB secondaryBox = secondaryPos != null ? new AABB(secondaryPos) : null;

		List<ScoredCandidate> candidates = new ArrayList<>();
		int r = (int) Math.floor(safeReach);
		int minDy = -1;
		int maxDy = Math.min(3, r);

		for (int dy = minDy; dy <= maxDy; dy++) {
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					BlockPos candPos = targetPos.offset(dx, dy, dz);
					if (candPos.equals(targetPos) || (secondaryPos != null && candPos.equals(secondaryPos))) {
						continue;
					}
					if (!level.isLoaded(candPos)) {
						continue;
					}
					if (!level.getBlockState(candPos).getCollisionShape(level, candPos).isEmpty()) {
						continue;
					}
					Vec3 candCenter = new Vec3(candPos.getX() + 0.5, candPos.getY() + 0.35, candPos.getZ() + 0.5);
					if (candCenter.distanceToSqr(center) > safeReachSq) {
						continue;
					}
					AABB box = dims.makeBoundingBox(candCenter);
					AABB safetyBox = box.inflate(0.15);
					if (safetyBox.intersects(targetBox) || (secondaryBox != null && safetyBox.intersects(secondaryBox))) {
						continue;
					}
					if (level.noCollision(allay, box)) {
						boolean hasHeadroom = level.isLoaded(candPos.above())
								&& level.noCollision(allay, dims.makeBoundingBox(candCenter.add(0, 0.8, 0)));
						double score = scoreCandidate(targetPos, candPos, current, hasHeadroom);
						candidates.add(new ScoredCandidate(candCenter, score));
					}
				}
			}
		}

		if (candidates.isEmpty()) {
			return null;
		}
		candidates.sort(Comparator.comparingDouble(ScoredCandidate::score));
		return candidates.get(0).pos();
	}
}
