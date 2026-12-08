package com.buildersprite;

import com.buildersprite.server.task.BlockPlacementRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BlockPlacementRulesTest {

	@BeforeAll
	static void setup() {
		TestBootstrap.ensureBootstrapped();
	}

	@Test
	void doubleSlabCostsTwoOnAirAndOneOnSingleSlab() {
		BlockState doubleSlab = Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE);
		BlockState singleSlab = Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);

		var onAir = BlockPlacementRules.evaluate(BlockPos.ZERO, doubleSlab, Blocks.AIR.defaultBlockState(), null, false, true);
		assertEquals(BlockPlacementRules.PlacementStatus.PLACEABLE, onAir.status());
		assertEquals(2, onAir.requiredCount());
		assertEquals(Items.OAK_SLAB, onAir.requiredItem());

		var onSingle = BlockPlacementRules.evaluate(BlockPos.ZERO, doubleSlab, singleSlab, null, false, true);
		assertEquals(BlockPlacementRules.PlacementStatus.PLACEABLE, onSingle.status());
		assertEquals(1, onSingle.requiredCount());
	}

	@Test
	void waterloggedStrippedWithoutWaterSourceAndPreservedWithWaterSource() {
		BlockState waterloggedStairs = Blocks.OAK_STAIRS.defaultBlockState()
				.setValue(StairBlock.FACING, Direction.NORTH)
				.setValue(BlockStateProperties.WATERLOGGED, true);

		var noSource = BlockPlacementRules.evaluate(BlockPos.ZERO, waterloggedStairs, Blocks.AIR.defaultBlockState(), null, false, true);
		assertEquals(BlockPlacementRules.PlacementStatus.PLACEABLE, noSource.status());
		assertFalse(noSource.normalizedPrimary().getValue(BlockStateProperties.WATERLOGGED));

		var withSource = BlockPlacementRules.evaluate(BlockPos.ZERO, waterloggedStairs, Blocks.WATER.defaultBlockState(), null, true, true);
		assertEquals(BlockPlacementRules.PlacementStatus.PLACEABLE, withSource.status());
		assertTrue(withSource.normalizedPrimary().getValue(BlockStateProperties.WATERLOGGED));
	}

	@Test
	void conservativeModeSkipsMismatchedSolidBlocks() {
		BlockState target = Blocks.OAK_PLANKS.defaultBlockState();
		BlockState existing = Blocks.COBBLESTONE.defaultBlockState();

		var eval = BlockPlacementRules.evaluate(BlockPos.ZERO, target, existing, null, false, true);
		assertEquals(BlockPlacementRules.PlacementStatus.BLOCKED_CONFLICT, eval.status());
	}

	@Test
	void doorAndBedValidateTwoCellsAndSkipSecondaryHalf() {
		BlockState upperDoor = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
		var upperEval = BlockPlacementRules.evaluate(BlockPos.ZERO, upperDoor, Blocks.AIR.defaultBlockState(), null, false, true);
		assertEquals(BlockPlacementRules.PlacementStatus.SKIP_SECONDARY_PART, upperEval.status());

		BlockState lowerDoor = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
		var doorBlocked = BlockPlacementRules.evaluate(BlockPos.ZERO, lowerDoor, Blocks.AIR.defaultBlockState(), Blocks.STONE.defaultBlockState(), false, true);
		assertEquals(BlockPlacementRules.PlacementStatus.BLOCKED_CONFLICT, doorBlocked.status());

		var doorOk = BlockPlacementRules.evaluate(BlockPos.ZERO, lowerDoor, Blocks.AIR.defaultBlockState(), Blocks.AIR.defaultBlockState(), false, true);
		assertEquals(BlockPlacementRules.PlacementStatus.PLACEABLE, doorOk.status());
		assertEquals(1, doorOk.requiredCount());
		assertEquals(BlockPos.ZERO.above(), doorOk.secondaryPos());

		BlockState footBed = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace("red_bed")).defaultBlockState()
				.setValue(BedBlock.PART, BedPart.FOOT)
				.setValue(BedBlock.FACING, Direction.EAST);
		var bedOk = BlockPlacementRules.evaluate(BlockPos.ZERO, footBed, Blocks.AIR.defaultBlockState(), Blocks.AIR.defaultBlockState(), false, true);
		assertEquals(BlockPlacementRules.PlacementStatus.PLACEABLE, bedOk.status());
		assertEquals(BlockPos.ZERO.east(), bedOk.secondaryPos());
	}

	@Test
	void multiItemCountsAndBlacklistWork() {
		BlockState candles = Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 4);
		assertEquals(4, BlockPlacementRules.computeMultiItemCost(candles));

		BlockState snow = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 6);
		assertEquals(6, BlockPlacementRules.computeMultiItemCost(snow));

		assertTrue(BlockPlacementRules.isUnbuildable(Blocks.BEDROCK.defaultBlockState()));
		assertTrue(BlockPlacementRules.isUnbuildable(Blocks.WATER.defaultBlockState()));
		assertTrue(BlockPlacementRules.isUnbuildable(Blocks.AIR.defaultBlockState()));
	}
}
