package zone.moddev.mc.skysfurniturecore.api.container;

import zone.moddev.mc.skysfurniturecore.api.block.ShelvingUnitBlock;
import zone.moddev.mc.skysfurniturecore.api.block.WallShelfBlock.ShelfContentKind;
import zone.moddev.mc.skysfurniturecore.api.storage.ShelvingUnitTile;
import zone.moddev.mc.skysfurniturecore.api.storage.ShelvingUnitTile.ShelfLevel;
import zone.moddev.mc.skysfurniturecore.api.surface.ShelfDisplayDefinition;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Shows a snapshot of one shelf level so a click always refers to the item the player saw. */
public final class ContainerShelfMedia extends Container {

	private static final int FIRST_ROW_Y = 21;
	private static final int ROW_HEIGHT = 19;
	private static final int PLAYER_INVENTORY_WINDOW = -2;

	private final World world;
	private final BlockPos pos;
	private final ShelvingUnitTile tile;
	private final ShelfLevel level;
	private final ShelfContentKind kind;
	private int mediaRevision;

	/**
	 * Creates a client placeholder picker with the standard category capacity.
	 * @param kind media category
	 */
	public ContainerShelfMedia(ShelfContentKind kind) {
		this(null, null, null, 0, kind);
	}

	/**
	 * Creates picker slots copied from a shelf level and captures its revision.
	 * @param world containing world, or null for a placeholder
	 * @param pos shelf position
	 * @param tile target shelf, or null for a placeholder
	 * @param levelIndex zero-based level index
	 * @param kind media category
	 */
	public ContainerShelfMedia(World world, BlockPos pos, ShelvingUnitTile tile, int levelIndex, ShelfContentKind kind) {
		this.world = world;
		this.pos = pos;
		this.tile = tile;
		this.level = tile == null ? null : tile.getLevel(levelIndex);
		this.kind = kind;
		this.mediaRevision = this.level == null ? 0 : this.level.getMediaRevision();

		int capacity = this.level == null ? ShelfDisplayDefinition.standardModelCount(kind) : this.level.getMediaCapacity(kind);
		InventoryBasic display = new InventoryBasic("shelvingMedia", false, capacity);
		for (int index = 0; index < capacity; index++) {
			if (this.level != null) {
				ItemStack item = this.level.copyMediaItem(index);
				if (item != null) display.setInventorySlotContents(index, item);
			}
			this.addSlotToContainer(new Slot(display, index, 11, FIRST_ROW_Y + ROW_HEIGHT * index));
		}
	}

	/**
	 * Gets the picker category.
	 * @return books, records or bottles
	 */
	public ShelfContentKind getMediaKind() {
		return this.kind;
	}

	/**
	 * Gets the configured bottle title or vanilla book/record title.
	 * @return translation key
	 */
	public String getTitleKey() {
		if (this.kind == ShelfContentKind.BOTTLES) {
			return this.level == null ? ShelfDisplayDefinition.DEFAULT_BOTTLE_PICKER_TITLE
				: this.level.getDisplayDefinition().getBottlePickerTitle();
		}

		return this.kind == ShelfContentKind.BOOKS ? "item.book.name" : "item.record.name";
	}

	@Override
	public boolean canInteractWith(EntityPlayer player) {
		return this.level != null && player.getEntityWorld() == this.world && this.world.isBlockLoaded(this.pos)
			&& this.world.getBlockState(this.pos).getBlock() instanceof ShelvingUnitBlock
			&& player.getDistanceSq(this.pos.getX() + 0.5D, this.pos.getY() + 0.5D, this.pos.getZ() + 0.5D) <= 64.0D
			&& this.world.getTileEntity(this.pos) == this.tile && this.level.getMediaRevision() == this.mediaRevision
			&& (this.level.getMediaCount() == 0 || this.level.getMediaKind() == this.kind);
	}

	@Override
	public ItemStack slotClick(int index, int mouseButton, ClickType click, EntityPlayer player) {
		return ItemStack.EMPTY;
	}

	@Override
	public boolean enchantItem(EntityPlayer player, int index) {
		// Forge uses the vanilla container button packet for selections with no cursor transfer.
		if (!this.canInteractWith(player) || index < 0 || index >= this.inventorySlots.size()) {
			return false;
		}

		Slot row = this.getSlot(index);
		int inventorySlot = player.inventory.getFirstEmptyStack();
		if (!row.getHasStack() || inventorySlot < 0) {
			return false;
		}

		// Keep the other rows in place so a queued click cannot select a different item.
		int shelfIndex = 0;
		for (int rowIndex = 0; rowIndex < index; rowIndex++) {
			if (this.getSlot(rowIndex).getHasStack()) {
				shelfIndex++;
			}
		}

		ItemStack selected = this.level.removeMedia(shelfIndex);
		player.inventory.setInventorySlotContents(inventorySlot, selected);
		player.inventory.markDirty();
		if (player instanceof EntityPlayerMP && ((EntityPlayerMP)player).connection != null) {
			((EntityPlayerMP)player).connection.sendPacket(new SPacketSetSlot(PLAYER_INVENTORY_WINDOW, inventorySlot, selected));
		}

		row.putStack(ItemStack.EMPTY);
		this.mediaRevision = this.level.getMediaRevision();
		this.level.markSurfaceSettingChanged();
		return true;
	}
}
