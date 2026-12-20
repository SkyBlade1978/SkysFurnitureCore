package zone.moddev.mc.skysfurniturecore.api.container;

import net.minecraft.util.NonNullList;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageBarrelTile;
import zone.moddev.mc.skysfurniturecore.api.vessel.BarrelBulkStorage;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

/**
 * Dry-goods quantity view and server-validated withdrawal actions; the displayed sample slot cannot be taken directly.
 */
public final class ContainerBulkBarrel extends Container {

	/**
	 * Button action requesting one stored item.
	 */
	public static final int TAKE_ONE = 0;
	/**
	 * Button action requesting up to one normal item stack.
	 */
	public static final int TAKE_STACK = 1;
	private static final int COUNT = 0;
	private static final int CAPACITY = 1;

	private final StorageBarrelTile barrel;
	private final int revision;
	private int count;
	private int capacity;

	/**
	 * Creates a read-only sample slot and snapshots the bulk content revision.
	 * @param barrel target storage vessel
	 */
	public ContainerBulkBarrel(StorageBarrelTile barrel) {
		this.barrel = barrel;
		BarrelBulkStorage storage = barrel.getBulkStorage();
		this.revision = storage.getRevision();
		this.count = storage.getCount();
		this.capacity = storage.getCapacity();
		InventoryBasic display = new InventoryBasic("bulk_barrel", false, 1);
		ItemStack sample = storage.getStack();
		if (sample != null) display.setInventorySlotContents(0, sample);
		this.addSlotToContainer(new Slot(display, 0, 12, 28) {
			@Override
			public boolean isItemValid(ItemStack stack) {
				return false;
			}

			@Override
			public boolean canTakeStack(EntityPlayer player) {
				return false;
			}
		});
	}

	/**
	 * Gets the synchronized stored dry-goods count.
	 * @return item quantity
	 */
	public int getCount() {
		return this.count;
	}

	/**
	 * Gets the synchronized capacity for the stored type.
	 * @return maximum quantity
	 */
	public int getCapacity() {
		return this.capacity;
	}

	/**
	 * Gets the content-owned dry-goods screen title.
	 * @return translation key
	 */
	public String getTitleKey() {
		return this.barrel.getBulkStorageTitleKey();
	}

	@Override
	public boolean canInteractWith(EntityPlayer player) {
		BarrelBulkStorage storage = this.barrel.getBulkStorage();
		return player.getEntityWorld() == this.barrel.getWorld() && this.barrel.isBulkBarrel()
			&& this.barrel.isUsableByPlayer(player) && storage.getCount() > 0 && storage.getRevision() == this.revision;
	}

	@Override
	public ItemStack slotClick(int slot, int button, ClickType click, EntityPlayer player) {
		return ItemStack.EMPTY;
	}

	@Override
	public void addListener(IContainerListener listener) {
		super.addListener(listener);
		listener.sendWindowProperty(this, COUNT, this.count);
		listener.sendWindowProperty(this, CAPACITY, this.capacity);
	}

	@Override
	public void detectAndSendChanges() {
		super.detectAndSendChanges();

		int current = this.barrel.getBulkStorage().getCount();
		if (current != this.count) {
			this.count = current;
			for (IContainerListener listener : this.listeners) {
				listener.sendWindowProperty(this, COUNT, current);
			}
		}
	}

	@Override
	public void updateProgressBar(int id, int data) {
		if (id == COUNT) {
			this.count = data;
		} else if (id == CAPACITY) {
			this.capacity = data;
		}
	}

	@Override
	public boolean enchantItem(EntityPlayer player, int action) {
		if (!(player instanceof EntityPlayerMP) || player.openContainer != this || !this.canInteractWith(player)
				|| !this.barrel.getWorld().isBlockModifiable(player, this.barrel.getPos())
				|| action != TAKE_ONE && action != TAKE_STACK) {
			return false;
		}

		BarrelBulkStorage storage = this.barrel.getBulkStorage();
		ItemStack requested = storage.withdraw(action == TAKE_ONE ? 1 : Integer.MAX_VALUE, true);
		if (requested == null || requested.isEmpty()) return false;

		NonNullList<ItemStack> inventory = player.inventory.mainInventory;
		ItemStack[] before = new ItemStack[inventory.size()];
		for (int slot = 0; slot < inventory.size(); slot++) {
			before[slot] = inventory.get(slot).copy();
		}

		ItemStack remainder = ItemHandlerHelper.insertItemStacked(new PlayerMainInvWrapper(player.inventory), requested, false);
		int taken = requested.getCount() - remainder.getCount();
		if (taken <= 0) {
			return false;
		}

		storage.withdraw(taken, false);
		EntityPlayerMP serverPlayer = (EntityPlayerMP)player;
		for (int slot = 0; slot < inventory.size(); slot++) {
			if (!ItemStack.areItemStacksEqual(before[slot], inventory.get(slot))) {
				serverPlayer.connection.sendPacket(new SPacketSetSlot(-2, slot, inventory.get(slot)));
			}
		}

		if (storage.getCount() == 0) {
			serverPlayer.closeScreen();
		} else {
			this.detectAndSendChanges();
		}

		return true;
	}
}
