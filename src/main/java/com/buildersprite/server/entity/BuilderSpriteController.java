package com.buildersprite.server.entity;

import com.buildersprite.BuilderSpriteMod;
import com.buildersprite.config.SpriteConfig;
import com.buildersprite.server.data.BuilderSpriteData;
import com.buildersprite.server.data.SpriteAttachments;
import com.buildersprite.server.data.SpriteOwnershipManager;
import com.buildersprite.server.data.SpriteState;
import com.buildersprite.server.inventory.BoundContainerService;
import com.buildersprite.server.inventory.SpriteCacheInventory;
import com.buildersprite.server.task.BlockPlacementRules;
import com.buildersprite.server.task.BuildTask;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class BuilderSpriteController {
	private static final int VALIDATIONS_PER_TICK = 64;
	private static final Map<UUID, BuilderSpriteRuntime> RUNTIMES = new ConcurrentHashMap<>();

	private BuilderSpriteController() {
	}

	public static boolean isBuilderSprite(Allay allay) {
		return allay != null && allay.hasAttached(SpriteAttachments.SPRITE_DATA);
	}

	public static BuilderSpriteData getData(Allay allay) {
		return allay.getAttached(SpriteAttachments.SPRITE_DATA);
	}

	public static void setData(Allay allay, BuilderSpriteData data) {
		allay.setAttached(SpriteAttachments.SPRITE_DATA, data);
	}

	public static BuilderSpriteRuntime getOrCreateRuntime(Allay allay) {
		return RUNTIMES.computeIfAbsent(allay.getUUID(), id -> new BuilderSpriteRuntime());
	}

	public static Optional<BuilderSpriteRuntime> getRuntime(UUID spriteUuid) {
		return Optional.ofNullable(RUNTIMES.get(spriteUuid));
	}

	public static void removeRuntime(UUID spriteUuid) {
		RUNTIMES.remove(spriteUuid);
	}

	public static boolean contractAllay(Allay allay, ServerPlayer player) {
		SpriteOwnershipManager ownership = SpriteOwnershipManager.get(player.level().getServer());
		if (ownership.hasActiveSprite(player.level().getServer(), player.getUUID())) {
			player.sendOverlayMessage(
					Component.literal("[建筑小精灵] 你已经契约了一只建筑小精灵，请先解契或解散后再契约新的。")
							.withStyle(ChatFormatting.YELLOW)
			);
			return false;
		}
		if (isBuilderSprite(allay)) {
			player.sendOverlayMessage(
					Component.literal("[建筑小精灵] 这只悦灵已经被契约了。").withStyle(ChatFormatting.YELLOW)
			);
			return false;
		}
		BuilderSpriteData data = BuilderSpriteData.create(player.getUUID(), player.getScoreboardName());
		setData(allay, data);
		allay.setCustomName(Component.literal(player.getScoreboardName() + " 的建筑小精灵").withStyle(ChatFormatting.AQUA));
		allay.setPersistenceRequired();
		ownership.register(player.getUUID(), allay.getUUID());
		getOrCreateRuntime(allay);
		if (allay.level() instanceof ServerLevel serverLevel) {
			serverLevel.playSound(null, allay.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1.0f, 1.2f);
			serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER, allay.getX(), allay.getY() + 0.5, allay.getZ(), 12, 0.3, 0.3, 0.3, 0.05);
		}
		player.sendOverlayMessage(
				Component.literal("[建筑小精灵] 契约成功！潜行+紫水晶碎片右键箱子可绑定材料库。").withStyle(ChatFormatting.GREEN)
		);
		return true;
	}

	public static boolean uncontractAllay(Allay allay, ServerPlayer actor) {
		BuilderSpriteData data = getData(allay);
		if (data == null) {
			return false;
		}
		if (actor != null && !data.ownerUuid().equals(actor.getUUID()) && !actor.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) {
			actor.sendOverlayMessage(
					Component.literal("[建筑小精灵] 只有主人或管理员才能解契这只小精灵。").withStyle(ChatFormatting.RED)
			);
			return false;
		}
		if (allay.level() instanceof ServerLevel serverLevel) {
			returnCachedItems(allay, serverLevel, data);
			cleanupLegacyBlockDisplayHats(allay, serverLevel);
			serverLevel.playSound(null, allay.blockPosition(), SoundEvents.ALLAY_ITEM_TAKEN, SoundSource.NEUTRAL, 0.9f, 0.9f);
			serverLevel.sendParticles(ParticleTypes.ENCHANT, allay.getX(), allay.getY() + 0.4, allay.getZ(), 10, 0.25, 0.25, 0.25, 0.1);
			SpriteOwnershipManager.get(serverLevel.getServer()).unregister(data.ownerUuid(), allay.getUUID());
		}
		allay.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		allay.setCustomName(null);
		allay.removeAttached(SpriteAttachments.SPRITE_DATA);
		removeRuntime(allay.getUUID());
		if (actor != null) {
			actor.sendOverlayMessage(
					Component.literal("[建筑小精灵] 已解契，缓存材料已安全归还。").withStyle(ChatFormatting.GREEN)
			);
		}
		return true;
	}

	public static Optional<Allay> summonSprite(ServerPlayer player) {
		ServerLevel level = player.level();
		SpriteOwnershipManager ownership = SpriteOwnershipManager.get(level.getServer());
		if (ownership.hasActiveSprite(level.getServer(), player.getUUID())) {
			player.sendSystemMessage(
					Component.literal("[建筑小精灵] 你已拥有 1 只建筑小精灵，请先使用 /sprite dismiss 解散。")
							.withStyle(ChatFormatting.YELLOW)
			);
			return Optional.empty();
		}
		Allay allay = EntityTypes.ALLAY.create(level, EntitySpawnReason.COMMAND);
		if (allay == null) {
			return Optional.empty();
		}
		Vec3 spawnPos = player.position().add(player.getLookAngle().scale(1.5)).add(0, 1.2, 0);
		allay.snapTo(spawnPos.x, spawnPos.y, spawnPos.z, player.getYRot(), 0.0f);
		level.addFreshEntity(allay);
		contractAllay(allay, player);
		return Optional.of(allay);
	}

	public static boolean dismissSprite(ServerPlayer player) {
		SpriteOwnershipManager ownership = SpriteOwnershipManager.get(player.level().getServer());
		Optional<Allay> existing = ownership.findLoadedSprite(player.level().getServer(), player.getUUID());
		if (existing.isEmpty()) {
			if (ownership.getSpriteUuid(player.getUUID()).isPresent()) {
				ownership.unregisterOwner(player.getUUID());
				player.sendSystemMessage(
						Component.literal("[建筑小精灵] 原小精灵所在区块未加载，已强制解除主人绑定记录。").withStyle(ChatFormatting.YELLOW)
				);
				return true;
			}
			player.sendSystemMessage(
					Component.literal("[建筑小精灵] 你当前没有已契约的建筑小精灵。").withStyle(ChatFormatting.GRAY)
			);
			return false;
		}
		Allay allay = existing.get();
		BuilderSpriteData data = getData(allay);
		if (data != null && allay.level() instanceof ServerLevel serverLevel) {
			returnCachedItems(allay, serverLevel, data);
			cleanupLegacyBlockDisplayHats(allay, serverLevel);
		}
		ownership.unregister(player.getUUID(), allay.getUUID());
		removeRuntime(allay.getUUID());
		allay.discard();
		player.sendSystemMessage(
				Component.literal("[建筑小精灵] 已解散并归还随身缓存材料。").withStyle(ChatFormatting.GREEN)
		);
		return true;
	}

	public static void returnCachedItems(Allay allay, ServerLevel level, BuilderSpriteData data) {
		SpriteCacheInventory cache = new SpriteCacheInventory(data.cacheItems());
		List<ItemStack> leftover = cache.drainAll();
		if (leftover.isEmpty()) {
			return;
		}
		ServerPlayer owner = level.getServer().getPlayerList().getPlayer(data.ownerUuid());
		if (owner != null && owner.isAlive()) {
			List<ItemStack> afterPlayer = new ArrayList<>();
			for (ItemStack stack : leftover) {
				ItemStack copy = stack.copy();
				owner.getInventory().add(copy);
				if (!copy.isEmpty()) {
					afterPlayer.add(copy);
				}
			}
			leftover = afterPlayer;
		}
		if (!leftover.isEmpty() && !data.boundChests().isEmpty()) {
			leftover = BoundContainerService.returnItemsToBoundChests(level, data.boundChests(), leftover);
		}
		for (ItemStack stack : leftover) {
			Containers.dropItemStack(level, allay.getX(), allay.getY(), allay.getZ(), stack);
		}
		setData(allay, data.withCacheItems(List.of()));
	}

	public static void cleanupOnEntityRemoved(Allay allay, ServerLevel level) {
		BuilderSpriteData data = getData(allay);
		RUNTIMES.remove(allay.getUUID());
		cleanupLegacyBlockDisplayHats(allay, level);
		if (data != null) {
			SpriteOwnershipManager.get(level.getServer()).unregister(data.ownerUuid(), allay.getUUID());
		}
	}

	private static void cleanupLegacyBlockDisplayHats(Allay allay, ServerLevel level) {
		List<Display.BlockDisplay> legacy = level.getEntitiesOfClass(
				Display.BlockDisplay.class,
				allay.getBoundingBox().inflate(8.0),
				e -> e.entityTags().contains("builder_sprite_hat")
		);
		for (Display.BlockDisplay display : legacy) {
			display.discard();
		}
	}

	public static void tickSprite(Allay allay, ServerLevel level) {
		BuilderSpriteData data = getData(allay);
		if (data == null) {
			return;
		}
		BuilderSpriteRuntime runtime = getOrCreateRuntime(allay);
		if (!runtime.isLegacyHatCleaned()) {
			cleanupLegacyBlockDisplayHats(allay, level);
			runtime.markLegacyHatCleaned();
		}
		SpriteConfig config = BuilderSpriteMod.getConfig();
		runtime.decrementPlaceCooldown();
		runtime.decrementRepathCooldown();

		ServerPlayer owner = level.getServer().getPlayerList().getPlayer(data.ownerUuid());
		if (owner == null || owner.level() != level) {
			allay.getNavigation().stop();
			allay.setDeltaMovement(Vec3.ZERO);
			runtime.setState(SpriteState.IDLE);
			return;
		}
		double maxOwnerDistSq = config.getMaxOwnerDistance() * config.getMaxOwnerDistance();
		if (allay.distanceToSqr(owner) > maxOwnerDistSq) {
			allay.getNavigation().stop();
			allay.setDeltaMovement(Vec3.ZERO);
			runtime.setState(SpriteState.IDLE);
			if (runtime.canSendFeedback(System.currentTimeMillis(), 6000L)) {
				owner.sendOverlayMessage(
						Component.literal("[建筑小精灵] 距离主人超过 " + (int) config.getMaxOwnerDistance() + " 格，已安全悬停待机。")
								.withStyle(ChatFormatting.YELLOW)
				);
			}
			return;
		}
		if (data.paused()) {
			allay.getNavigation().stop();
			allay.setDeltaMovement(Vec3.ZERO);
			runtime.setState(SpriteState.IDLE);
			return;
		}
		if (data.staying()) {
			allay.getNavigation().stop();
			allay.setDeltaMovement(Vec3.ZERO);
			runtime.setState(SpriteState.IDLE);
			if (allay.distanceToSqr(owner) <= 144.0) {
				allay.getLookControl().setLookAt(owner, 20.0f, 20.0f);
			}
			return;
		}

		switch (runtime.getState()) {
			case IDLE -> tickIdle(allay, level, owner, runtime);
			case CHECKING_MATERIAL -> tickCheckingMaterial(allay, level, owner, data, runtime, config);
			case MOVING_TO_CHEST, FETCHING -> tickMovingToChestAndFetch(allay, level, owner, data, runtime, config);
			case MOVING_TO_BUILD, BUILDING -> tickMovingToBuildAndPlace(allay, level, owner, data, runtime, config);
			case STALLED -> tickStalled(allay, level, owner, data, runtime);
		}
	}

	public static boolean toggleStaying(Allay allay, ServerPlayer actor, Boolean explicitState) {
		BuilderSpriteData data = getData(allay);
		if (data == null) {
			return false;
		}
		boolean nextStaying = explicitState != null ? explicitState : !data.staying();
		setData(allay, data.withStaying(nextStaying));
		BuilderSpriteRuntime runtime = getOrCreateRuntime(allay);
		if (nextStaying) {
			allay.getNavigation().stop();
			allay.setDeltaMovement(Vec3.ZERO);
			runtime.setState(SpriteState.IDLE);
		} else if (!runtime.getQueue().isEmpty()) {
			runtime.setState(SpriteState.CHECKING_MATERIAL);
		}
		if (allay.level() instanceof ServerLevel serverLevel) {
			serverLevel.playSound(null, allay.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.8f, nextStaying ? 0.9f : 1.2f);
			serverLevel.sendParticles(
					nextStaying ? ParticleTypes.HEART : ParticleTypes.HAPPY_VILLAGER,
					allay.getX(), allay.getY() + 0.6, allay.getZ(),
					nextStaying ? 4 : 8, 0.25, 0.25, 0.25, 0.02
			);
		}
		if (actor != null) {
			actor.sendOverlayMessage(
					Component.literal(nextStaying
							? "[建筑小精灵] 已原地停留（不再跟随或施工）。"
							: "[建筑小精灵] 已取消停留，恢复跟随与施工。")
							.withStyle(nextStaying ? ChatFormatting.YELLOW : ChatFormatting.GREEN)
			);
		}
		return true;
	}

	private static void tickIdle(Allay allay, ServerLevel level, ServerPlayer owner, BuilderSpriteRuntime runtime) {
		if (!runtime.getQueue().isEmpty()) {
			runtime.setState(SpriteState.CHECKING_MATERIAL);
			return;
		}
		Vec3 idleTarget = owner.position().add(0, 2.2, 0);
		double distSq = allay.position().distanceToSqr(idleTarget);
		if (distSq > 9.0) {
			if (runtime.getRepathCooldown() <= 0 || allay.getNavigation().isDone()) {
				allay.getNavigation().moveTo(idleTarget.x, idleTarget.y, idleTarget.z, 1.15);
				runtime.setRepathCooldown(12);
			}
		} else {
			allay.getNavigation().stop();
			allay.setDeltaMovement(allay.getDeltaMovement().scale(0.8));
		}
		allay.getLookControl().setLookAt(owner, 30.0f, 30.0f);
	}

	private static void tickCheckingMaterial(
			Allay allay,
			ServerLevel level,
			ServerPlayer owner,
			BuilderSpriteData data,
			BuilderSpriteRuntime runtime,
			SpriteConfig config
	) {
		SpriteCacheInventory cache = new SpriteCacheInventory(data.cacheItems());
		int checked = 0;

		while (checked < VALIDATIONS_PER_TICK) {
			BuildTask task = runtime.getQueue().peek();
			if (task == null) {
				if (runtime.getQueue().promoteDeferred()) {
					task = runtime.getQueue().peek();
				}
				if (task == null) {
					finishQueueAndNotify(allay, owner, runtime);
					return;
				}
			}
			checked++;
			if (!level.isLoaded(task.pos())) {
				runtime.getQueue().poll();
				runtime.getQueue().defer(task);
				continue;
			}

			BlockPlacementRules.PlacementEvaluation eval = BlockPlacementRules.evaluateInLevel(level, task.pos(), task.targetState());
			switch (eval.status()) {
				case ALREADY_DONE, SKIP_UNBUILDABLE, SKIP_SECONDARY_PART -> {
					runtime.getQueue().poll();
					continue;
				}
				case BLOCKED_CONFLICT -> {
					runtime.getQueue().poll();
					runtime.incrementBlockedCount();
					continue;
				}
				case DEFER_UNSUPPORTED -> {
					runtime.getQueue().poll();
					if (!runtime.getQueue().defer(task)) {
						runtime.incrementUnsupportedSkippedCount();
					}
					continue;
				}
				case PLACEABLE -> {
					Item item = eval.requiredItem();
					int count = eval.requiredCount();
					if (cache.countItem(item) >= count) {
						Vec3 hover = HoverPointFinder.findHoverPoint(
								level, allay, task.pos(), eval.secondaryPos(), config.getReachDistance()
						);
						if (hover == null) {
							runtime.getQueue().poll();
							if (!runtime.getQueue().defer(task)) {
								runtime.incrementBlockedCount();
							}
							continue;
						}
						runtime.setActiveTask(runtime.getQueue().poll());
						runtime.setActiveEvaluation(eval);
						runtime.setActiveHoverPos(hover);
						allay.setItemSlot(EquipmentSlot.MAINHAND, cache.peekDisplayStack(item));
						runtime.setState(SpriteState.MOVING_TO_BUILD);
						return;
					}

					// Need to fetch from bound chests
					BlockPos bestChest = findNearestChestWithItem(allay, level, data, item, config);
					if (bestChest != null) {
						runtime.setActiveChestPos(bestChest);
						Vec3 chestHover = HoverPointFinder.findHoverPoint(
								level, allay, bestChest, null, config.getReachDistance()
						);
						runtime.setActiveHoverPos(chestHover != null ? chestHover : Vec3.atCenterOf(bestChest).add(0, 1.0, 0));
						runtime.setState(SpriteState.MOVING_TO_CHEST);
						return;
					}

					// Skip ahead to another buildable task whose materials exist in cache or chests
					boolean skipped = runtime.getQueue().skipToFirstAvailable(candidate ->
							cache.countItem(candidate) > 0 || findNearestChestWithItem(allay, level, data, candidate, config) != null
					);
					if (skipped) {
						continue;
					}

					// Nothing buildable right now -> STALLED
					runtime.setState(SpriteState.STALLED);
					runtime.setStallPollCooldown(40);
					if (runtime.canSendFeedback(System.currentTimeMillis(), 4000L)) {
						int totalNeed = countRemainingNeeded(runtime, item);
						owner.sendOverlayMessage(
								Component.literal("[建筑小精灵] 缺少材料：" + item.getName(new ItemStack(item)).getString()
										+ " x" + Math.max(count, totalNeed) + "，等待补货...")
										.withStyle(ChatFormatting.GOLD)
						);
					}
					return;
				}
			}
		}
	}

	private static void tickMovingToChestAndFetch(
			Allay allay,
			ServerLevel level,
			ServerPlayer owner,
			BuilderSpriteData data,
			BuilderSpriteRuntime runtime,
			SpriteConfig config
	) {
		BlockPos chestPos = runtime.getActiveChestPos();
		if (chestPos == null || !level.isLoaded(chestPos)) {
			runtime.clearActiveTarget();
			runtime.setState(SpriteState.CHECKING_MATERIAL);
			return;
		}

		Vec3 chestCenter = Vec3.atCenterOf(chestPos);
		double reach = config.getReachDistance();
		if (allay.position().distanceToSqr(chestCenter) <= reach * reach) {
			performBatchFetch(allay, level, data, runtime, config, chestPos);
			runtime.clearActiveTarget();
			runtime.setState(SpriteState.CHECKING_MATERIAL);
			return;
		}

		Vec3 moveTarget = runtime.getActiveHoverPos() != null ? runtime.getActiveHoverPos() : chestCenter.add(0, 1.0, 0);
		flyWithUnstuck(allay, level, owner, moveTarget, runtime, config);
	}

	private static void performBatchFetch(
			Allay allay,
			ServerLevel level,
			BuilderSpriteData data,
			BuilderSpriteRuntime runtime,
			SpriteConfig config,
			BlockPos chestPos
	) {
		SpriteCacheInventory cache = new SpriteCacheInventory(data.cacheItems());
		Map<Item, Integer> needed = new LinkedHashMap<>();

		int scanLimit = Math.max(256, config.getLookaheadCount());
		List<BuildTask> lookahead = runtime.getQueue().peekLookahead(scanLimit);
		for (BuildTask task : lookahead) {
			Item item = task.targetState().getBlock().asItem();
			if (item != net.minecraft.world.item.Items.AIR) {
				int cost = BlockPlacementRules.computeMultiItemCost(task.targetState());
				int current = needed.getOrDefault(item, 0);
				int maxForQueue = Math.min(SpriteCacheInventory.CAPACITY * 64, current + cost);
				needed.put(item, maxForQueue);
			}
		}
		// Subtract what is already cached so we fill up to 4 full stacks without exceeding queue demand
		needed.replaceAll((item, count) -> Math.max(0, count - cache.countItem(item)));
		needed.values().removeIf(v -> v <= 0);

		int extracted = BoundContainerService.extractBatch(level, chestPos, needed, cache);
		if (extracted > 0) {
			setData(allay, data.withCacheItems(cache.toPersistentList()));
			allay.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(chestPos));
			allay.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
			level.playSound(null, chestPos, SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.7f, 1.15f);
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, chestPos.getX() + 0.5, chestPos.getY() + 1.0, chestPos.getZ() + 0.5, 6, 0.25, 0.25, 0.25, 0.02);
		}
	}

	private static void tickMovingToBuildAndPlace(
			Allay allay,
			ServerLevel level,
			ServerPlayer owner,
			BuilderSpriteData data,
			BuilderSpriteRuntime runtime,
			SpriteConfig config
	) {
		BuildTask task = runtime.getActiveTask();
		if (task == null) {
			runtime.setState(SpriteState.CHECKING_MATERIAL);
			return;
		}
		BlockPos pos = task.pos();
		if (!level.isLoaded(pos)) {
			runtime.getQueue().defer(task);
			runtime.clearActiveTarget();
			runtime.setState(SpriteState.CHECKING_MATERIAL);
			return;
		}

		Vec3 targetCenter = Vec3.atCenterOf(pos);
		double reach = config.getReachDistance();
		if (allay.position().distanceToSqr(targetCenter) <= reach * reach) {
			// Ensure sprite is not intersecting the target block before placing
			if (isOverlappingTargetBlock(allay, pos, runtime.getActiveEvaluation() != null ? runtime.getActiveEvaluation().secondaryPos() : null)) {
				Vec3 liftTarget = runtime.getActiveHoverPos() != null
						? runtime.getActiveHoverPos()
						: Vec3.atCenterOf(pos).add(0, 1.4, 0);
				flyWithUnstuck(allay, level, owner, liftTarget, runtime, config);
				return;
			}
			if (runtime.getPlaceCooldown() > 0) {
				allay.getNavigation().stop();
				allay.setDeltaMovement(allay.getDeltaMovement().scale(0.6));
				allay.getLookControl().setLookAt(targetCenter.x, targetCenter.y, targetCenter.z);
				return;
			}
			allay.getNavigation().stop();
			executePlacement(allay, level, owner, data, runtime, config, task);
			return;
		}

		Vec3 hoverTarget = runtime.getActiveHoverPos() != null ? runtime.getActiveHoverPos() : targetCenter.add(0, 1.5, 0);
		flyWithUnstuck(allay, level, owner, hoverTarget, runtime, config);
	}

	private static void executePlacement(
			Allay allay,
			ServerLevel level,
			ServerPlayer owner,
			BuilderSpriteData data,
			BuilderSpriteRuntime runtime,
			SpriteConfig config,
			BuildTask task
	) {
		BlockPlacementRules.PlacementEvaluation eval = BlockPlacementRules.evaluateInLevel(level, task.pos(), task.targetState());
		if (eval.status() != BlockPlacementRules.PlacementStatus.PLACEABLE) {
			if (eval.status() == BlockPlacementRules.PlacementStatus.BLOCKED_CONFLICT) {
				runtime.incrementBlockedCount();
			} else if (eval.status() == BlockPlacementRules.PlacementStatus.DEFER_UNSUPPORTED) {
				if (!runtime.getQueue().defer(task)) {
					runtime.incrementUnsupportedSkippedCount();
				}
			}
			runtime.clearActiveTarget();
			runtime.setState(SpriteState.CHECKING_MATERIAL);
			return;
		}

		SpriteCacheInventory cache = new SpriteCacheInventory(data.cacheItems());
		if (!cache.consumeItem(eval.requiredItem(), eval.requiredCount())) {
			runtime.getQueue().loadTasks(List.of(task), allay.blockPosition(), false);
			runtime.clearActiveTarget();
			runtime.setState(SpriteState.CHECKING_MATERIAL);
			return;
		}

		BlockState primary = eval.normalizedPrimary();
		if (eval.secondaryPos() != null && eval.secondaryState() != null) {
			level.setBlock(task.pos(), primary, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			level.setBlock(eval.secondaryPos(), eval.secondaryState(), Block.UPDATE_ALL);
			level.updateNeighborsAt(task.pos(), primary.getBlock());
		} else {
			level.setBlock(task.pos(), primary, Block.UPDATE_ALL);
		}

		setData(allay, data.withCacheItems(cache.toPersistentList()));
		allay.setItemSlot(EquipmentSlot.MAINHAND, cache.countItem(eval.requiredItem()) > 0
				? cache.peekDisplayStack(eval.requiredItem())
				: ItemStack.EMPTY);
		allay.getLookControl().setLookAt(task.pos().getX() + 0.5, task.pos().getY() + 0.5, task.pos().getZ() + 0.5);
		allay.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);

		SoundType soundType = primary.getSoundType();
		level.playSound(null, task.pos(), soundType.getPlaceSound(), SoundSource.BLOCKS,
				(soundType.getVolume() + 1.0f) / 2.0f, soundType.getPitch() * 0.8f);
		level.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, primary),
				task.pos().getX() + 0.5, task.pos().getY() + 0.5, task.pos().getZ() + 0.5,
				6, 0.25, 0.25, 0.25, 0.05
		);

		runtime.incrementCompletedCount();
		runtime.setPlaceCooldown(config.getPlaceCooldownTicks());
		runtime.clearActiveTarget();
		runtime.setState(SpriteState.CHECKING_MATERIAL);
	}

	private static void tickStalled(
			Allay allay,
			ServerLevel level,
			ServerPlayer owner,
			BuilderSpriteData data,
			BuilderSpriteRuntime runtime
	) {
		allay.setDeltaMovement(allay.getDeltaMovement().scale(0.8));
		allay.getLookControl().setLookAt(owner, 20.0f, 20.0f);
		int poll = runtime.getStallPollCooldown();
		if (poll > 0) {
			runtime.setStallPollCooldown(poll - 1);
			return;
		}
		runtime.setStallPollCooldown(40);
		if (runtime.getQueue().isEmpty()) {
			runtime.setState(SpriteState.IDLE);
		} else {
			runtime.setState(SpriteState.CHECKING_MATERIAL);
		}
	}

	private static boolean isOverlappingTargetBlock(Allay allay, BlockPos primaryPos, BlockPos secondaryPos) {
		AABB spriteBox = allay.getBoundingBox().inflate(0.12);
		if (spriteBox.intersects(new AABB(primaryPos))) {
			return true;
		}
		return secondaryPos != null && spriteBox.intersects(new AABB(secondaryPos));
	}

	private static void flyWithUnstuck(
			Allay allay,
			ServerLevel level,
			ServerPlayer owner,
			Vec3 target,
			BuilderSpriteRuntime runtime,
			SpriteConfig config
	) {
		allay.getLookControl().setLookAt(target.x, target.y, target.z);
		double distSq = allay.position().distanceToSqr(target);

		if (distSq > 2.25) {
			if (runtime.getRepathCooldown() <= 0 || allay.getNavigation().isDone()) {
				allay.getNavigation().moveTo(target.x, target.y, target.z, 1.35);
				runtime.setRepathCooldown(10);
			}
		} else {
			allay.getNavigation().stop();
			allay.getMoveControl().setWantedPosition(target.x, target.y, target.z, 1.15);
		}

		// Local collision avoidance: if scraping a wall or ceiling, nudge upward and repath
		if (allay.horizontalCollision || allay.verticalCollision) {
			Vec3 toTarget = target.subtract(allay.position());
			Vec3 horiz = new Vec3(toTarget.x, 0.0, toTarget.z);
			Vec3 dodge = horiz.lengthSqr() > 0.01
					? new Vec3(-horiz.z, 0.0, horiz.x).normalize().scale(0.18).add(0, 0.28, 0)
					: new Vec3(0, 0.30, 0);
			allay.setDeltaMovement(allay.getDeltaMovement().scale(0.5).add(dodge));
			runtime.setRepathCooldown(0);
		}

		int stuck = runtime.incrementStuckIfNotMoving(allay.position());
		if (stuck >= config.getStuckTeleportTicks()) {
			// Layered unstuck Tier 2: short-range blink teleport to validated air hover target (within 64 blocks of owner)
			if (target.distanceToSqr(owner.position()) <= config.getMaxOwnerDistance() * config.getMaxOwnerDistance()
					&& level.noCollision(allay, allay.getDimensions(allay.getPose()).makeBoundingBox(target))) {
				allay.getNavigation().stop();
				level.sendParticles(ParticleTypes.PORTAL, allay.getX(), allay.getY() + 0.3, allay.getZ(), 10, 0.2, 0.2, 0.2, 0.05);
				allay.snapTo(target.x, target.y, target.z, allay.getYRot(), allay.getXRot());
				level.sendParticles(ParticleTypes.END_ROD, target.x, target.y + 0.3, target.z, 8, 0.2, 0.2, 0.2, 0.02);
			}
			runtime.resetStuck();
		} else if (stuck >= config.getStuckDetourTicks() && stuck % 10 == 0) {
			// Layered unstuck Tier 1: gentle upward/lateral 3D detour impulse + force repath
			Vec3 dir = target.subtract(allay.position()).normalize();
			Vec3 lateral = new Vec3(-dir.z, 0.65, dir.x).normalize().scale(0.38);
			allay.setDeltaMovement(lateral);
			runtime.setRepathCooldown(0);
		}
	}

	private static BlockPos findNearestChestWithItem(
			Allay allay,
			ServerLevel level,
			BuilderSpriteData data,
			Item item,
			SpriteConfig config
	) {
		BlockPos best = null;
		double bestDistSq = Double.MAX_VALUE;
		double maxDistSq = config.getMaxChestBindRadius() * config.getMaxChestBindRadius();
		for (BlockPos pos : data.boundChests()) {
			if (!level.isLoaded(pos)) {
				continue;
			}
			double distSq = allay.blockPosition().distSqr(pos);
			if (distSq > maxDistSq) {
				continue;
			}
			if (BoundContainerService.countAvailable(level, pos, item) > 0 && distSq < bestDistSq) {
				bestDistSq = distSq;
				best = pos;
			}
		}
		return best;
	}

	private static int countRemainingNeeded(BuilderSpriteRuntime runtime, Item item) {
		int total = 0;
		for (BuildTask task : runtime.getQueue().peekLookahead(64)) {
			if (task.targetState().getBlock().asItem() == item) {
				total += BlockPlacementRules.computeMultiItemCost(task.targetState());
			}
		}
		return total;
	}

	private static void finishQueueAndNotify(Allay allay, ServerPlayer owner, BuilderSpriteRuntime runtime) {
		runtime.clearActiveTarget();
		runtime.setState(SpriteState.IDLE);
		allay.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		int completed = runtime.getCompletedCount();
		int blocked = runtime.getBlockedCount();
		int unsupported = runtime.getUnsupportedSkippedCount();
		if (completed > 0 || blocked > 0 || unsupported > 0) {
			String msg = String.format(
					"[建筑小精灵] 施工完成！已放置 %d 个方块%s%s",
					completed,
					blocked > 0 ? String.format("，跳过阻挡冲突 %d 处", blocked) : "",
					unsupported > 0 ? String.format("，跳过缺支撑方块 %d 处", unsupported) : ""
			);
			owner.sendSystemMessage(Component.literal(msg).withStyle(ChatFormatting.GREEN));
			runtime.resetSessionCounters();
		}
	}
}
