package com.buildersprite.server.network;

import com.buildersprite.BuilderSpriteMod;
import com.buildersprite.config.SpriteConfig;
import com.buildersprite.core.network.BlockStateCodecUtil;
import com.buildersprite.core.network.BlueprintChunkPayload;
import com.buildersprite.core.network.BlueprintEntry;
import com.buildersprite.core.network.BlueprintPayloadDecoder;
import com.buildersprite.core.network.SpriteControlPayload;
import com.buildersprite.server.data.BuilderSpriteData;
import com.buildersprite.server.data.SpriteOwnershipManager;
import com.buildersprite.server.data.SpriteState;
import com.buildersprite.server.entity.BuilderSpriteController;
import com.buildersprite.server.entity.BuilderSpriteRuntime;
import com.buildersprite.server.inventory.SpriteCacheInventory;
import com.buildersprite.server.task.BuildTask;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class ServerNetworkHandler {
	private static final BlueprintPayloadDecoder DECODER = new BlueprintPayloadDecoder();

	private ServerNetworkHandler() {
	}

	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(BlueprintChunkPayload.TYPE, (payload, context) ->
				handleBlueprintChunk(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(SpriteControlPayload.TYPE, (payload, context) ->
				handleControl(context.player(), payload));
	}

	private static void handleBlueprintChunk(ServerPlayer player, BlueprintChunkPayload payload) {
		SpriteConfig config = BuilderSpriteMod.getConfig();
		try {
			Optional<BlueprintPayloadDecoder.DecodedBlueprint> decodedOpt =
					DECODER.acceptChunk(player.getUUID(), payload, config.getMaxTasksPerSync());
			if (decodedOpt.isEmpty()) {
				return;
			}
			BlueprintPayloadDecoder.DecodedBlueprint decoded = decodedOpt.get();
			Optional<Allay> spriteOpt = SpriteOwnershipManager.get(player.level().getServer())
					.findLoadedSprite(player.level().getServer(), player.getUUID());
			if (spriteOpt.isEmpty()) {
				player.sendOverlayMessage(
						Component.literal("[建筑小精灵] 未找到已契约且已加载的建筑小精灵。").withStyle(ChatFormatting.YELLOW)
				);
				return;
			}
			Allay sprite = spriteOpt.get();
			if (sprite.level() != player.level()) {
				player.sendOverlayMessage(
						Component.literal("[建筑小精灵] 小精灵与玩家不在同一维度。").withStyle(ChatFormatting.YELLOW)
				);
				return;
			}

			List<BuildTask> tasks = new ArrayList<>(decoded.entries().size());
			for (BlueprintEntry entry : decoded.entries()) {
				Optional<BlockState> stateOpt = BlockStateCodecUtil.decode(entry.stateStr());
				stateOpt.ifPresent(state -> tasks.add(new BuildTask(entry.pos(), state)));
			}

			BuilderSpriteRuntime runtime = BuilderSpriteController.getOrCreateRuntime(sprite);
			runtime.resetConsecutiveEmptyFetches();
			if (decoded.replaceExisting()) {
				runtime.clearActiveTarget();
				runtime.resetSessionCounters();
			}
			runtime.getQueue().loadTasks(tasks, sprite.blockPosition(), decoded.replaceExisting());
			if (!tasks.isEmpty()) {
				runtime.setState(SpriteState.CHECKING_MATERIAL);
			} else if (decoded.replaceExisting()) {
				runtime.setState(SpriteState.IDLE);
			}
			player.sendOverlayMessage(
					Component.literal("[建筑小精灵] 已同步 " + tasks.size() + " 个待建方块。")
							.withStyle(ChatFormatting.GREEN)
			);
		} catch (IllegalArgumentException | IllegalStateException e) {
			DECODER.clearPlayer(player.getUUID());
			BuilderSpriteMod.LOGGER.warn("Rejected malformed blueprint sync from {}: {}", player.getScoreboardName(), e.getMessage());
			player.sendOverlayMessage(
					Component.literal("[建筑小精灵] 蓝图数据包校验失败：" + e.getMessage()).withStyle(ChatFormatting.RED)
			);
		}
	}

	private static void handleControl(ServerPlayer player, SpriteControlPayload payload) {
		if (payload.action() == SpriteControlPayload.Action.SUMMON) {
			boolean allowed = BuilderSpriteMod.getConfig().isAllowSurvivalSummonCommand()
					|| player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
			if (!allowed) {
				player.sendOverlayMessage(
						Component.literal("[建筑小精灵] 生存召唤指令未开启，请用紫水晶碎片潜行右键悦灵契约。").withStyle(ChatFormatting.YELLOW)
				);
				return;
			}
			BuilderSpriteController.summonSprite(player);
			return;
		}
		if (payload.action() == SpriteControlPayload.Action.DISMISS) {
			BuilderSpriteController.dismissSprite(player);
			return;
		}

		Optional<Allay> spriteOpt = SpriteOwnershipManager.get(player.level().getServer())
				.findLoadedSprite(player.level().getServer(), player.getUUID());
		if (spriteOpt.isEmpty()) {
			player.sendOverlayMessage(
					Component.literal("[建筑小精灵] 你当前没有已加载的建筑小精灵。").withStyle(ChatFormatting.YELLOW)
			);
			return;
		}
		Allay sprite = spriteOpt.get();
		BuilderSpriteData data = BuilderSpriteController.getData(sprite);
		if (data == null) {
			return;
		}
		BuilderSpriteRuntime runtime = BuilderSpriteController.getOrCreateRuntime(sprite);
		switch (payload.action()) {
			case PAUSE -> {
				BuilderSpriteController.setData(sprite, data.withPaused(true));
				player.sendOverlayMessage(Component.literal("[建筑小精灵] 已暂停施工。").withStyle(ChatFormatting.YELLOW));
			}
			case RESUME -> {
				BuilderSpriteController.setData(sprite, data.withPaused(false));
				player.sendOverlayMessage(Component.literal("[建筑小精灵] 已恢复施工。").withStyle(ChatFormatting.GREEN));
			}
			case TOGGLE_PAUSE -> {
				boolean nextPaused = !data.paused();
				BuilderSpriteController.setData(sprite, data.withPaused(nextPaused));
				player.sendOverlayMessage(
						Component.literal(nextPaused ? "[建筑小精灵] 已暂停施工。" : "[建筑小精灵] 已恢复施工。")
								.withStyle(nextPaused ? ChatFormatting.YELLOW : ChatFormatting.GREEN)
				);
			}
			case CLEAR_QUEUE -> {
				runtime.getQueue().clear();
				runtime.clearActiveTarget();
				runtime.setState(SpriteState.IDLE);
				player.sendOverlayMessage(Component.literal("[建筑小精灵] 已清空施工队列。").withStyle(ChatFormatting.GRAY));
			}
			case RECALL -> {
				if (sprite.level() == player.level()) {
					Vec3 dest = player.position().add(0, 1.5, 0);
					sprite.snapTo(dest.x, dest.y, dest.z, player.getYRot(), 0.0f);
					runtime.resetStuck();
					player.sendOverlayMessage(Component.literal("[建筑小精灵] 已召回至身边。").withStyle(ChatFormatting.AQUA));
				}
			}
			case TOGGLE_STAY -> BuilderSpriteController.toggleStaying(sprite, player, null);
			case STATUS -> {
				SpriteCacheInventory cache = new SpriteCacheInventory(data.cacheItems());
				Map<Item, Integer> summary = cache.summarize();
				StringBuilder cacheDesc = new StringBuilder();
				for (Map.Entry<Item, Integer> e : summary.entrySet()) {
					if (!cacheDesc.isEmpty()) {
						cacheDesc.append(", ");
					}
					cacheDesc.append(e.getKey().getName(new ItemStack(e.getKey())).getString()).append(" x").append(e.getValue());
				}
				String msg = String.format(
						"[建筑小精灵] 状态=%s%s%s | 队列=%d | 已建=%d | 冲突跳过=%d | 绑定箱=%d | 缓存=[%s]",
						runtime.getState().name(),
						data.paused() ? "(暂停)" : "",
						data.staying() ? "(停留)" : "",
						runtime.getQueue().remainingCount(),
						runtime.getCompletedCount(),
						runtime.getBlockedCount(),
						data.boundChests().size(),
						cacheDesc.isEmpty() ? "空" : cacheDesc
				);
				player.sendSystemMessage(Component.literal(msg).withStyle(ChatFormatting.AQUA));
			}
			case HIGHLIGHT_CHESTS -> {
				if (data.boundChests().isEmpty()) {
					player.sendOverlayMessage(Component.literal("[建筑小精灵] 当前未绑定任何容器。").withStyle(ChatFormatting.GRAY));
					return;
				}
				ServerLevel level = player.level();
				StringBuilder sb = new StringBuilder("[建筑小精灵] 已绑定容器 (" + data.boundChests().size() + "):");
				for (BlockPos pos : data.boundChests()) {
					sb.append("\n - ").append(pos.toShortString());
					if (level.isLoaded(pos)) {
						level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 8, 0.2, 0.2, 0.2, 0.01);
					}
				}
				player.sendSystemMessage(Component.literal(sb.toString()).withStyle(ChatFormatting.AQUA));
			}
			case UNBIND_ALL -> {
				BuilderSpriteController.setData(sprite, data.withBoundChests(List.of()));
				player.sendOverlayMessage(Component.literal("[建筑小精灵] 已清空所有绑定容器。").withStyle(ChatFormatting.YELLOW));
			}
			default -> {
			}
		}
	}
}
