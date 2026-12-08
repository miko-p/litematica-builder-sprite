package com.buildersprite.server.task;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public final class BuildTaskQueue {
	public static final int MAX_DEFER_PASSES = 3;

	private final Deque<BuildTask> pending = new ArrayDeque<>();
	private final List<BuildTask> deferred = new ArrayList<>();

	public void loadTasks(List<BuildTask> tasks, BlockPos referencePos, boolean replace) {
		if (replace) {
			pending.clear();
			deferred.clear();
		}
		Map<BlockPos, BuildTask> deduped = new HashMap<>();
		if (!replace) {
			for (BuildTask existing : pending) {
				deduped.put(existing.pos(), existing);
			}
			for (BuildTask existing : deferred) {
				deduped.put(existing.pos(), existing);
			}
			pending.clear();
			deferred.clear();
		}
		for (BuildTask task : tasks) {
			deduped.put(task.pos(), task);
		}
		List<BuildTask> sorted = new ArrayList<>(deduped.values());
		sorted.sort(Comparator.comparingInt((BuildTask t) -> t.pos().getY())
				.thenComparingDouble(t -> t.pos().distSqr(referencePos)));
		pending.addAll(sorted);
	}

	public BuildTask peek() {
		return pending.peekFirst();
	}

	public BuildTask poll() {
		return pending.pollFirst();
	}

	public List<BuildTask> peekLookahead(int maxCount) {
		List<BuildTask> result = new ArrayList<>(Math.min(maxCount, pending.size()));
		int i = 0;
		for (BuildTask task : pending) {
			if (i++ >= maxCount) {
				break;
			}
			result.add(task);
		}
		return result;
	}

	public boolean defer(BuildTask task) {
		BuildTask next = task.deferred();
		if (next.deferCount() > MAX_DEFER_PASSES) {
			return false;
		}
		deferred.add(next);
		return true;
	}

	public boolean promoteDeferred() {
		if (deferred.isEmpty()) {
			return false;
		}
		pending.addAll(deferred);
		deferred.clear();
		return true;
	}

	/**
	 * Moves the first task whose required item satisfies {@code canSupply} to the front of the queue.
	 */
	public boolean skipToFirstAvailable(Predicate<Item> canSupply) {
		if (pending.isEmpty()) {
			return false;
		}
		BuildTask found = null;
		List<BuildTask> skipped = new ArrayList<>();
		Iterator<BuildTask> it = pending.iterator();
		while (it.hasNext()) {
			BuildTask task = it.next();
			Item item = task.targetState().getBlock().asItem();
			if (canSupply.test(item)) {
				found = task;
				it.remove();
				break;
			}
		}
		if (found == null) {
			return false;
		}
		pending.addFirst(found);
		return true;
	}

	public void clear() {
		pending.clear();
		deferred.clear();
	}

	public boolean isEmpty() {
		return pending.isEmpty() && deferred.isEmpty();
	}

	public int remainingCount() {
		return pending.size() + deferred.size();
	}
}
