package com.buildersprite.core.network;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.DeflaterOutputStream;

public final class BlueprintPayloadEncoder {
	public static final int MAX_CHUNK_BYTES = 24000;

	private BlueprintPayloadEncoder() {
	}

	public static byte[] encodeCompressed(List<BlueprintEntry> entries) {
		Map<String, Integer> paletteIndex = new LinkedHashMap<>();
		List<String> palette = new ArrayList<>();
		for (BlueprintEntry entry : entries) {
			paletteIndex.computeIfAbsent(entry.stateStr(), key -> {
				palette.add(key);
				return palette.size() - 1;
			});
		}

		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		try (DeflaterOutputStream deflater = new DeflaterOutputStream(baos);
			 DataOutputStream out = new DataOutputStream(deflater)) {
			out.writeInt(palette.size());
			for (String state : palette) {
				out.writeUTF(state);
			}
			out.writeInt(entries.size());
			for (BlueprintEntry entry : entries) {
				out.writeInt(entry.pos().getX());
				out.writeInt(entry.pos().getY());
				out.writeInt(entry.pos().getZ());
				out.writeInt(paletteIndex.get(entry.stateStr()));
			}
			out.flush();
			deflater.finish();
		} catch (IOException e) {
			throw new IllegalStateException("Failed to encode blueprint payload", e);
		}
		return baos.toByteArray();
	}

	public static List<BlueprintChunkPayload> encodeToChunks(long syncId, List<BlueprintEntry> entries, boolean replaceExisting) {
		byte[] compressed = encodeCompressed(entries);
		if (compressed.length == 0) {
			return List.of(new BlueprintChunkPayload(syncId, 0, 1, replaceExisting, new byte[0]));
		}
		int totalChunks = (compressed.length + MAX_CHUNK_BYTES - 1) / MAX_CHUNK_BYTES;
		List<BlueprintChunkPayload> chunks = new ArrayList<>(totalChunks);
		for (int i = 0; i < totalChunks; i++) {
			int start = i * MAX_CHUNK_BYTES;
			int end = Math.min(compressed.length, start + MAX_CHUNK_BYTES);
			byte[] slice = new byte[end - start];
			System.arraycopy(compressed, start, slice, 0, slice.length);
			chunks.add(new BlueprintChunkPayload(syncId, i, totalChunks, replaceExisting, slice));
		}
		return chunks;
	}
}
