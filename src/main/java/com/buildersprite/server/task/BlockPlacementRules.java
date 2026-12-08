package com.buildersprite.server.task;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BarrierBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CommandBlock;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SpawnerBlock;
import net.minecraft.world.level.block.StructureBlock;
import net.minecraft.world.level.block.StructureVoidBlock;
import net.minecraft.world.level.block.TurtleEggBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.Fluids;

public final class BlockPlacementRules {
	public enum PlacementStatus {
		PLACEABLE,
		ALREADY_DONE,
		SKIP_UNBUILDABLE,
		SKIP_SECONDARY_PART,
		BLOCKED_CONFLICT,
		DEFER_UNSUPPORTED
	}

	public record PlacementEvaluation(
			PlacementStatus status,
			BlockState normalizedPrimary,
			Item requiredItem,
			int requiredCount,
			BlockPos secondaryPos,
			BlockState secondaryState
	) {
		public static PlacementEvaluation simple(PlacementStatus status) {
			return new PlacementEvaluation(status, null, Items.AIR, 0, null, null);
		}
	}

	private BlockPlacementRules() {
	}

	public static boolean isUnbuildable(BlockState state) {
		if (state == null || state.isAir()) {
			return true;
		}
		Block block = state.getBlock();
		if (block == Blocks.BEDROCK
				|| block instanceof LiquidBlock
				|| block instanceof CommandBlock
				|| block instanceof BarrierBlock
				|| block instanceof StructureBlock
				|| block instanceof StructureVoidBlock
				|| block instanceof JigsawBlock
				|| block instanceof LightBlock
				|| block instanceof SpawnerBlock
				|| block instanceof EndPortalBlock
				|| block instanceof EndPortalFrameBlock
				|| block instanceof NetherPortalBlock
				|| block instanceof BaseFireBlock
				|| block instanceof BubbleColumnBlock) {
			return true;
		}
		return block.asItem() == Items.AIR;
	}

	public static PlacementEvaluation evaluateInLevel(ServerLevel level, BlockPos pos, BlockState targetState) {
		if (isUnbuildable(targetState)) {
			return PlacementEvaluation.simple(PlacementStatus.SKIP_UNBUILDABLE);
		}
		BlockState existingPrimary = level.getBlockState(pos);
		boolean waterSource = existingPrimary.getFluidState().isSource()
				&& existingPrimary.getFluidState().is(Fluids.WATER);

		BlockPos secondaryPos = computeSecondaryPos(pos, targetState);
		BlockState existingSecondary = null;
		if (secondaryPos != null) {
			if (!level.isLoaded(secondaryPos)) {
				return PlacementEvaluation.simple(PlacementStatus.DEFER_UNSUPPORTED);
			}
			existingSecondary = level.getBlockState(secondaryPos);
		}

		BlockState normalized = normalizeWaterlogging(targetState, waterSource);
		boolean canSurvive = normalized.canSurvive(level, pos);
		return evaluate(pos, targetState, existingPrimary, existingSecondary, waterSource, canSurvive);
	}

	public static PlacementEvaluation evaluate(
			BlockPos pos,
			BlockState targetState,
			BlockState existingPrimary,
			BlockState existingSecondary,
			boolean primaryWaterSource,
			boolean canSurvive
	) {
		if (isUnbuildable(targetState)) {
			return PlacementEvaluation.simple(PlacementStatus.SKIP_UNBUILDABLE);
		}

		BlockState normalized = normalizeWaterlogging(targetState, primaryWaterSource);

		// Secondary half of two-block structures is handled atomically by the primary half.
		if (normalized.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
				&& normalized.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
			return PlacementEvaluation.simple(PlacementStatus.SKIP_SECONDARY_PART);
		}
		if (normalized.hasProperty(BlockStateProperties.BED_PART)
				&& normalized.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) {
			return PlacementEvaluation.simple(PlacementStatus.SKIP_SECONDARY_PART);
		}

		// Two-block structure: door / double plant
		if (normalized.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
			BlockPos upperPos = pos.above();
			BlockState upperState = normalized.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
			if (existingPrimary.equals(normalized) && existingSecondary != null && existingSecondary.equals(upperState)) {
				return PlacementEvaluation.simple(PlacementStatus.ALREADY_DONE);
			}
			boolean primaryOk = isReplaceableOrMatches(existingPrimary, normalized);
			boolean secondaryOk = existingSecondary != null && isReplaceableOrMatches(existingSecondary, upperState);
			if (!primaryOk || !secondaryOk) {
				return PlacementEvaluation.simple(PlacementStatus.BLOCKED_CONFLICT);
			}
			if (!canSurvive) {
				return PlacementEvaluation.simple(PlacementStatus.DEFER_UNSUPPORTED);
			}
			return new PlacementEvaluation(
					PlacementStatus.PLACEABLE,
					normalized,
					normalized.getBlock().asItem(),
					1,
					upperPos,
					upperState
			);
		}

		// Two-block structure: bed
		if (normalized.hasProperty(BlockStateProperties.BED_PART) && normalized.hasProperty(BedBlock.FACING)) {
			BlockPos headPos = pos.relative(normalized.getValue(BedBlock.FACING));
			BlockState headState = normalized.setValue(BlockStateProperties.BED_PART, BedPart.HEAD);
			if (existingPrimary.equals(normalized) && existingSecondary != null && existingSecondary.equals(headState)) {
				return PlacementEvaluation.simple(PlacementStatus.ALREADY_DONE);
			}
			boolean primaryOk = isReplaceableOrMatches(existingPrimary, normalized);
			boolean secondaryOk = existingSecondary != null && isReplaceableOrMatches(existingSecondary, headState);
			if (!primaryOk || !secondaryOk) {
				return PlacementEvaluation.simple(PlacementStatus.BLOCKED_CONFLICT);
			}
			if (!canSurvive) {
				return PlacementEvaluation.simple(PlacementStatus.DEFER_UNSUPPORTED);
			}
			return new PlacementEvaluation(
					PlacementStatus.PLACEABLE,
					normalized,
					normalized.getBlock().asItem(),
					1,
					headPos,
					headState
			);
		}

		if (existingPrimary.equals(normalized)) {
			return PlacementEvaluation.simple(PlacementStatus.ALREADY_DONE);
		}

		// Double slab merging: if a matching single slab already exists, placing double slab costs 1 slab.
		if (normalized.getBlock() instanceof SlabBlock
				&& normalized.hasProperty(SlabBlock.TYPE)
				&& normalized.getValue(SlabBlock.TYPE) == SlabType.DOUBLE) {
			if (existingPrimary.is(normalized.getBlock())
					&& existingPrimary.hasProperty(SlabBlock.TYPE)
					&& existingPrimary.getValue(SlabBlock.TYPE) != SlabType.DOUBLE) {
				return new PlacementEvaluation(
						PlacementStatus.PLACEABLE,
						normalized,
						normalized.getBlock().asItem(),
						1,
						null,
						null
				);
			}
			if (!isReplaceable(existingPrimary)) {
				return PlacementEvaluation.simple(PlacementStatus.BLOCKED_CONFLICT);
			}
			return new PlacementEvaluation(
					PlacementStatus.PLACEABLE,
					normalized,
					normalized.getBlock().asItem(),
					2,
					null,
					null
			);
		}

		// Conservative safety mode: never break or overwrite non-replaceable blocks.
		if (!isReplaceable(existingPrimary)) {
			return PlacementEvaluation.simple(PlacementStatus.BLOCKED_CONFLICT);
		}

		if (!canSurvive) {
			return PlacementEvaluation.simple(PlacementStatus.DEFER_UNSUPPORTED);
		}

		int cost = computeMultiItemCost(normalized);
		return new PlacementEvaluation(
				PlacementStatus.PLACEABLE,
				normalized,
				normalized.getBlock().asItem(),
				cost,
				null,
				null
		);
	}

	public static int computeMultiItemCost(BlockState state) {
		if (state.getBlock() instanceof SlabBlock
				&& state.hasProperty(SlabBlock.TYPE)
				&& state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE) {
			return 2;
		}
		if (state.getBlock() instanceof CandleBlock && state.hasProperty(BlockStateProperties.CANDLES)) {
			return state.getValue(BlockStateProperties.CANDLES);
		}
		if (state.getBlock() instanceof SeaPickleBlock && state.hasProperty(BlockStateProperties.PICKLES)) {
			return state.getValue(BlockStateProperties.PICKLES);
		}
		if (state.getBlock() instanceof SnowLayerBlock && state.hasProperty(BlockStateProperties.LAYERS)) {
			return state.getValue(BlockStateProperties.LAYERS);
		}
		if (state.getBlock() instanceof TurtleEggBlock && state.hasProperty(BlockStateProperties.EGGS)) {
			return state.getValue(BlockStateProperties.EGGS);
		}
		if (state.hasProperty(BlockStateProperties.FLOWER_AMOUNT)) {
			return state.getValue(BlockStateProperties.FLOWER_AMOUNT);
		}
		return 1;
	}

	public static BlockState normalizeWaterlogging(BlockState state, boolean primaryWaterSource) {
		if (state.hasProperty(BlockStateProperties.WATERLOGGED)
				&& state.getValue(BlockStateProperties.WATERLOGGED)
				&& !primaryWaterSource) {
			return state.setValue(BlockStateProperties.WATERLOGGED, false);
		}
		return state;
	}

	private static BlockPos computeSecondaryPos(BlockPos pos, BlockState targetState) {
		if (targetState.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
				&& targetState.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
			return pos.above();
		}
		if (targetState.hasProperty(BlockStateProperties.BED_PART)
				&& targetState.getValue(BlockStateProperties.BED_PART) == BedPart.FOOT
				&& targetState.hasProperty(BedBlock.FACING)) {
			return pos.relative(targetState.getValue(BedBlock.FACING));
		}
		return null;
	}

	private static boolean isReplaceable(BlockState existing) {
		return existing.isAir() || existing.canBeReplaced();
	}

	private static boolean isReplaceableOrMatches(BlockState existing, BlockState target) {
		return existing.equals(target) || isReplaceable(existing);
	}
}
