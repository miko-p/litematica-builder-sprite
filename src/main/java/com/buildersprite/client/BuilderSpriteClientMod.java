package com.buildersprite.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.buildersprite.BuilderSpriteMod;
import com.buildersprite.client.gui.BuilderSpriteScreen;
import com.buildersprite.client.litematica.LitematicaSyncController;
import com.buildersprite.core.network.SpriteControlPayload;
import com.mojang.brigadier.Command;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class BuilderSpriteClientMod implements ClientModInitializer {
	private static KeyMapping syncKey;
	private static KeyMapping autoSyncKey;
	private static KeyMapping pauseKey;
	private static KeyMapping menuKey;

	private static boolean hasLitematica = false;
	private static Object litematicaControllerObj = null;

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath(BuilderSpriteMod.MOD_ID, "main")
		);
		syncKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.builder_sprite.sync",
				InputConstants.KEY_B,
				category
		));
		autoSyncKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.builder_sprite.autosync",
				InputConstants.KEY_N,
				category
		));
		pauseKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.builder_sprite.pause",
				InputConstants.KEY_V,
				category
		));
		menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.builder_sprite.menu",
				InputConstants.KEY_P,
				category
		));

		hasLitematica = FabricLoader.getInstance().isModLoaded("litematica");
		if (hasLitematica) {
			litematicaControllerObj = LitematicaBridge.createController();
			BuilderSpriteMod.LOGGER.info("Litematica detected; client schematic sync enabled.");
		} else {
			BuilderSpriteMod.LOGGER.info("Litematica not installed; client running without schematic sync.");
		}

		ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
		registerClientCommands();
	}

	private void onClientTick(Minecraft mc) {
		if (hasLitematica && litematicaControllerObj != null) {
			LitematicaBridge.tick(litematicaControllerObj, mc);
		}
		while (syncKey.consumeClick()) {
			triggerSync(mc);
		}
		while (autoSyncKey.consumeClick()) {
			toggleAutoSync(mc);
		}
		while (pauseKey.consumeClick()) {
			sendControl(mc, SpriteControlPayload.Action.TOGGLE_PAUSE);
		}
		while (menuKey.consumeClick()) {
			openMenu(mc);
		}
	}

	public static void openMenu(Minecraft mc) {
		if (mc != null && mc.player != null) {
			mc.setScreenAndShow(new BuilderSpriteScreen());
		}
	}

	public static boolean isLitematicaLoaded() {
		return hasLitematica;
	}

	public static boolean isAutoSyncEnabled() {
		return hasLitematica && litematicaControllerObj != null && LitematicaBridge.isAuto(litematicaControllerObj);
	}

	private static void registerClientCommands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
				dispatcher.register(
						ClientCommands.literal("bsprite")
								.then(ClientCommands.literal("sync")
										.executes(ctx -> {
											triggerSync(Minecraft.getInstance());
											return Command.SINGLE_SUCCESS;
										}))
								.then(ClientCommands.literal("autosync")
										.executes(ctx -> {
											toggleAutoSync(Minecraft.getInstance());
											return Command.SINGLE_SUCCESS;
										})
										.then(ClientCommands.literal("on")
												.executes(ctx -> {
													setAutoSync(Minecraft.getInstance(), true);
													return Command.SINGLE_SUCCESS;
												}))
										.then(ClientCommands.literal("off")
												.executes(ctx -> {
													setAutoSync(Minecraft.getInstance(), false);
													return Command.SINGLE_SUCCESS;
												})))
								.then(ClientCommands.literal("pause")
										.executes(ctx -> {
											sendControl(Minecraft.getInstance(), SpriteControlPayload.Action.TOGGLE_PAUSE);
											return Command.SINGLE_SUCCESS;
										}))
								.then(ClientCommands.literal("clear")
										.executes(ctx -> {
											sendControl(Minecraft.getInstance(), SpriteControlPayload.Action.CLEAR_QUEUE);
											return Command.SINGLE_SUCCESS;
										}))
								.then(ClientCommands.literal("recall")
										.executes(ctx -> {
											sendControl(Minecraft.getInstance(), SpriteControlPayload.Action.RECALL);
											return Command.SINGLE_SUCCESS;
										}))
								.then(ClientCommands.literal("menu")
										.executes(ctx -> {
											Minecraft mc = Minecraft.getInstance();
											mc.execute(() -> openMenu(mc));
											return Command.SINGLE_SUCCESS;
										}))
				)
		);
	}

	public static void triggerSync(Minecraft mc) {
		if (mc == null) {
			return;
		}
		if (!hasLitematica || litematicaControllerObj == null) {
			if (mc.player != null) {
				mc.player.sendOverlayMessage(
						Component.literal("[建筑小精灵] 客户端未安装 Litematica，无法读取投影。").withStyle(ChatFormatting.YELLOW)
				);
			}
			return;
		}
		LitematicaBridge.sync(litematicaControllerObj, mc);
	}

	public static void toggleAutoSync(Minecraft mc) {
		if (mc == null) {
			return;
		}
		if (!hasLitematica || litematicaControllerObj == null) {
			if (mc.player != null) {
				mc.player.sendOverlayMessage(
						Component.literal("[建筑小精灵] 客户端未安装 Litematica。").withStyle(ChatFormatting.YELLOW)
				);
			}
			return;
		}
		LitematicaBridge.toggleAuto(litematicaControllerObj, mc);
	}

	private static void setAutoSync(Minecraft mc, boolean enabled) {
		if (!hasLitematica || litematicaControllerObj == null) {
			return;
		}
		LitematicaBridge.setAuto(litematicaControllerObj, mc, enabled);
	}

	public static void sendControl(Minecraft mc, SpriteControlPayload.Action action) {
		if (mc == null || mc.player == null) {
			return;
		}
		if (!ClientPlayNetworking.canSend(SpriteControlPayload.TYPE)) {
			mc.player.sendOverlayMessage(
					Component.literal("[建筑小精灵] 当前服务器未安装 builder_sprite 模组。").withStyle(ChatFormatting.RED)
			);
			return;
		}
		ClientPlayNetworking.send(new SpriteControlPayload(action));
	}

	/**
	 * Isolated inner class so Litematica classes are never linked when Litematica is not loaded.
	 */
	private static final class LitematicaBridge {
		static Object createController() {
			return new LitematicaSyncController();
		}

		static void tick(Object controller, Minecraft mc) {
			((LitematicaSyncController) controller).tick(mc);
		}

		static void sync(Object controller, Minecraft mc) {
			((LitematicaSyncController) controller).syncSelectedPlacement(mc, false);
		}

		static void toggleAuto(Object controller, Minecraft mc) {
			((LitematicaSyncController) controller).toggleAutoFollow(mc);
		}

		static void setAuto(Object controller, Minecraft mc, boolean enabled) {
			((LitematicaSyncController) controller).setAutoFollowEnabled(mc, enabled);
		}

		static boolean isAuto(Object controller) {
			return ((LitematicaSyncController) controller).isAutoFollowEnabled();
		}
	}
}
