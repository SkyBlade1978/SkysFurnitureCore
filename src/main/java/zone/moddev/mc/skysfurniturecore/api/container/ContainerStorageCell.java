package zone.moddev.mc.skysfurniturecore.api.container;

import zone.moddev.mc.skysfurniturecore.api.storage.StorageTile;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** A normal server-owned inventory with at most six visible rows; pages never copy the stored stacks. */
public final class ContainerStorageCell extends Container {

	/**
	 * Maximum storage slots visible on one screen page.
	 */
	public static final int PAGE_SIZE = 54;
	private final IInventory inventory;
	private final PageInventory pageInventory;
	private final int visibleSlots;
	private int page;

	/**
	 * Opens a named cell inventory and builds its first page plus player slots.
	 * @param tile storage owner
	 * @param key registered cell key
	 * @param player viewer
	 */
	public ContainerStorageCell(StorageTile tile, String key, EntityPlayer player) {
		this.inventory = tile.getDrawer(key);
		this.visibleSlots = Math.min(PAGE_SIZE, this.inventory.getSizeInventory());
		this.pageInventory = new PageInventory();
		this.inventory.openInventory(player);
		for (int row = 0; row < this.getVisibleRows(); row++) {
			for (int column = 0; column < 9; column++) {
				this.addSlotToContainer(new Slot(this.pageInventory, row * 9 + column, 8 + column * 18, 18 + row * 18));
			}
		}
		int playerY = this.getVisibleRows() * 18 + 31;
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 9; column++) {
				this.addSlotToContainer(new Slot(player.inventory, 9 + row * 9 + column, 8 + column * 18, playerY + row * 18));
			}
		}
		for (int column = 0; column < 9; column++) {
			this.addSlotToContainer(new Slot(player.inventory, column, 8 + column * 18, playerY + 58));
		}
	}

	/**
	 * Gets the inventory's current resolved display name.
	 * @return unformatted display text
	 */
	public String getTitle() {
		return this.inventory.getDisplayName().getUnformattedText();
	}
	/**
	 * Gets the number of visible nine-slot rows.
	 * @return row count
	 */
	public int getVisibleRows() {
		return this.visibleSlots / 9;
	}
	/**
	 * Gets the selected inventory page.
	 * @return zero-based page index
	 */
	public int getPage() {
		return this.page;
	}
	/**
	 * Gets the number of pages required for the complete cell inventory.
	 * @return page count
	 */
	public int getPageCount() {
		return (this.inventory.getSizeInventory() + PAGE_SIZE - 1) / PAGE_SIZE;
	}
	/**
	 * Gets the full cell capacity independently of the visible page.
	 * @return total slot count
	 */
	public int getStorageSize() {
		return this.inventory.getSizeInventory();
	}

	@Override
	public boolean canInteractWith(EntityPlayer player) {
		return this.inventory.isUsableByPlayer(player);
	}

	@Override
	public boolean enchantItem(EntityPlayer player, int page) {
		if (!this.canInteractWith(player) || page < 0 || page >= this.getPageCount()) {
			return false;
		}
		this.page = page;
		for (IContainerListener listener : this.listeners) {
			listener.sendWindowProperty(this, 0, this.page);
			listener.sendAllContents(this, this.getInventory());
		}
		this.detectAndSendChanges();
		return true;
	}

	@Override
	public void updateProgressBar(int id, int value) {
		if (id == 0 && value >= 0 && value < this.getPageCount()) this.page = value;
	}

	@Override
	public ItemStack transferStackInSlot(EntityPlayer player, int index) {
		if (!this.canInteractWith(player) || index < 0 || index >= this.inventorySlots.size()) {
			return ItemStack.EMPTY;
		}
		Slot slot = this.inventorySlots.get(index);
		ItemStack stack = slot.getStack();
		if (stack.isEmpty()) {
			return ItemStack.EMPTY;
		}
		ItemStack original = stack.copy();
		boolean moved = index < this.visibleSlots
			? this.mergeItemStack(stack, this.visibleSlots, this.inventorySlots.size(), true)
			: this.mergeItemStack(stack, 0, this.visibleSlots, false);
		if (!moved) {
			return ItemStack.EMPTY;
		}
		if (stack.getCount() == 0) slot.putStack(ItemStack.EMPTY); else slot.onSlotChanged();
		slot.onTake(player, stack);
		return original;
	}

	@Override
	public void onContainerClosed(EntityPlayer player) {
		super.onContainerClosed(player);
		this.inventory.closeInventory(player);
	}

	private final class PageInventory extends InventoryBasic {
		PageInventory() { super("", true, ContainerStorageCell.this.visibleSlots); }
		private int realSlot(int slot) {
			return ContainerStorageCell.this.page * PAGE_SIZE + slot;
		}
		private boolean valid(int slot) {
			return slot >= 0 && slot < ContainerStorageCell.this.visibleSlots && this.realSlot(slot) < inventory.getSizeInventory();
		}
		@Override
		public ItemStack getStackInSlot(int slot) {
			return this.valid(slot) ? inventory.getStackInSlot(this.realSlot(slot)) : ItemStack.EMPTY;
		}
		@Override
		public ItemStack decrStackSize(int slot, int amount) {
			return this.valid(slot) ? inventory.decrStackSize(this.realSlot(slot), amount) : ItemStack.EMPTY;
		}
		@Override
		public ItemStack removeStackFromSlot(int slot) {
			return this.valid(slot) ? inventory.removeStackFromSlot(this.realSlot(slot)) : ItemStack.EMPTY;
		}
		@Override
		public boolean isItemValidForSlot(int slot, ItemStack stack) {
			return this.valid(slot) && inventory.isItemValidForSlot(this.realSlot(slot), stack);
		}
		@Override
		public void markDirty() {
			inventory.markDirty();
		}
		@Override
		public int getInventoryStackLimit() {
			return inventory.getInventoryStackLimit();
		}
		@Override
		public void setInventorySlotContents(int slot, ItemStack stack) {
			if (!this.valid(slot)) {
				if (!stack.isEmpty()) {
					throw new IllegalArgumentException("Slot is outside this inventory page");
				}
				return;
			}
			inventory.setInventorySlotContents(this.realSlot(slot), stack);
		}
	}
}
