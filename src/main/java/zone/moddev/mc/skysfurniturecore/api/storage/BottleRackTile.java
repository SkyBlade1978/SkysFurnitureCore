package zone.moddev.mc.skysfurniturecore.api.storage;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Fixed-slot bottle storage retaining each bottle's exact item data and display facing.
 */
public abstract class BottleRackTile extends DisplayStorageTile {

	private final DisplayGridDefinition grid;

	private final ItemStack[] bottles;
	private final byte[] bottleFacings;

	/**
	 * Creates empty bottle slots from a display grid.
	 * @param grid non-null slot and placement definition
	 */
	protected BottleRackTile(DisplayGridDefinition grid) {
		this.grid = Objects.requireNonNull(grid);
		this.bottles = new ItemStack[grid.getSlots()];
		this.bottleFacings = new byte[grid.getSlots()];
		this.clearBottles();
	}

	/**
	 * Gets the slot layout shared with interaction and rendering.
	 * @return display grid
	 */
	public final DisplayGridDefinition getDisplayGrid() { return this.grid; }
	/**
	 * Gets the number of individually stored bottles.
	 * @return slot count
	 */
	public final int getSlotCount() { return this.bottles.length; }

	/**
	 * Reads a live stored stack without removing it.
	 * @param slot zero-based bottle slot
	 * @return stored stack, or null for an empty or invalid slot
	 */
	public ItemStack getBottle(int slot) {
		return this.isValidSlot(slot) ? this.bottles[slot] : null;
	}

	/**
	 * Checks for a nonempty bottle stack in a slot.
	 * @param slot zero-based slot
	 * @return whether it contains a bottle
	 */
	public boolean hasBottle(int slot) {
		ItemStack bottle = this.getBottle(slot);
		return bottle != null && bottle.getCount() > 0;
	}

	/**
	 * Checks whether any bottle slot is occupied.
	 * @return whether the rack has contents
	 */
	public boolean hasStoredData() {
		for (int i = 0; i < this.bottles.length; i++) {
			if (this.hasBottle(i)) {
				return true;
			}
		}

		return false;
	}

	/**
	 * Checks that a slot exists and has no bottle.
	 * @param slot zero-based slot
	 * @return whether insertion has an empty target
	 */
	public boolean isSlotEmpty(int slot) {
		return this.isValidSlot(slot) && !this.hasBottle(slot);
	}

	@Override
	protected boolean tryFeed(ItemStack stack, boolean simulate) {
		if (!this.grid.accepts(stack)) {
			return false;
		}

		for (int slot = 0; slot < this.bottles.length; slot++) {
			if (this.isSlotEmpty(slot)) {
				return simulate || this.insertBottle(slot, stack);
			}
		}

		return false;
	}

	/**
	 * Copies one item into an empty slot with no explicit display facing. Does not shrink the offered stack or validate its bottle type.
	 * @param slot zero-based target slot
	 * @param itemStack offered bottle
	 * @return whether insertion succeeded
	 */
	public boolean insertBottle(int slot, ItemStack itemStack) {
		return this.insertBottle(slot, itemStack, null);
	}

	/**
	 * Copies one item and its display facing into an empty slot, then synchronizes. Does not shrink the offered stack or validate its bottle type.
	 * @param slot zero-based target slot
	 * @param itemStack offered bottle
	 * @param facing display orientation, or null for the renderer's fallback
	 * @return whether insertion succeeded
	 */
	public boolean insertBottle(int slot, ItemStack itemStack, EnumFacing facing) {
		if (!this.isValidSlot(slot) || !this.isSlotEmpty(slot) || itemStack == null || itemStack.getCount() <= 0) {
			return false;
		}

		ItemStack storedStack = itemStack.copy();
		storedStack.setCount(1);
		this.bottles[slot] = storedStack;
		this.bottleFacings[slot] = this.getFacingByte(facing);
		this.markForUpdate();
		return true;
	}

	/**
	 * Empties and synchronizes one slot.
	 * @param slot zero-based bottle slot
	 * @return removed exact stack, or null if empty or invalid
	 */
	public ItemStack removeBottle(int slot) {
		if (!this.isValidSlot(slot)) {
			return null;
		}

		ItemStack itemStack = this.bottles[slot];
		this.bottles[slot] = null;
		this.bottleFacings[slot] = -1;

		if (itemStack != null) {
			this.markForUpdate();
		}

		return itemStack;
	}

	/**
	 * Empties every occupied slot and synchronizes the rack.
	 * @return removed stacks for return or drops
	 */
	public List<ItemStack> removeAllBottles() {
		List<ItemStack> drops = new ArrayList<>();

		for (int i = 0; i < this.bottles.length; i++) {
			ItemStack itemStack = this.bottles[i];

			if (itemStack != null && itemStack.getCount() > 0) {
				drops.add(itemStack);
				this.bottles[i] = null;
				this.bottleFacings[i] = -1;
			}
		}

		this.markForUpdate();
		return drops;
	}

	/**
	 * Empties the rack and spawns its bottles at a block position. Call on the server.
	 * @param worldIn containing world
	 * @param pos drop position
	 */
	public void dropBottles(World worldIn, BlockPos pos) {
		for (ItemStack itemStack : this.removeAllBottles()) {
			Block.spawnAsEntity(worldIn, pos, itemStack);
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound compound) {
		super.readFromNBT(compound);
		this.clearBottles();
		NBTTagList list = compound.getTagList("Bottles", 10);

		for (int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound itemTag = list.getCompoundTagAt(i);
			int slot = itemTag.getByte("Slot") & 255;

			if (this.isValidSlot(slot)) {
				this.bottles[slot] = new ItemStack(itemTag);
				this.bottleFacings[slot] = itemTag.hasKey("Facing") && this.isValidFacing(itemTag.getByte("Facing"))
					? itemTag.getByte("Facing") : -1;
			}
		}
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound compound) {
		super.writeToNBT(compound);
		NBTTagList list = new NBTTagList();

		for (int i = 0; i < this.bottles.length; i++) {
			ItemStack itemStack = this.bottles[i];

			if (itemStack != null && itemStack.getCount() > 0) {
				NBTTagCompound itemTag = new NBTTagCompound();
				itemTag.setByte("Slot", (byte)i);
				if (this.isValidFacing(this.bottleFacings[i])) {
					itemTag.setByte("Facing", this.bottleFacings[i]);
				}
				itemStack.writeToNBT(itemTag);
				list.appendTag(itemTag);
			}
		}

		if (list.tagCount() > 0) {
			compound.setTag("Bottles", list);
		} else {
			compound.removeTag("Bottles");
		}

		return compound;
	}

	@Override
	public SPacketUpdateTileEntity getUpdatePacket() {
		return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag());
	}

	@Override
	public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
		this.readFromNBT(pkt.getNbtCompound());
		this.refreshRender();
	}

	@Override
	public NBTTagCompound getUpdateTag() {
		return this.writeToNBT(new NBTTagCompound());
	}

	private boolean isValidSlot(int slot) {
		return slot >= 0 && slot < this.bottles.length;
	}

	/**
	 * Reads a bottle's saved horizontal display facing.
	 * @param slot zero-based bottle slot
	 * @param fallback orientation for an absent or invalid facing
	 * @return saved facing or fallback
	 */
	public EnumFacing getBottleFacing(int slot, EnumFacing fallback) {
		if (!this.isValidSlot(slot) || !this.isValidFacing(this.bottleFacings[slot])) {
			return fallback;
		}

		return EnumFacing.byHorizontalIndex(this.bottleFacings[slot]);
	}

	private void clearBottles() {
		for (int i = 0; i < this.bottles.length; i++) {
			this.bottles[i] = null;
			this.bottleFacings[i] = -1;
		}
	}

	private byte getFacingByte(EnumFacing facing) {
		return facing != null && facing.getAxis().isHorizontal() ? (byte)facing.getHorizontalIndex() : -1;
	}

	private boolean isValidFacing(byte facing) {
		return facing >= 0 && facing < 4;
	}

	private void markForUpdate() {
		this.markDirty();

		if (this.world != null && !this.world.isRemote) {
			this.world.notifyBlockUpdate(this.pos, this.world.getBlockState(this.pos),
				this.world.getBlockState(this.pos), 3);
		}
	}

	private void refreshRender() {
		if (this.world != null && this.world.isRemote && this.pos != null) {
			this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
		}
	}
}
