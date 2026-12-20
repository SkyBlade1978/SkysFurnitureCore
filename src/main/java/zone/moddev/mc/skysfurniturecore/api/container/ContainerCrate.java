package zone.moddev.mc.skysfurniturecore.api.container;

import zone.moddev.mc.skysfurniturecore.api.item.ItemBlockCrate;
import zone.moddev.mc.skysfurniturecore.api.storage.CrateTile;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/**
 * Crate inventory container that validates seal state, distance and owner identity before access.
 */
public final class ContainerCrate extends Container {

	private final CrateTile crate;
	private final String title;
	private final int rows;
	private final int columns;
	private final int playerTop;

	/**
	 * Creates crate and player inventory slots.
	 * @param crate target crate
	 * @param player viewer
	 * @throws IllegalArgumentException if the crate exceeds six rows
	 */
	public ContainerCrate(CrateTile crate, EntityPlayer player) {
		this.crate = crate;
		this.title = crate.getCrateLabel().getText();
		this.rows = crate.getContainerDefinition().getRows();
		this.columns = crate.getContainerDefinition().getColumns();
		this.playerTop = this.rows * 18 + 34;
		if (this.rows > 6) throw new IllegalArgumentException("A crate window supports at most six rows");
		IInventory inventory = crate.getInventory();
		for (int row = 0; row < this.rows; row++) {
			for (int column = 0; column < this.columns; column++) {
				this.addSlotToContainer(new Slot(inventory, row * this.columns + column, this.getInventoryLeft() + column * 18, 20 + row * 18));
			}
		}

		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 9; column++) {
				this.addSlotToContainer(new Slot(player.inventory, 9 + row * 9 + column, 8 + column * 18, this.playerTop + row * 18));
			}
		}
		for (int column = 0; column < 9; column++) {
			this.addSlotToContainer(new Slot(player.inventory, column, 8 + column * 18, this.playerTop + 58));
		}
	}

	/**
	 * Gets label text captured when the screen opened.
	 * @return literal custom title, possibly empty
	 */
	public String getTitle() {
		return this.title;
	}

	/**
	 * Gets the content-defined title used without a label.
	 * @return translation key
	 */
	public String getDefaultTitle() { return this.crate.getContainerDefinition().getTitle(); }
	/**
	 * Gets the crate's visible slot rows.
	 * @return row count
	 */
	public int getRows() { return this.rows; }
	/**
	 * Gets the crate's slots per row.
	 * @return column count
	 */
	public int getColumns() { return this.columns; }
	/**
	 * Gets the complete client inventory panel height.
	 * @return height in GUI pixels
	 */
	public int getHeight() { return this.playerTop + 82; }
	/**
	 * Gets the centered crate slot grid's left edge.
	 * @return X offset in GUI pixels
	 */
	public int getInventoryLeft() { return (176 - this.columns * 18) / 2 + 1; }
	/**
	 * Gets the player inventory title position.
	 * @return Y offset in GUI pixels
	 */
	public int getPlayerTitleY() { return this.playerTop - 11; }

	@Override
	public boolean canInteractWith(EntityPlayer player) {
		return this.crate.canOpen(player);
	}

	@Override
	public ItemStack slotClick(int slot, int button, ClickType click, EntityPlayer player) {
		return this.canInteractWith(player) ? super.slotClick(slot, button, click, player) : ItemStack.EMPTY;
	}

	@Override
	public ItemStack transferStackInSlot(EntityPlayer player, int index) {
		if (!this.canInteractWith(player)) {
			return ItemStack.EMPTY;
		}
		Slot slot = this.inventorySlots.get(index);
		ItemStack stack = slot.getStack();
		if (stack.isEmpty()) {
			return ItemStack.EMPTY;
		}

		ItemStack original = stack.copy();
		int slots = this.crate.getInventory().getSizeInventory();
		if (index < slots) {
			if (!this.mergeItemStack(stack, slots, this.inventorySlots.size(), true)) {
				return ItemStack.EMPTY;
			}
		} else if (ItemBlockCrate.isPacked(stack) || !this.mergeItemStack(stack, 0, slots, false)) {
			return ItemStack.EMPTY;
		}

		if (stack.getCount() == 0) {
			slot.putStack(ItemStack.EMPTY);
		} else {
			slot.onSlotChanged();
		}
		slot.onTake(player, stack);
		return original;
	}
}
