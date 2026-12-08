package com.buildersprite.core.network;

import net.minecraft.core.BlockPos;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.InflaterInputStream;

public final class BlueprintPayloadDecoder {
	public static final int MAX_CHUNKS = 64;
	public static final int MAX_DECOMPRESSED_BYTES = 2 * 1024 * 1024;
	private static final long STALE_TRANSFER_MS = 30_000L;

	private final Map<UUID, PendingTransfer> pending = new HashMap<>();

	public record DecodedBlueprint(boolean replaceExisting, List<BlueprintEntry> entries) {
	}

	private static final class PendingTransfer {
		final long syncId;
		final int totalChunks;
		final boolean replaceExisting;
		final byte[][] chunks;
		int receivedCount;
		long lastUpdatedMs;

		PendingTransfer(long syncId, int totalChunks, boolean replaceExisting) {
			this.syncId = syncId;
			this.totalChunks = totalChunks;
			this.replaceExisting = replaceExisting;
			this.chunks = new byte[totalChunks][];
			this.lastUpdatedMs = System.currentTimeMillis();
		}
	}

	public synchronized Optional<DecodedBlueprint> acceptChunk(UUID playerId, BlueprintChunkPayload payload, int maxTasks) {
		if (payload.totalChunks() <= 0 || payload.totalChunks() > MAX_CHUNKS) {
			throw new IllegalArgumentException("Invalid chunk count: " + payload.totalChunks());
		}
		if (payload.chunkIndex() < 0 || payload.chunkIndex() >= payload.totalChunks()) {
			throw new IllegalArgumentException("Invalid chunk index: " + payload.chunkIndex());
		}
		long now = System.currentTimeMillis();
		PendingTransfer transfer = pending.get(playerId);
		if (transfer == null || transfer.syncId != payload.syncId() || now - transfer.lastUpdatedMs > STALE_TRANSFER_MS) {
			transfer = new PendingTransfer(payload.syncId(), payload.totalChunks(), payload.replaceExisting());
			pending.put(playerId, transfer);
		}
		if (transfer.chunks[payload.chunkIndex()] == null) {
			transfer.receivedCount++;
		}
		transfer.chunks[payload.chunkIndex()] = payload.data();
		transfer.lastUpdatedMs = now;

		if (transfer.receivedCount < transfer.totalChunks) {
			return Optional.empty();
		}

		pending.remove(playerId);
		ByteArrayOutputStream combined = new ByteArrayOutputStream();
		for (byte[] chunk : transfer.chunks) {
			if (chunk == null) {
				throw new IllegalStateException("Missing blueprint chunk");
			}
			combined.writeBytes(chunk);
		}
		List<BlueprintEntry> entries = decodeCompressed(combined.toByteArray(), maxTasks);
		return Optional.of(new DecodedBlueprint(transfer.replaceExisting, entries));
	}

	public synchronized void clearPlayer(UUID playerId) {
		pending.remove(playerId);
	}

	public static List<BlueprintEntry> decodeCompressed(byte[] compressed, int maxTasks) {
		byte[] decompressed = decompressBounded(compressed, MAX_DECOMPRESSED_BYTES);
		try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(decompressed))) {
			int paletteSize = in.readInt();
			if (paletteSize < 0 || paletteSize > maxTasks + 16) {
				throw new IllegalArgumentException("Invalid palette size: " + paletteSize);
			}
			List<String> palette = new ArrayList<>(paletteSize);
			for (int i = 0; i < paletteSize; i++) {
				palette.add(in.readUTF());
			}
			int count = in.readInt();
			if (count < 0 || count > maxTasks) {
				throw new IllegalArgumentException("Blueprint entry count exceeds limit: " + count);
			}
			List<BlueprintEntry> result = new ArrayList<>(count);
			for (int i = 0; i < count; i++) {
				int x = in.readInt();
				int y = in.readInt();
				int z = in.readInt();
				int idx = in.readInt();
				if (idx < 0 || idx >= paletteSize) {
					throw new IllegalArgumentException("Palette index out of bounds: " + idx);
				}
				result.add(new BlueprintEntry(new BlockPos(x, y, z), palette.get(idx)));
			}
			return result;
		} catch (IOException e) {
			throw new IllegalArgumentException("Malformed blueprint payload", e);
		}
	}

	private static byte[] decompressBounded(byte[] compressed, int maxBytes) {
		try (InflaterInputStream inflater = new InflaterInputStream(new ByteArrayInputStream(compressed))) {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buf = new byte[8192];
			int read;
			int total = 0;
			while ((read = inflater.read(buf)) != -1) {
				total += read;
				if (total > maxBytes) {
					throw new IllegalArgumentException("Blueprint payload exceeds decompressed size limit");
				}
				out.write(buf, 0, read);
			}
			return out.toByteArray();
		} catch (IOException e) {
			throw new IllegalArgumentException("Failed to decompress blueprint payload", e);
		}
	}
}
