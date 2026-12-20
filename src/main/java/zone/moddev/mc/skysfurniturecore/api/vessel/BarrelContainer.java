package zone.moddev.mc.skysfurniturecore.api.vessel;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.SlotItemHandler;

/** Adds process slots and player inventory when batch recipes are enabled for the vessel. */
public class BarrelContainer extends Container {

	/**
	 * Ingredient slot's horizontal GUI position in pixels.
	 */
	public static final int INPUT_X = 28;
	/**
	 * Result slot's horizontal GUI position in pixels.
	 */
	public static final int RESULT_X = 132;
	/**
	 * Batch slot row's vertical GUI position in pixels.
	 */
	public static final int PROCESS_Y = 89;
	/**
	 * Player inventory's vertical GUI position in pixels.
	 */
	public static final int INVENTORY_Y = 141;
	/**
	 * Vessel whose state and optional processing slots this container exposes.
	 */
	protected final BarrelTile barrel;

	/**
	 * Creates a fluid-only container unless batch processing is enabled and a player inventory is supplied.
	 * @param barrel target vessel
	 * @param inventory player inventory, or null for a fluid-only screen
	 */
	public BarrelContainer(BarrelTile barrel, InventoryPlayer inventory) {
		this.barrel = barrel;
		if (inventory == null || !barrel.isBatchProcessingEnabled()) return;

		addSlotToContainer(new SlotItemHandler(barrel.getBatchInventory(), BarrelBatch.INGREDIENT, INPUT_X, PROCESS_Y) {
			@Override public boolean isItemValid(ItemStack stack) { return barrel.canAddBatchIngredient(stack); }
			@Override public boolean canTakeStack(EntityPlayer player) { return !barrel.isSealed() && super.canTakeStack(player); }
		});
		addSlotToContainer(new SlotItemHandler(barrel.getBatchInventory(), BarrelBatch.RESULT, RESULT_X, PROCESS_Y) {
			@Override public boolean isItemValid(ItemStack stack) { return false; }
		});
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 9; column++) {
				addSlotToContainer(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, INVENTORY_Y + row * 18));
			}
		}
		for (int column = 0; column < 9; column++) {
			addSlotToContainer(new Slot(inventory, column, 8 + column * 18, INVENTORY_Y + 58));
		}
	}

	/**
	 * Reports whether ingredient, result and player inventory slots were added.
	 * @return whether the container has processing inventory slots
	 */
	public boolean hasBatchSlots() {
		return !this.inventorySlots.isEmpty();
	}

	@Override
	public boolean canInteractWith(EntityPlayer player) { return this.barrel.isUsableByPlayer(player); }

	@Override
	public boolean enchantItem(EntityPlayer player, int button) {
		if (button != 0 || player.world.isRemote || !this.canInteractWith(player)) return false;
		this.barrel.toggleSealed();
		return true;
	}

	@Override
	public ItemStack transferStackInSlot(EntityPlayer player, int index) {
		if (index < 0 || index >= this.inventorySlots.size()) return ItemStack.EMPTY;
		Slot slot = this.inventorySlots.get(index);
		if (!slot.getHasStack() || !slot.canTakeStack(player)) return ItemStack.EMPTY;
		ItemStack stack = slot.getStack();
		ItemStack before = stack.copy();
		if (index < 2 ? !this.mergeItemStack(stack, 2, this.inventorySlots.size(), true)
				: !this.barrel.canAddBatchIngredient(stack) || !this.mergeItemStack(stack, 0, 1, false)) return ItemStack.EMPTY;
		if (stack.getCount() == 0) slot.putStack(ItemStack.EMPTY);
		else slot.onSlotChanged();
		if (index < 2) this.barrel.markForContentsUpdate();
		return before;
	}
}
