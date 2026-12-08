package com.buildersprite;

import com.buildersprite.core.network.BlueprintChunkPayload;
import com.buildersprite.core.network.BlueprintEntry;
import com.buildersprite.core.network.BlueprintPayloadDecoder;
import com.buildersprite.core.network.BlueprintPayloadEncoder;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BlueprintPayloadCodecTest {

	@Test
	void roundTripLargeBlueprintAcrossMultipleChunks() {
		List<BlueprintEntry> entries = new ArrayList<>(35000);
		for (int i = 0; i < 35000; i++) {
			String state = (i % 5 == 0)
					? "minecraft:oak_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]"
					: "minecraft:stone";
			int x = (i * 37) % 1024;
			int y = (i * 13) % 256;
			int z = (i * 73) % 1024;
			entries.add(new BlueprintEntry(new BlockPos(x, y, z), state));
		}

		byte[] compressed = BlueprintPayloadEncoder.encodeCompressed(entries);
		assertTrue(compressed.length < entries.size() * 16, "Payload should be well compressed");

		List<BlueprintChunkPayload> chunks = BlueprintPayloadEncoder.encodeToChunks(42L, entries, true);
		assertTrue(chunks.size() >= 2, "12000 entries should split across multiple chunks");

		BlueprintPayloadDecoder decoder = new BlueprintPayloadDecoder();
		UUID playerId = UUID.randomUUID();
		Optional<BlueprintPayloadDecoder.DecodedBlueprint> result = Optional.empty();
		for (int i = 0; i < chunks.size(); i++) {
			result = decoder.acceptChunk(playerId, chunks.get(i), 50000);
			if (i < chunks.size() - 1) {
				assertTrue(result.isEmpty());
			}
		}

		assertTrue(result.isPresent());
		assertTrue(result.get().replaceExisting());
		assertEquals(entries, result.get().entries());
	}

	@Test
	void rejectsExcessiveChunkCountAndTaskCount() {
		BlueprintPayloadDecoder decoder = new BlueprintPayloadDecoder();
		UUID playerId = UUID.randomUUID();

		BlueprintChunkPayload tooManyChunks = new BlueprintChunkPayload(1L, 0, BlueprintPayloadDecoder.MAX_CHUNKS + 1, true, new byte[]{1});
		assertThrows(IllegalArgumentException.class, () -> decoder.acceptChunk(playerId, tooManyChunks, 50000));

		List<BlueprintEntry> entries = List.of(
				new BlueprintEntry(BlockPos.ZERO, "minecraft:stone"),
				new BlueprintEntry(BlockPos.ZERO.above(), "minecraft:stone")
		);
		List<BlueprintChunkPayload> chunks = BlueprintPayloadEncoder.encodeToChunks(2L, entries, false);
		assertThrows(IllegalArgumentException.class, () -> decoder.acceptChunk(playerId, chunks.get(0), 1));
	}
}
