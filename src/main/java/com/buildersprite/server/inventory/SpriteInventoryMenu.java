package com.buildersprite.server.inventory;

import com.buildersprite.server.data.BuilderSpriteData;
import com.buildersprite.server.data.SpriteState;
import com.buildersprite.server.entity.BuilderSpriteController;
import com.buildersprite.server.entity.BuilderSpriteRuntime;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class SpriteInventoryMenu extends HopperMenu {
	private final Allay allay;
	private final SimpleContainer backing;

	public SpriteInventoryMenu(int containerId, Inventory playerInventory, Allay allay) {
		this(containerId, playerInventory, allay, createBacking(allay));
	}

	private SpriteInventoryMenu(int containerId, Inventory playerInventory, Allay allay, SimpleContainer backing) {
		super(containerId, playerInventory, backing);
		this.allay = allay;
		this.backing = backing;
	}

	private static SimpleContainer createBacking(Allay allay) {
		SimpleContainer container = new SimpleContainer(HopperMenu.CONTAINER_SIZE);
		BuilderSpriteData data = BuilderSpriteController.getData(allay);
		if (data != null) {
			SpriteCacheInventory cache = new SpriteCacheInventory(data.cacheItems());
			for (int i = 0; i < SpriteCacheInventory.CAPACITY; i++) {
				container.setItem(i, cache.getSlot(i).copy());
			}
		}
		return container;
	}

	private void flushToSprite() {
		BuilderSpriteData data = BuilderSpriteController.getData(allay);
		if (data == null) {
			return;
		}
		List<ItemStack> updated = new ArrayList<>(SpriteCacheInventory.CAPACITY);
		for (int i = 0; i < SpriteCacheInventory.CAPACITY; i++) {
			ItemStack stack = backing.getItem(i);
			if (!stack.isEmpty()) {
				updated.add(stack.copy());
			}
		}
		BuilderSpriteController.setData(allay, data.withCacheItems(updated));
		BuilderSpriteRuntime runtime = BuilderSpriteController.getOrCreateRuntime(allay);
		if (runtime.getState() == SpriteState.STALLED && !updated.isEmpty()) {
			runtime.setState(SpriteState.CHECKING_MATERIAL);
		}
	}

	@Override
	public void clicked(int slotId, int button, ContainerInput containerInput, Player player) {
		super.clicked(slotId, button, containerInput, player);
		flushToSprite();
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		ItemStack result = super.quickMoveStack(player, index);
		flushToSprite();
		return result;
	}

	@Override
	public boolean stillValid(Player player) {
		return allay.isAlive()
				&& BuilderSpriteController.isBuilderSprite(allay)
				&& player.distanceToSqr(allay) <= 64.0;
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		flushToSprite();
	}
}
