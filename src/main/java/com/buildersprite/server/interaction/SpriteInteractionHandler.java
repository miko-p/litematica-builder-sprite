package com.buildersprite.server.interaction;

import com.buildersprite.BuilderSpriteMod;
import com.buildersprite.config.SpriteConfig;
import com.buildersprite.server.data.BuilderSpriteData;
import com.buildersprite.server.data.SpriteOwnershipManager;
import com.buildersprite.server.entity.BuilderSpriteController;
import com.buildersprite.server.entity.BuilderSpriteRuntime;
import com.buildersprite.server.inventory.BoundContainerService;
import com.buildersprite.server.inventory.SpriteInventoryMenu;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class SpriteInteractionHandler {
	private SpriteInteractionHandler() {
	}

	public static void register() {
		UseBlockCallback.EVENT.register(SpriteInteractionHandler::onUseBlock);
	}

	private static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hitResult) {
		if (hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown()) {
			return InteractionResult.PASS;
		}
		if (!player.getItemInHand(hand).is(Items.AMETHYST_SHARD)) {
			return InteractionResult.PASS;
		}
		BlockPos pos = hitResult.getBlockPos();
		if (!BoundContainerService.isSupportedContainer(level, pos)) {
			return InteractionResult.PASS;
		}
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (player instanceof ServerPlayer serverPlayer) {
			toggleChestBinding(serverPlayer, pos);
		}
		return InteractionResult.SUCCESS;
	}

	public static InteractionResult onAllayInteract(Allay allay, Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) {
			return BuilderSpriteController.isBuilderSprite(allay) ? InteractionResult.PASS : null;
		}
		if (player.isShiftKeyDown() && player.getItemInHand(hand).is(Items.AMETHYST_SHARD)) {
			if (player.level().isClientSide()) {
				return InteractionResult.SUCCESS;
			}
			if (player instanceof ServerPlayer serverPlayer) {
				if (BuilderSpriteController.isBuilderSprite(allay)) {
					BuilderSpriteController.uncontractAllay(allay, serverPlayer);
				} else {
					BuilderSpriteController.contractAllay(allay, serverPlayer);
				}
			}
			return InteractionResult.SUCCESS;
		}
		if (BuilderSpriteController.isBuilderSprite(allay)) {
			if (!player.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
				BuilderSpriteData data = BuilderSpriteController.getData(allay);
				BuilderSpriteRuntime runtime = BuilderSpriteController.getOrCreateRuntime(allay);
				if (data != null) {
					boolean isOwnerOrOp = data.ownerUuid().equals(serverPlayer.getUUID())
							|| serverPlayer.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
					if (isOwnerOrOp) {
						if (player.isShiftKeyDown() && player.getItemInHand(hand).isEmpty()) {
							BuilderSpriteController.toggleStaying(allay, serverPlayer, null);
						} else {
							serverPlayer.openMenu(new SimpleMenuProvider(
									(syncId, inv, p) -> new SpriteInventoryMenu(syncId, inv, allay),
									Component.literal("建筑小精灵背包 (5格)")
							));
						}
					} else {
						serverPlayer.sendOverlayMessage(
								Component.literal(String.format(
										"[%s的小精灵] 状态: %s | 队列: %d",
										data.ownerName(),
										runtime.getState().name(),
										runtime.getQueue().remainingCount()
								)).withStyle(ChatFormatting.AQUA)
						);
					}
				}
			}
			return InteractionResult.SUCCESS;
		}
		return null;
	}

	public static boolean toggleChestBinding(ServerPlayer player, BlockPos rawPos) {
		ServerLevel level = player.level();
		if (!BoundContainerService.isSupportedContainer(level, rawPos)) {
			player.sendOverlayMessage(
					Component.literal("[建筑小精灵] 目标方块不是受支持的容器（箱子/木桶/潜影盒）。").withStyle(ChatFormatting.RED)
			);
			return false;
		}
		Optional<Allay> spriteOpt = SpriteOwnershipManager.get(level.getServer())
				.findLoadedSprite(level.getServer(), player.getUUID());
		if (spriteOpt.isEmpty()) {
			player.sendOverlayMessage(
					Component.literal("[建筑小精灵] 请先用紫水晶碎片潜行右键契约一只悦灵。").withStyle(ChatFormatting.YELLOW)
			);
			return false;
		}
		Allay sprite = spriteOpt.get();
		if (sprite.level() != level) {
			player.sendOverlayMessage(
					Component.literal("[建筑小精灵] 小精灵不在当前维度。").withStyle(ChatFormatting.YELLOW)
			);
			return false;
		}
		BlockPos canonical = BoundContainerService.canonicalizeContainerPos(level, rawPos);
		SpriteConfig config = BuilderSpriteMod.getConfig();
		double maxR = config.getMaxChestBindRadius();
		if (sprite.blockPosition().distSqr(canonical) > maxR * maxR
				&& player.blockPosition().distSqr(canonical) > maxR * maxR) {
			player.sendOverlayMessage(
					Component.literal("[建筑小精灵] 容器距离过远（超过 " + (int) maxR + " 格）。").withStyle(ChatFormatting.YELLOW)
			);
			return false;
		}

		BuilderSpriteData data = BuilderSpriteController.getData(sprite);
		if (data == null) {
			return false;
		}
		List<BlockPos> updated = new ArrayList<>(data.boundChests());
		if (updated.remove(canonical)) {
			BuilderSpriteController.setData(sprite, data.withBoundChests(updated));
			level.playSound(null, canonical, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.BLOCKS, 0.8f, 0.9f);
			player.sendOverlayMessage(
					Component.literal("[建筑小精灵] 已解绑容器 (" + canonical.toShortString() + ")，剩余 " + updated.size() + " 个。")
							.withStyle(ChatFormatting.YELLOW)
			);
			return true;
		}
		if (updated.size() >= config.getMaxBoundChests()) {
			player.sendOverlayMessage(
					Component.literal("[建筑小精灵] 已达最大绑定容器上限 (" + config.getMaxBoundChests() + ")。")
							.withStyle(ChatFormatting.RED)
			);
			return false;
		}
		updated.add(canonical);
		BuilderSpriteController.setData(sprite, data.withBoundChests(updated));
		level.playSound(null, canonical, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0f, 1.25f);
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, canonical.getX() + 0.5, canonical.getY() + 1.1, canonical.getZ() + 0.5, 8, 0.3, 0.2, 0.3, 0.02);
		player.sendOverlayMessage(
				Component.literal("[建筑小精灵] 已绑定容器 (" + canonical.toShortString() + ")，当前共 " + updated.size() + " 个。")
						.withStyle(ChatFormatting.GREEN)
		);
		return true;
	}
}
