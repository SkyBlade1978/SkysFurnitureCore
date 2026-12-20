package zone.moddev.mc.skysfurniturecore.api.storage;

import java.util.Arrays;
import java.util.Objects;

import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;

/**
 * Fixed-grid tool display retaining full item data, with capability-based feeding and unresolved-item preservation.
 */
public abstract class ToolRackTile extends DisplayStorageTile {

	private final DisplayGridDefinition grid;

	private final ItemStack[] tools;

	/**
	 * Creates empty tool slots from a shared grid definition.
	 * @param grid non-null slot and item acceptance definition
	 */
	protected ToolRackTile(DisplayGridDefinition grid) {
		this.grid = Objects.requireNonNull(grid);
		this.tools = new ItemStack[grid.getSlots()];
	}

	/**
	 * Gets the shared tool layout and acceptance policy.
	 * @return display grid
	 */
	public final DisplayGridDefinition getDisplayGrid() { return this.grid; }
	/**
	 * Gets the number of tool positions.
	 * @return slot count
	 */
	public final int getSlotCount() { return this.tools.length; }
	private final StoredInventoryData inventoryData = new StoredInventoryData();

	/**
	 * Reads a live stored tool at a valid slot index.
	 * @param slot zero-based slot
	 * @return tool stack, or null
	 */
	public ItemStack getTool(int slot) {
		return this.tools[slot];
	}

	/**
	 * Copies one accepted tool into an empty valid slot and synchronizes. Does not shrink the source stack.
	 * @param slot zero-based target slot
	 * @param stack offered tool
	 * @return whether insertion succeeded
	 */
	public boolean insertTool(int slot, ItemStack stack) {
		if (this.tools[slot] != null || !this.grid.accepts(stack)) {
			return false;
		}

		this.tools[slot] = stack.copy();
		this.tools[slot].setCount(1);
		this.syncTools();
		return true;
	}

	/**
	 * Clears a valid tool slot and synchronizes. Callers must return or drop its stack before clearing it.
	 * @param slot zero-based slot
	 */
	public void removeTool(int slot) {
		this.tools[slot] = null;
		this.syncTools();
	}

	@Override
	protected boolean tryFeed(ItemStack stack, boolean simulate) {
		if (!this.grid.accepts(stack)) {
			return false;
		}
		for (int slot = 0; slot < this.tools.length; slot++) {
			if (this.tools[slot] == null) {
				return simulate || this.insertTool(slot, stack);
			}
		}
		return false;
	}

	private void syncTools() {
		this.markDirty();
		if (this.world != null && !this.world.isRemote) {
			IBlockState state = this.world.getBlockState(this.pos);
			this.world.notifyBlockUpdate(this.pos, state, state, 2);
		}
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound tag) {
		super.writeToNBT(tag);
		this.inventoryData.write(tag, "Items", this.tools.length, this::getTool);
		return tag;
	}

	@Override
	public void readFromNBT(NBTTagCompound tag) {
		super.readFromNBT(tag);
		Arrays.fill(this.tools, null);
		this.inventoryData.read(tag, "Items", this.tools.length, this::getTool, (slot, stack) -> this.tools[slot] = stack);
	}

	/**
	 * Copies raw tool entries whose items could not be restored.
	 * @return compound containing unresolved Items data
	 */
	public NBTTagCompound getUnresolvedTools() {
		NBTTagCompound tag = new NBTTagCompound();
		this.inventoryData.writeUnresolved(tag, "Items");
		return tag;
	}

	@Override
	public NBTTagCompound getUpdateTag() {
		return this.writeToNBT(new NBTTagCompound());
	}

	@Override
	public SPacketUpdateTileEntity getUpdatePacket() {
		return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag());
	}

	@Override
	public void handleUpdateTag(NBTTagCompound tag) {
		this.readFromNBT(tag);
	}

	@Override
	public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity packet) {
		this.handleUpdateTag(packet.getNbtCompound());
	}
}
