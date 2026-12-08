package com.buildersprite.client.gui;

import com.buildersprite.client.BuilderSpriteClientMod;
import com.buildersprite.core.network.SpriteControlPayload;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class BuilderSpriteScreen extends Screen {
	private static final int PANEL_WIDTH = 316;
	private static final int PANEL_HEIGHT = 246;

	private Button autoSyncButton;

	public BuilderSpriteScreen() {
		super(Component.literal("建筑小精灵控制台"));
	}

	@Override
	protected void init() {
		int left = (this.width - PANEL_WIDTH) / 2;
		int top = (this.height - PANEL_HEIGHT) / 2;
		int colW = 142;
		int col1X = left + 12;
		int col2X = left + 162;
		int btnH = 20;

		// Section 1: Litematica Sync
		int y = top + 38;
		this.addRenderableWidget(Button.builder(
				Component.literal("同步选中投影"),
				btn -> BuilderSpriteClientMod.triggerSync(this.minecraft)
		).bounds(col1X, y, colW, btnH).build());

		this.autoSyncButton = this.addRenderableWidget(Button.builder(
				autoSyncLabel(),
				btn -> {
					BuilderSpriteClientMod.toggleAutoSync(this.minecraft);
					btn.setMessage(autoSyncLabel());
				}
		).bounds(col2X, y, colW, btnH).build());

		// Section 2: Construction Control
		y += 44;
		this.addRenderableWidget(Button.builder(
				Component.literal("暂停 / 恢复施工"),
				btn -> BuilderSpriteClientMod.sendControl(this.minecraft, SpriteControlPayload.Action.TOGGLE_PAUSE)
		).bounds(col1X, y, colW, btnH).build());

		this.addRenderableWidget(Button.builder(
				Component.literal("召回至身边"),
				btn -> BuilderSpriteClientMod.sendControl(this.minecraft, SpriteControlPayload.Action.RECALL)
		).bounds(col2X, y, colW, btnH).build());

		y += 24;
		this.addRenderableWidget(Button.builder(
				Component.literal("清空施工队列"),
				btn -> BuilderSpriteClientMod.sendControl(this.minecraft, SpriteControlPayload.Action.CLEAR_QUEUE)
		).bounds(col1X, y, colW, btnH).build());

		this.addRenderableWidget(Button.builder(
				Component.literal("查看精灵状态"),
				btn -> BuilderSpriteClientMod.sendControl(this.minecraft, SpriteControlPayload.Action.STATUS)
		).bounds(col2X, y, colW, btnH).build());

		y += 24;
		this.addRenderableWidget(Button.builder(
				Component.literal("原地停留 / 取消停留"),
				btn -> BuilderSpriteClientMod.sendControl(this.minecraft, SpriteControlPayload.Action.TOGGLE_STAY)
		).bounds(col1X, y, colW, btnH).build());

		this.addRenderableWidget(Button.builder(
				Component.literal("高亮已绑定箱子"),
				btn -> BuilderSpriteClientMod.sendControl(this.minecraft, SpriteControlPayload.Action.HIGHLIGHT_CHESTS)
		).bounds(col2X, y, colW, btnH).build());

		// Section 3: Sprite Management
		y += 44;
		this.addRenderableWidget(Button.builder(
				Component.literal("召唤小精灵"),
				btn -> BuilderSpriteClientMod.sendControl(this.minecraft, SpriteControlPayload.Action.SUMMON)
		).bounds(col1X, y, colW, btnH).build());

		this.addRenderableWidget(Button.builder(
				Component.literal("解散小精灵"),
				btn -> BuilderSpriteClientMod.sendControl(this.minecraft, SpriteControlPayload.Action.DISMISS)
		).bounds(col2X, y, colW, btnH).build());

		y += 24;
		this.addRenderableWidget(Button.builder(
				Component.literal("清空所有绑定箱"),
				btn -> BuilderSpriteClientMod.sendControl(this.minecraft, SpriteControlPayload.Action.UNBIND_ALL)
		).bounds(col1X, y, colW, btnH).build());

		this.addRenderableWidget(Button.builder(
				Component.literal("关闭"),
				btn -> this.onClose()
		).bounds(col2X, y, colW, btnH).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		int left = (this.width - PANEL_WIDTH) / 2;
		int top = (this.height - PANEL_HEIGHT) / 2;

		graphics.fill(left, top, left + PANEL_WIDTH, top + PANEL_HEIGHT, 0xCC10141C);
		graphics.fill(left, top, left + PANEL_WIDTH, top + 2, 0xFF55FFFF);
		graphics.fill(left, top + PANEL_HEIGHT - 2, left + PANEL_WIDTH, top + PANEL_HEIGHT, 0xFF55FFFF);

		graphics.centeredText(this.font, this.title, this.width / 2, top + 10, 0xFFFFFFFF);
		graphics.text(this.font, Component.literal("Litematica 蓝图同步"), left + 12, top + 26, 0xFF55FFFF);
		graphics.text(this.font, Component.literal("施工控制"), left + 12, top + 70, 0xFF55FF55);
		graphics.text(this.font, Component.literal("精灵管理"), left + 12, top + 162, 0xFFFFAA00);

		if (this.autoSyncButton != null) {
			this.autoSyncButton.setMessage(autoSyncLabel());
		}

		super.extractRenderState(graphics, mouseX, mouseY, delta);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private static Component autoSyncLabel() {
		if (!BuilderSpriteClientMod.isLitematicaLoaded()) {
			return Component.literal("自动跟层: 未装投影");
		}
		return Component.literal(BuilderSpriteClientMod.isAutoSyncEnabled() ? "自动跟层: 开启" : "自动跟层: 关闭");
	}
}
