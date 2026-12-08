package com.buildersprite.server.entity;

import com.buildersprite.server.data.SpriteState;
import com.buildersprite.server.task.BlockPlacementRules;
import com.buildersprite.server.task.BuildTask;
import com.buildersprite.server.task.BuildTaskQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

public final class BuilderSpriteRuntime {
	private SpriteState state = SpriteState.IDLE;
	private final BuildTaskQueue queue = new BuildTaskQueue();

	private BuildTask activeTask;
	private BlockPlacementRules.PlacementEvaluation activeEvaluation;
	private Vec3 activeHoverPos;
	private BlockPos activeChestPos;

	private int placeCooldown = 0;
	private int stuckTicks = 0;
	private Vec3 lastProgressPos;
	private int stallPollCooldown = 0;
	private long lastFeedbackMs = 0L;

	private int completedCount = 0;
	private int blockedCount = 0;
	private int unsupportedSkippedCount = 0;
	private int repathCooldown = 0;
	private boolean legacyHatCleaned = false;

	public SpriteState getState() {
		return state;
	}

	public void setState(SpriteState state) {
		this.state = state;
		this.stuckTicks = 0;
		this.lastProgressPos = null;
	}

	public BuildTaskQueue getQueue() {
		return queue;
	}

	public BuildTask getActiveTask() {
		return activeTask;
	}

	public void setActiveTask(BuildTask activeTask) {
		this.activeTask = activeTask;
	}

	public BlockPlacementRules.PlacementEvaluation getActiveEvaluation() {
		return activeEvaluation;
	}

	public void setActiveEvaluation(BlockPlacementRules.PlacementEvaluation activeEvaluation) {
		this.activeEvaluation = activeEvaluation;
	}

	public Vec3 getActiveHoverPos() {
		return activeHoverPos;
	}

	public void setActiveHoverPos(Vec3 activeHoverPos) {
		this.activeHoverPos = activeHoverPos;
	}

	public BlockPos getActiveChestPos() {
		return activeChestPos;
	}

	public void setActiveChestPos(BlockPos activeChestPos) {
		this.activeChestPos = activeChestPos;
	}

	public int getPlaceCooldown() {
		return placeCooldown;
	}

	public void setPlaceCooldown(int placeCooldown) {
		this.placeCooldown = placeCooldown;
	}

	public void decrementPlaceCooldown() {
		if (placeCooldown > 0) {
			placeCooldown--;
		}
	}

	public int getStuckTicks() {
		return stuckTicks;
	}

	public void resetStuck() {
		this.stuckTicks = 0;
		this.lastProgressPos = null;
	}

	public int incrementStuckIfNotMoving(Vec3 currentPos) {
		if (lastProgressPos == null || currentPos.distanceToSqr(lastProgressPos) > 0.04) {
			lastProgressPos = currentPos;
			stuckTicks = 0;
		} else {
			stuckTicks++;
		}
		return stuckTicks;
	}

	public int getStallPollCooldown() {
		return stallPollCooldown;
	}

	public void setStallPollCooldown(int stallPollCooldown) {
		this.stallPollCooldown = stallPollCooldown;
	}

	public boolean canSendFeedback(long nowMs, long minIntervalMs) {
		if (nowMs - lastFeedbackMs >= minIntervalMs) {
			lastFeedbackMs = nowMs;
			return true;
		}
		return false;
	}

	public int getCompletedCount() {
		return completedCount;
	}

	public void incrementCompletedCount() {
		this.completedCount++;
	}

	public int getBlockedCount() {
		return blockedCount;
	}

	public void incrementBlockedCount() {
		this.blockedCount++;
	}

	public int getUnsupportedSkippedCount() {
		return unsupportedSkippedCount;
	}

	public void incrementUnsupportedSkippedCount() {
		this.unsupportedSkippedCount++;
	}

	public void resetSessionCounters() {
		completedCount = 0;
		blockedCount = 0;
		unsupportedSkippedCount = 0;
	}

	public void clearActiveTarget() {
		activeTask = null;
		activeEvaluation = null;
		activeHoverPos = null;
		activeChestPos = null;
		repathCooldown = 0;
		resetStuck();
	}

	public int getRepathCooldown() {
		return repathCooldown;
	}

	public void setRepathCooldown(int repathCooldown) {
		this.repathCooldown = repathCooldown;
	}

	public void decrementRepathCooldown() {
		if (repathCooldown > 0) {
			repathCooldown--;
		}
	}

	public boolean isLegacyHatCleaned() {
		return legacyHatCleaned;
	}

	public void markLegacyHatCleaned() {
		this.legacyHatCleaned = true;
	}
}
