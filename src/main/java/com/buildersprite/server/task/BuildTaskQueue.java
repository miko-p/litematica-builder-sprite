package com.buildersprite.server.task;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

public final class BuildTaskQueue {
	public static final int MAX_DEFER_PASSES = 3;

	private final NavigableMap<Integer, List<BuildTask>> layersByY = new TreeMap<>();
	private final NavigableMap<Integer, List<BuildTask>> deferredByY = new TreeMap<>();

	public void loadTasks(List<BuildTask> tasks, BlockPos referencePos, boolean replace) {
		if (replace) {
			layersByY.clear();
			deferredByY.clear();
		}
		Map<BlockPos, BuildTask> deduped = new HashMap<>();
		if (!replace) {
			for (List<BuildTask> bucket : layersByY.values()) {
				for (BuildTask existing : bucket) {
					deduped.put(existing.pos(), existing);
				}
			}
			for (List<BuildTask> bucket : deferredByY.values()) {
				for (BuildTask existing : bucket) {
					deduped.put(existing.pos(), existing);
				}
			}
			layersByY.clear();
			deferredByY.clear();
		}
		for (BuildTask task : tasks) {
			deduped.put(task.pos(), task);
		}
		List<BuildTask> sorted = new ArrayList<>(deduped.values());
		sorted.sort(Comparator.comparingInt((BuildTask t) -> t.pos().getY())
				.thenComparingDouble(t -> t.pos().distSqr(referencePos)));
		for (BuildTask task : sorted) {
			layersByY.computeIfAbsent(task.pos().getY(), y -> new ArrayList<>()).add(task);
		}
	}

	public Integer lowestActiveY() {
		while (true) {
			Integer pendingMin = layersByY.isEmpty() ? null : layersByY.firstKey();
			Integer deferredMin = deferredByY.isEmpty() ? null : deferredByY.firstKey();
			if (pendingMin == null && deferredMin == null) {
				return null;
			}
			if (deferredMin != null && (pendingMin == null || deferredMin <= pendingMin)) {
				List<BuildTask> promoted = deferredByY.remove(deferredMin);
				if (promoted != null && !promoted.isEmpty()) {
					layersByY.computeIfAbsent(deferredMin, y -> new ArrayList<>()).addAll(promoted);
				}
				continue;
			}
			return pendingMin;
		}
	}

	public BuildTask peek() {
		Integer minY = lowestActiveY();
		if (minY == null) {
			return null;
		}
		List<BuildTask> bucket = layersByY.get(minY);
		return (bucket == null || bucket.isEmpty()) ? null : bucket.get(0);
	}

	public BuildTask poll() {
		Integer minY = lowestActiveY();
		if (minY == null) {
			return null;
		}
		List<BuildTask> bucket = layersByY.get(minY);
		if (bucket == null || bucket.isEmpty()) {
			layersByY.remove(minY);
			return null;
		}
		BuildTask task = bucket.remove(0);
		if (bucket.isEmpty()) {
			layersByY.remove(minY);
		}
		return task;
	}

	/**
	 * Dynamically selects the best next task strictly within the lowest active Y layer:
	 * 1. Strongly prefers tasks already within reach whose material is cached (build cluster without flying).
	 * 2. Next prefers cached tasks nearest to {@code currentPos}.
	 * 3. Otherwise picks the nearest task in the lowest active Y layer.
	 */
	public BuildTask pollNearestInLowestLayer(
			Vec3 currentPos,
			double reachDistance,
			Predicate<BuildTask> isCached
	) {
		Integer minY = lowestActiveY();
		if (minY == null) {
			return null;
		}
		List<BuildTask> bucket = layersByY.get(minY);
		if (bucket == null || bucket.isEmpty()) {
			layersByY.remove(minY);
			return null;
		}
		double reachSq = reachDistance * reachDistance;
		int bestIdx = 0;
		double bestScore = Double.MAX_VALUE;
		for (int i = 0; i < bucket.size(); i++) {
			BuildTask task = bucket.get(i);
			double distSq = Vec3.atCenterOf(task.pos()).distanceToSqr(currentPos);
			boolean cached = isCached.test(task);
			boolean inReach = distSq <= reachSq;
			double score = (inReach && cached ? -200000.0 : (cached ? -100000.0 : 0.0)) + distSq;
			if (score < bestScore) {
				bestScore = score;
				bestIdx = i;
			}
		}
		BuildTask chosen = bucket.remove(bestIdx);
		if (bucket.isEmpty()) {
			layersByY.remove(minY);
		}
		return chosen;
	}

	/**
	 * Searches strictly within the lowest active Y layer for a task that is either cached
	 * or supplyable from bound chests. Never jumps to higher Y layers.
	 */
	public BuildTask pollSupplyableInLowestLayer(
			Vec3 currentPos,
			double reachDistance,
			Predicate<BuildTask> isCached,
			Predicate<BuildTask> isSupplyable
	) {
		Integer minY = lowestActiveY();
		if (minY == null) {
			return null;
		}
		List<BuildTask> bucket = layersByY.get(minY);
		if (bucket == null || bucket.isEmpty()) {
			layersByY.remove(minY);
			return null;
		}
		double reachSq = reachDistance * reachDistance;
		int bestIdx = -1;
		double bestScore = Double.MAX_VALUE;
		for (int i = 0; i < bucket.size(); i++) {
			BuildTask task = bucket.get(i);
			boolean cached = isCached.test(task);
			boolean supplyable = cached || isSupplyable.test(task);
			if (!supplyable) {
				continue;
			}
			double distSq = Vec3.atCenterOf(task.pos()).distanceToSqr(currentPos);
			boolean inReach = distSq <= reachSq;
			double score = (inReach && cached ? -200000.0 : (cached ? -100000.0 : 0.0)) + distSq;
			if (score < bestScore) {
				bestScore = score;
				bestIdx = i;
			}
		}
		if (bestIdx < 0) {
			return null;
		}
		BuildTask chosen = bucket.remove(bestIdx);
		if (bucket.isEmpty()) {
			layersByY.remove(minY);
		}
		return chosen;
	}

	public void putBack(BuildTask task) {
		if (task == null) {
			return;
		}
		List<BuildTask> bucket = layersByY.computeIfAbsent(task.pos().getY(), y -> new ArrayList<>());
		for (BuildTask existing : bucket) {
			if (existing.pos().equals(task.pos())) {
				return;
			}
		}
		bucket.add(task);
	}

	public List<BuildTask> peekLookahead(int maxCount) {
		return peekLookahead(maxCount, Vec3.ZERO);
	}

	public List<BuildTask> peekLookahead(int maxCount, Vec3 currentPos) {
		List<BuildTask> result = new ArrayList<>(Math.min(maxCount, remainingCount()));
		boolean firstLayer = true;
		for (List<BuildTask> bucket : layersByY.values()) {
			if (result.size() >= maxCount) {
				break;
			}
			List<BuildTask> ordered = bucket;
			if (firstLayer && bucket.size() > 1) {
				ordered = new ArrayList<>(bucket);
				ordered.sort(Comparator.comparingDouble(t -> Vec3.atCenterOf(t.pos()).distanceToSqr(currentPos)));
			}
			firstLayer = false;
			for (BuildTask task : ordered) {
				result.add(task);
				if (result.size() >= maxCount) {
					break;
				}
			}
		}
		return result;
	}

	public Set<Item> collectNeededItems(int maxCount, boolean lowestLayerOnly) {
		Set<Item> items = new HashSet<>();
		if (lowestLayerOnly) {
			Integer minY = lowestActiveY();
			if (minY == null) {
				return items;
			}
			List<BuildTask> bucket = layersByY.get(minY);
			if (bucket != null) {
				int count = 0;
				for (BuildTask task : bucket) {
					if (count++ >= maxCount) {
						break;
					}
					items.add(task.targetState().getBlock().asItem());
				}
			}
			return items;
		}
		for (BuildTask task : peekLookahead(maxCount, Vec3.ZERO)) {
			items.add(task.targetState().getBlock().asItem());
		}
		for (List<BuildTask> bucket : deferredByY.values()) {
			for (BuildTask task : bucket) {
				items.add(task.targetState().getBlock().asItem());
			}
		}
		return items;
	}

	public boolean defer(BuildTask task) {
		BuildTask next = task.deferred();
		if (next.deferCount() > MAX_DEFER_PASSES) {
			return false;
		}
		deferredByY.computeIfAbsent(task.pos().getY(), y -> new ArrayList<>()).add(next);
		return true;
	}

	public boolean promoteDeferred() {
		if (deferredByY.isEmpty()) {
			return false;
		}
		Integer deferredMin = deferredByY.firstKey();
		List<BuildTask> promoted = deferredByY.remove(deferredMin);
		if (promoted != null && !promoted.isEmpty()) {
			layersByY.computeIfAbsent(deferredMin, y -> new ArrayList<>()).addAll(promoted);
			return true;
		}
		return false;
	}

	/**
	 * Moves the first task in the lowest active Y layer whose required item satisfies {@code canSupply}
	 * to the front of that layer's bucket. Never jumps across Y layers.
	 */
	public boolean skipToFirstAvailable(Predicate<Item> canSupply) {
		Integer minY = lowestActiveY();
		if (minY == null) {
			return false;
		}
		List<BuildTask> bucket = layersByY.get(minY);
		if (bucket == null || bucket.isEmpty()) {
			return false;
		}
		for (int i = 0; i < bucket.size(); i++) {
			BuildTask task = bucket.get(i);
			if (canSupply.test(task.targetState().getBlock().asItem())) {
				if (i > 0) {
					bucket.remove(i);
					bucket.add(0, task);
				}
				return true;
			}
		}
		return false;
	}

	public void clear() {
		layersByY.clear();
		deferredByY.clear();
	}

	public boolean isEmpty() {
		return layersByY.isEmpty() && deferredByY.isEmpty();
	}

	public int remainingCount() {
		int total = 0;
		for (List<BuildTask> bucket : layersByY.values()) {
			total += bucket.size();
		}
		for (List<BuildTask> bucket : deferredByY.values()) {
			total += bucket.size();
		}
		return total;
	}
}
