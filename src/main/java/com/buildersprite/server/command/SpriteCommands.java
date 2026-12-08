package com.buildersprite.server.command;

import com.buildersprite.BuilderSpriteMod;
import com.buildersprite.config.SpriteConfig;
import com.buildersprite.server.data.BuilderSpriteData;
import com.buildersprite.server.data.SpriteOwnershipManager;
import com.buildersprite.server.data.SpriteState;
import com.buildersprite.server.entity.BuilderSpriteController;
import com.buildersprite.server.entity.BuilderSpriteRuntime;
import com.buildersprite.server.interaction.SpriteInteractionHandler;
import com.buildersprite.server.inventory.SpriteCacheInventory;
import com.buildersprite.server.task.BuildTask;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class SpriteCommands {
	private SpriteCommands() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				dispatcher.register(
						Commands.literal("sprite")
								.then(Commands.literal("summon")
										.requires(src -> BuilderSpriteMod.getConfig().isAllowSurvivalSummonCommand()
												|| src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
										.executes(ctx -> {
											ServerPlayer player = ctx.getSource().getPlayerOrException();
											return BuilderSpriteController.summonSprite(player).isPresent()
													? Command.SINGLE_SUCCESS : 0;
										}))
								.then(Commands.literal("dismiss")
										.executes(ctx -> {
											ServerPlayer player = ctx.getSource().getPlayerOrException();
											return BuilderSpriteController.dismissSprite(player)
													? Command.SINGLE_SUCCESS : 0;
										}))
								.then(Commands.literal("recall")
										.executes(SpriteCommands::recall))
								.then(Commands.literal("pause")
										.executes(ctx -> setPaused(ctx, true)))
								.then(Commands.literal("resume")
										.executes(ctx -> setPaused(ctx, false)))
								.then(Commands.literal("stay")
										.executes(ctx -> setStaying(ctx, true)))
								.then(Commands.literal("follow")
										.executes(ctx -> setStaying(ctx, false)))
								.then(Commands.literal("clear")
										.executes(SpriteCommands::clearQueue))
								.then(Commands.literal("status")
										.executes(SpriteCommands::status))
								.then(Commands.literal("bind")
										.executes(SpriteCommands::bindTargetedChest))
								.then(Commands.literal("unbind")
										.executes(SpriteCommands::bindTargetedChest)
										.then(Commands.literal("all")
												.executes(SpriteCommands::unbindAll)))
								.then(Commands.literal("chests")
										.executes(SpriteCommands::listChests))
								.then(Commands.literal("test3x3")
										.executes(ctx -> enqueueTest3x3(ctx, Blocks.OAK_PLANKS))
										.then(Commands.argument("block", StringArgumentType.greedyString())
												.executes(ctx -> {
													String raw = StringArgumentType.getString(ctx, "block").trim();
													Identifier id = Identifier.tryParse(raw.contains(":") ? raw : "minecraft:" + raw);
													Block block = id != null && BuiltInRegistries.BLOCK.containsKey(id)
															? BuiltInRegistries.BLOCK.getValue(id)
															: Blocks.OAK_PLANKS;
													return enqueueTest3x3(ctx, block);
												})))
								.then(Commands.literal("reload")
										.requires(src -> src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
										.executes(ctx -> {
											SpriteConfig reloaded = BuilderSpriteMod.reloadConfig();
											ctx.getSource().sendSuccess(
													() -> Component.literal("[建筑小精灵] 配置已重载：reach=" + reloaded.getReachDistance()
															+ ", allowSurvivalSummon=" + reloaded.isAllowSurvivalSummonCommand())
															.withStyle(ChatFormatting.GREEN),
													true
											);
											return Command.SINGLE_SUCCESS;
										}))
				)
		);
	}

	private static int recall(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		Optional<Allay> spriteOpt = SpriteOwnershipManager.get(player.level().getServer())
				.findLoadedSprite(player.level().getServer(), player.getUUID());
		if (spriteOpt.isEmpty()) {
			ctx.getSource().sendFailure(Component.literal("[建筑小精灵] 未找到已加载的建筑小精灵。"));
			return 0;
		}
		Allay sprite = spriteOpt.get();
		if (sprite.level() != player.level()) {
			ctx.getSource().sendFailure(Component.literal("[建筑小精灵] 小精灵不在当前维度。"));
			return 0;
		}
		Vec3 dest = player.position().add(0, 1.5, 0);
		sprite.snapTo(dest.x, dest.y, dest.z, player.getYRot(), 0.0f);
		BuilderSpriteController.getOrCreateRuntime(sprite).resetStuck();
		ctx.getSource().sendSuccess(() -> Component.literal("[建筑小精灵] 已召回至身边。").withStyle(ChatFormatting.AQUA), false);
		return Command.SINGLE_SUCCESS;
	}

	private static int setPaused(CommandContext<CommandSourceStack> ctx, boolean paused) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		Optional<Allay> spriteOpt = SpriteOwnershipManager.get(player.level().getServer())
				.findLoadedSprite(player.level().getServer(), player.getUUID());
		if (spriteOpt.isEmpty()) {
			ctx.getSource().sendFailure(Component.literal("[建筑小精灵] 未找到已加载的建筑小精灵。"));
			return 0;
		}
		Allay sprite = spriteOpt.get();
		BuilderSpriteData data = BuilderSpriteController.getData(sprite);
		if (data != null) {
			BuilderSpriteController.setData(sprite, data.withPaused(paused));
		}
		ctx.getSource().sendSuccess(
				() -> Component.literal(paused ? "[建筑小精灵] 已暂停。" : "[建筑小精灵] 已恢复。").withStyle(ChatFormatting.GREEN),
				false
		);
		return Command.SINGLE_SUCCESS;
	}

	private static int setStaying(CommandContext<CommandSourceStack> ctx, boolean staying) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		Optional<Allay> spriteOpt = SpriteOwnershipManager.get(player.level().getServer())
				.findLoadedSprite(player.level().getServer(), player.getUUID());
		if (spriteOpt.isEmpty()) {
			ctx.getSource().sendFailure(Component.literal("[建筑小精灵] 未找到已加载的建筑小精灵。"));
			return 0;
		}
		BuilderSpriteController.toggleStaying(spriteOpt.get(), player, staying);
		return Command.SINGLE_SUCCESS;
	}

	private static int clearQueue(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		Optional<Allay> spriteOpt = SpriteOwnershipManager.get(player.level().getServer())
				.findLoadedSprite(player.level().getServer(), player.getUUID());
		if (spriteOpt.isEmpty()) {
			ctx.getSource().sendFailure(Component.literal("[建筑小精灵] 未找到已加载的建筑小精灵。"));
			return 0;
		}
		BuilderSpriteRuntime runtime = BuilderSpriteController.getOrCreateRuntime(spriteOpt.get());
		runtime.getQueue().clear();
		runtime.clearActiveTarget();
		runtime.setState(SpriteState.IDLE);
		ctx.getSource().sendSuccess(() -> Component.literal("[建筑小精灵] 已清空待建队列。").withStyle(ChatFormatting.GREEN), false);
		return Command.SINGLE_SUCCESS;
	}

	private static int status(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		Optional<Allay> spriteOpt = SpriteOwnershipManager.get(player.level().getServer())
				.findLoadedSprite(player.level().getServer(), player.getUUID());
		if (spriteOpt.isEmpty()) {
			ctx.getSource().sendFailure(Component.literal("[建筑小精灵] 你当前没有已加载的建筑小精灵。"));
			return 0;
		}
		Allay sprite = spriteOpt.get();
		BuilderSpriteData data = BuilderSpriteController.getData(sprite);
		BuilderSpriteRuntime runtime = BuilderSpriteController.getOrCreateRuntime(sprite);
		if (data == null) {
			return 0;
		}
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
				"[建筑小精灵] 状态=%s%s%s | 队列=%d | 已建=%d | 冲突跳过=%d | 绑定箱=%d | 随身缓存=[%s]",
				runtime.getState().name(),
				data.paused() ? "(暂停)" : "",
				data.staying() ? "(停留)" : "",
				runtime.getQueue().remainingCount(),
				runtime.getCompletedCount(),
				runtime.getBlockedCount(),
				data.boundChests().size(),
				cacheDesc.isEmpty() ? "空" : cacheDesc
		);
		ctx.getSource().sendSuccess(() -> Component.literal(msg).withStyle(ChatFormatting.AQUA), false);
		return Command.SINGLE_SUCCESS;
	}

	private static int bindTargetedChest(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		HitResult hit = player.pick(6.0, 0.0f, false);
		if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
			ctx.getSource().sendFailure(Component.literal("[建筑小精灵] 请准星对准 6 格内的箱子/木桶/潜影盒。"));
			return 0;
		}
		return SpriteInteractionHandler.toggleChestBinding(player, blockHit.getBlockPos()) ? Command.SINGLE_SUCCESS : 0;
	}

	private static int unbindAll(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		Optional<Allay> spriteOpt = SpriteOwnershipManager.get(player.level().getServer())
				.findLoadedSprite(player.level().getServer(), player.getUUID());
		if (spriteOpt.isEmpty()) {
			ctx.getSource().sendFailure(Component.literal("[建筑小精灵] 未找到已加载的建筑小精灵。"));
			return 0;
		}
		Allay sprite = spriteOpt.get();
		BuilderSpriteData data = BuilderSpriteController.getData(sprite);
		if (data != null) {
			BuilderSpriteController.setData(sprite, data.withBoundChests(List.of()));
		}
		ctx.getSource().sendSuccess(() -> Component.literal("[建筑小精灵] 已清空所有绑定容器。").withStyle(ChatFormatting.YELLOW), false);
		return Command.SINGLE_SUCCESS;
	}

	private static int listChests(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		Optional<Allay> spriteOpt = SpriteOwnershipManager.get(player.level().getServer())
				.findLoadedSprite(player.level().getServer(), player.getUUID());
		if (spriteOpt.isEmpty()) {
			ctx.getSource().sendFailure(Component.literal("[建筑小精灵] 未找到已加载的建筑小精灵。"));
			return 0;
		}
		BuilderSpriteData data = BuilderSpriteController.getData(spriteOpt.get());
		if (data == null || data.boundChests().isEmpty()) {
			ctx.getSource().sendSuccess(() -> Component.literal("[建筑小精灵] 当前未绑定任何容器。").withStyle(ChatFormatting.GRAY), false);
			return Command.SINGLE_SUCCESS;
		}
		ServerLevel level = player.level();
		StringBuilder sb = new StringBuilder("[建筑小精灵] 已绑定容器 (" + data.boundChests().size() + "):");
		for (BlockPos pos : data.boundChests()) {
			sb.append("\n - ").append(pos.toShortString());
			if (level.isLoaded(pos)) {
				level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 6, 0.2, 0.2, 0.2, 0.01);
			}
		}
		ctx.getSource().sendSuccess(() -> Component.literal(sb.toString()).withStyle(ChatFormatting.AQUA), false);
		return Command.SINGLE_SUCCESS;
	}

	private static int enqueueTest3x3(CommandContext<CommandSourceStack> ctx, Block block) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		Optional<Allay> spriteOpt = SpriteOwnershipManager.get(player.level().getServer())
				.findLoadedSprite(player.level().getServer(), player.getUUID());
		if (spriteOpt.isEmpty()) {
			ctx.getSource().sendFailure(Component.literal("[建筑小精灵] 请先契约或召唤一只建筑小精灵。"));
			return 0;
		}
		Allay sprite = spriteOpt.get();
		Vec3 look = player.getLookAngle();
		BlockPos origin = player.blockPosition().offset((int) Math.round(look.x * 4), 0, (int) Math.round(look.z * 4));
		BlockState state = block.defaultBlockState();

		List<BuildTask> tasks = new ArrayList<>();
		for (int y = 0; y < 3; y++) {
			for (int x = 0; x < 3; x++) {
				for (int z = 0; z < 3; z++) {
					boolean edge = (x == 0 || x == 2 || y == 0 || y == 2 || z == 0 || z == 2);
					if (edge) {
						tasks.add(new BuildTask(origin.offset(x, y, z), state));
					}
				}
			}
		}
		BuilderSpriteRuntime runtime = BuilderSpriteController.getOrCreateRuntime(sprite);
		runtime.resetSessionCounters();
		runtime.getQueue().loadTasks(tasks, sprite.blockPosition(), true);
		runtime.setState(SpriteState.CHECKING_MATERIAL);
		ctx.getSource().sendSuccess(
				() -> Component.literal("[建筑小精灵] 已下发 3x3x3 测试任务（" + tasks.size() + " 格 "
						+ block.getName().getString() + "），起点 " + origin.toShortString())
						.withStyle(ChatFormatting.GREEN),
				false
		);
		return Command.SINGLE_SUCCESS;
	}
}
