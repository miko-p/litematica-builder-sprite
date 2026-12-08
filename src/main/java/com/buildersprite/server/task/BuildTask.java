package com.buildersprite.server.task;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public record BuildTask(BlockPos pos, BlockState targetState, int deferCount) {
	public BuildTask(BlockPos pos, BlockState targetState) {
		this(pos.immutable(), targetState, 0);
	}

	public BuildTask deferred() {
		return new BuildTask(pos, targetState, deferCount + 1);
	}
}
