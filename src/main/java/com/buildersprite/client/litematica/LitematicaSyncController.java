package com.buildersprite.client.litematica;

import com.buildersprite.BuilderSpriteMod;
import com.buildersprite.config.SpriteConfig;
import com.buildersprite.core.network.BlockStateCodecUtil;
import com.buildersprite.core.network.BlueprintChunkPayload;
import com.buildersprite.core.network.BlueprintEntry;
import com.buildersprite.core.network.BlueprintPayloadEncoder;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.placement.SubRegionPlacement;
import fi.dy.masa.litematica.selection.Box;
import fi.dy.masa.litematica.world.SchematicWorldHandler;
import fi.dy.masa.litematica.world.WorldSchematic;
import fi.dy.masa.malilib.util.LayerMode;
import fi.dy.masa.malilib.util.position.LayerRange;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

public final class LitematicaSyncController {
	private static final AtomicLong SYNC_ID_GEN = new AtomicLong(System.currentTimeMillis());

	private boolean autoFollowEnabled = false;
	private int pollTickCounter = 0;
	private int debounceTicksRemaining = -1;
	private String lastFingerprint = null;

	public boolean isAutoFollowEnabled() {
		return autoFollowEnabled;
	}

	public void setAutoFollowEnabled(Minecraft mc, boolean enabled) {
		this.autoFollowEnabled = enabled;
		this.debounceTicksRemaining = -1;
		this.lastFingerprint = enabled ? computeFingerprint() : null;
		if (mc.player != null) {
			mc.player.sendOverlayMessage(
					Component.literal(enabled ? "[建筑小精灵] 已开启自动跟层同步（防抖 1.5s）。" : "[建筑小精灵] 已关闭自动跟层同步。")
							.withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.YELLOW)
			);
		}
	}

	public void toggleAutoFollow(Minecraft mc) {
		setAutoFollowEnabled(mc, !autoFollowEnabled);
	}

	public void tick(Minecraft mc) {
		if (!autoFollowEnabled || mc.level == null || mc.player == null) {
			return;
		}
		if (debounceTicksRemaining > 0) {
			debounceTicksRemaining--;
			if (debounceTicksRemaining == 0) {
				debounceTicksRemaining = -1;
				syncSelectedPlacement(mc, true);
			}
		}
		if (++pollTickCounter >= 5) {
			pollTickCounter = 0;
			String current = computeFingerprint();
			if (!Objects.equals(current, lastFingerprint)) {
				lastFingerprint = current;
				if (current != null) {
					debounceTicksRemaining = BuilderSpriteMod.getConfig().getClientAutoSyncDebounceTicks();
				}
			}
		}
	}

	public boolean syncSelectedPlacement(Minecraft mc, boolean silentWhenEmpty) {
		LocalPlayer player = mc.player;
		ClientLevel clientLevel = mc.level;
		if (player == null || clientLevel == null) {
			return false;
		}
		if (!ClientPlayNetworking.canSend(BlueprintChunkPayload.TYPE)) {
			if (!silentWhenEmpty) {
				player.sendOverlayMessage(
						Component.literal("[建筑小精灵] 当前服务器未安装 builder_sprite 模组。").withStyle(ChatFormatting.RED)
				);
			}
			return false;
		}

		SchematicPlacement placement = DataManager.getSchematicPlacementManager().getSelectedSchematicPlacement();
		if (placement == null || !placement.isEnabled()) {
			if (!silentWhenEmpty) {
				player.sendOverlayMessage(
						Component.literal("[建筑小精灵] 请先在 Litematica 中选中并启用一个投影。").withStyle(ChatFormatting.YELLOW)
				);
			}
			return false;
		}

		WorldSchematic schematicWorld = SchematicWorldHandler.getSchematicWorld();
		if (schematicWorld == null) {
			if (!silentWhenEmpty) {
				player.sendOverlayMessage(
						Component.literal("[建筑小精灵] Litematica 投影世界尚未就绪。").withStyle(ChatFormatting.YELLOW)
				);
			}
			return false;
		}

		LayerRange layerRange = DataManager.getRenderLayerRange();
		SpriteConfig config = BuilderSpriteMod.getConfig();
		int radius = config.getClientSyncRadius();
		int maxTasks = config.getMaxTasksPerSync();
		BlockPos playerPos = player.blockPosition();

		int pMinX = playerPos.getX() - radius;
		int pMaxX = playerPos.getX() + radius;
		int pMinY = Math.max(clientLevel.getMinY(), playerPos.getY() - radius);
		int pMaxY = Math.min(clientLevel.getMaxY() - 1, playerPos.getY() + radius);
		int pMinZ = playerPos.getZ() - radius;
		int pMaxZ = playerPos.getZ() + radius;

		Map<String, Box> boxes = placement.getSubRegionBoxes(SubRegionPlacement.RequiredEnabled.RENDERING_ENABLED);
		List<BlueprintEntry> entries = new ArrayList<>();
		boolean truncated = false;
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		outer:
		for (Box box : boxes.values()) {
			BlockPos pos1 = box.getPos1();
			BlockPos pos2 = box.getPos2();
			if (pos1 == null || pos2 == null) {
				continue;
			}
			int minX = Math.max(Math.min(pos1.getX(), pos2.getX()), pMinX);
			int maxX = Math.min(Math.max(pos1.getX(), pos2.getX()), pMaxX);
			int minY = Math.max(Math.min(pos1.getY(), pos2.getY()), pMinY);
			int maxY = Math.min(Math.max(pos1.getY(), pos2.getY()), pMaxY);
			int minZ = Math.max(Math.min(pos1.getZ(), pos2.getZ()), pMinZ);
			int maxZ = Math.min(Math.max(pos1.getZ(), pos2.getZ()), pMaxZ);

			// Clamp to LayerRange on active axis when applicable
			if (layerRange != null) {
				Direction.Axis axis = layerRange.getAxis();
				LayerMode mode = layerRange.getLayerMode();
				if (mode == LayerMode.SINGLE_LAYER) {
					int single = layerRange.getLayerSingle();
					if (axis == Direction.Axis.X) {
						minX = Math.max(minX, single);
						maxX = Math.min(maxX, single);
					} else if (axis == Direction.Axis.Y) {
						minY = Math.max(minY, single);
						maxY = Math.min(maxY, single);
					} else {
						minZ = Math.max(minZ, single);
						maxZ = Math.min(maxZ, single);
					}
				} else if (mode == LayerMode.LAYER_RANGE) {
					int lMin = Math.min(layerRange.getLayerRangeMin(), layerRange.getLayerRangeMax());
					int lMax = Math.max(layerRange.getLayerRangeMin(), layerRange.getLayerRangeMax());
					if (axis == Direction.Axis.X) {
						minX = Math.max(minX, lMin);
						maxX = Math.min(maxX, lMax);
					} else if (axis == Direction.Axis.Y) {
						minY = Math.max(minY, lMin);
						maxY = Math.min(maxY, lMax);
					} else {
						minZ = Math.max(minZ, lMin);
						maxZ = Math.min(maxZ, lMax);
					}
				} else if (mode == LayerMode.ALL_BELOW) {
					int below = layerRange.getLayerBelow();
					if (axis == Direction.Axis.X) {
						maxX = Math.min(maxX, below);
					} else if (axis == Direction.Axis.Y) {
						maxY = Math.min(maxY, below);
					} else {
						maxZ = Math.min(maxZ, below);
					}
				} else if (mode == LayerMode.ALL_ABOVE) {
					int above = layerRange.getLayerAbove();
					if (axis == Direction.Axis.X) {
						minX = Math.max(minX, above);
					} else if (axis == Direction.Axis.Y) {
						minY = Math.max(minY, above);
					} else {
						minZ = Math.max(minZ, above);
					}
				}
			}

			if (minX > maxX || minY > maxY || minZ > maxZ) {
				continue;
			}

			for (int y = minY; y <= maxY; y++) {
				for (int x = minX; x <= maxX; x++) {
					for (int z = minZ; z <= maxZ; z++) {
						if (layerRange != null && !layerRange.isPositionWithinRange(x, y, z)) {
							continue;
						}
						if (!clientLevel.hasChunk(x >> 4, z >> 4)) {
							continue;
						}
						cursor.set(x, y, z);
						BlockState schematicState = schematicWorld.getBlockState(cursor);
						if (schematicState.isAir() || schematicState.getBlock() instanceof LiquidBlock) {
							continue;
						}
						BlockState worldState = clientLevel.getBlockState(cursor);
						if (schematicState.equals(worldState)) {
							continue;
						}
						entries.add(new BlueprintEntry(cursor.immutable(), BlockStateCodecUtil.encode(schematicState)));
						if (entries.size() >= maxTasks) {
							truncated = true;
							break outer;
						}
					}
				}
			}
		}

		long syncId = SYNC_ID_GEN.incrementAndGet();
		List<BlueprintChunkPayload> chunks = BlueprintPayloadEncoder.encodeToChunks(syncId, entries, true);
		for (BlueprintChunkPayload chunk : chunks) {
			ClientPlayNetworking.send(chunk);
		}
		if (!silentWhenEmpty || !entries.isEmpty()) {
			String prefix = silentWhenEmpty ? "自动跟层同步" : "已推送投影";
			String msg = String.format(
					"[建筑小精灵] %s「%s」：%d 个待建方块（%d 分包）%s",
					prefix,
					placement.getName(),
					entries.size(),
					chunks.size(),
					truncated ? " [已达单次上限]" : ""
			);
			player.sendOverlayMessage(Component.literal(msg).withStyle(ChatFormatting.AQUA));
		}
		return true;
	}

	private static String computeFingerprint() {
		SchematicPlacement placement = DataManager.getSchematicPlacementManager().getSelectedSchematicPlacement();
		if (placement == null || !placement.isEnabled()) {
			return null;
		}
		LayerRange range = DataManager.getRenderLayerRange();
		String rangePart = range == null
				? "none"
				: range.getLayerMode()
				+ ":" + range.getAxis()
				+ ":" + range.getLayerSingle()
				+ ":" + range.getLayerBelow()
				+ ":" + range.getLayerAbove()
				+ ":" + range.getLayerRangeMin()
				+ ":" + range.getLayerRangeMax();
		Map<String, Box> boxes = placement.getSubRegionBoxes(SubRegionPlacement.RequiredEnabled.RENDERING_ENABLED);
		StringBuilder boxPart = new StringBuilder();
		for (Map.Entry<String, Box> entry : boxes.entrySet()) {
			Box b = entry.getValue();
			boxPart.append(entry.getKey()).append('=')
					.append(b.getPos1() != null ? b.getPos1().toShortString() : "null")
					.append("->")
					.append(b.getPos2() != null ? b.getPos2().toShortString() : "null")
					.append(';');
		}
		return System.identityHashCode(placement)
				+ "|" + placement.getOrigin().toShortString()
				+ "|" + boxPart
				+ "|" + rangePart;
	}
}
