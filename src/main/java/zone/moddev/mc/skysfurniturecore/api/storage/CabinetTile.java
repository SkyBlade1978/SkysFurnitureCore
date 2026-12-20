package zone.moddev.mc.skysfurniturecore.api.storage;

import net.minecraft.util.NonNullList;
import java.util.Objects;
import javax.annotation.Nullable;

import zone.moddev.mc.skysfurniturecore.api.block.CabinetBlock;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceReservationRepair;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSettingHost;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.inventory.ItemStackHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntityLockable;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.SidedInvWrapper;

/**
 * Joinable cabinet inventory with viewer-driven door animation and preservation of unresolved saved items.
 */
public abstract class CabinetTile extends TileEntityLockable
		implements ISidedInventory, ITickable, SurfaceSettingHost {
	private final ContainerDefinition definition;

	private NonNullList<ItemStack> inventory;
	private final StoredInventoryData inventoryData = new StoredInventoryData();
	private int[] allSlots;
	private String customName;
	private final SurfaceSetting surfaceSetting = new SurfaceSetting();
	private int blockedConnections;
	private EnumFacing verticalJoinDirection;
	private float doorAngle;
	private int numPlayersUsing;
	private int ticksSinceSync;
	private final IItemHandler[] sidedHandlers = new IItemHandler[EnumFacing.values().length];
	private IItemHandler unsidedHandler;

	/**
	 * Creates a cabinet inventory sized by its content definition.
	 * @param definition non-null inventory and title definition
	 */
	protected CabinetTile(ContainerDefinition definition) {
		this.definition = Objects.requireNonNull(definition);
		this.inventory = NonNullList.withSize(definition.getSlots(), ItemStack.EMPTY);
	}

	@Override
	public double getSurfaceHeight() {
		return this.definition.getSurface() == null ? 0 : this.definition.getSurface().getHeight();
	}

	@Override
	public void onLoad() {
		super.onLoad();
		SurfaceReservationRepair.enqueue(this.world, this.pos);
	}

	/**
	 * Gets the configured number of slots in this cabinet half.
	 * @return slot count
	 */
	protected int getInventorySize() {
		return this.definition.getSlots();
	}

	private static int[] createSlotArray(int inventorySize) {
		int[] slots = new int[inventorySize];

		for (int i = 0; i < slots.length; i++) {
			slots[i] = i;
		}

		return slots;
	}

	private int[] getAllSlots() {
		if (this.allSlots == null || this.allSlots.length != this.inventory.size()) {
			this.allSlots = createSlotArray(this.inventory.size());
		}

		return this.allSlots;
	}

	@Override
	public int getSizeInventory() {
		return this.inventory.size();
	}

	@Override
	public ItemStack getStackInSlot(int index) {
		return this.inventory.get(index);
	}

	@Override
	public ItemStack decrStackSize(int index, int count) {
		ItemStack itemStack = ItemStackHelper.getAndSplit(this.inventory, index, count);

		if (!itemStack.isEmpty()) {
			this.markDirty();
		}

		return itemStack;
	}

	@Override
	public ItemStack removeStackFromSlot(int index) {
		ItemStack itemStack = ItemStackHelper.getAndRemove(this.inventory, index);

		if (!itemStack.isEmpty()) {
			this.markDirty();
		}

		return itemStack;
	}

	@Override
	public void setInventorySlotContents(int index, @Nullable ItemStack stack) {
		this.inventory.set(index, stack == null ? ItemStack.EMPTY : stack);

		if (stack != null && stack.getCount() > this.getInventoryStackLimit()) {
			stack.setCount(this.getInventoryStackLimit());
		}

		this.markDirty();
	}

	@Override
	public String getName() {
		return this.hasCustomName() ? this.customName : this.definition.getTitle();
	}

	@Override
	public boolean hasCustomName() {
		return this.customName != null && !this.customName.isEmpty();
	}

	/**
	 * Sets the inventory's custom name and marks saved data dirty.
	 * @param customName display name
	 */
	public void setCustomName(String customName) {
		this.customName = customName;
		this.markDirty();
	}

	@Override
	public String getGuiID() {
		return "minecraft:chest";
	}

	@Override
	public Container createContainer(InventoryPlayer playerInventory, EntityPlayer playerIn) {
		return new ContainerChest(playerInventory, this, playerIn);
	}

	@Override
	public int getInventoryStackLimit() {
		return 64;
	}

	@Override
	public boolean isUsableByPlayer(EntityPlayer player) {
		return this.world.getTileEntity(this.pos) != this ? false
			: player.getDistanceSq(this.pos.getX() + 0.5D, this.pos.getY() + 0.5D,
				this.pos.getZ() + 0.5D) <= 64.0D;
	}

	@Override
	public void openInventory(EntityPlayer player) {
		if (player != null && !player.isSpectator()) {
			if (this.numPlayersUsing < 0) {
				this.numPlayersUsing = 0;
			}

			++this.numPlayersUsing;
			this.syncViewerCount();
		}
	}

	@Override
	public void closeInventory(EntityPlayer player) {
		if (player != null && !player.isSpectator() && this.getBlockType() instanceof CabinetBlock) {
			--this.numPlayersUsing;
			this.syncViewerCount();
		}
	}

	@Override
	public void update() {
		++this.ticksSinceSync;

		if (!this.world.isRemote && this.numPlayersUsing != 0
				&& (this.ticksSinceSync + this.pos.getX() + this.pos.getY() + this.pos.getZ()) % 200 == 0) {
			this.recalculatePlayersUsing();
		}

		boolean wasVisuallyOpen = this.isVisuallyOpen();

		if (this.numPlayersUsing > 0 && this.doorAngle == 0.0F && this.shouldPlayDoorSound()) {
			this.playDoorSound(SoundEvents.BLOCK_CHEST_OPEN);
		}

		if ((this.numPlayersUsing == 0 && this.doorAngle > 0.0F)
				|| (this.numPlayersUsing > 0 && this.doorAngle < 1.0F)) {
			float previousAngle = this.doorAngle;

			if (this.numPlayersUsing > 0) {
				this.doorAngle += 0.1F;
			} else {
				this.doorAngle -= 0.1F;
			}

			if (this.doorAngle > 1.0F) {
				this.doorAngle = 1.0F;
			}
			if (this.doorAngle < 0.0F) {
				this.doorAngle = 0.0F;
			}

			if (this.doorAngle < 0.5F && previousAngle >= 0.5F && this.shouldPlayDoorSound()) {
				this.playDoorSound(SoundEvents.BLOCK_CHEST_CLOSE);
			}
		}

		if (wasVisuallyOpen != this.isVisuallyOpen()) {
			this.refreshRender();
		}
	}

	@Override
	public boolean receiveClientEvent(int id, int type) {
		if (id == 1) {
			this.numPlayersUsing = type;
			this.refreshRender();
			return true;
		}

		return super.receiveClientEvent(id, type);
	}

	/**
	 * Checks for viewers or a door still closing.
	 * @return whether an open-door model is needed
	 */
	public boolean isVisuallyOpen() {
		return this.numPlayersUsing > 0 || this.doorAngle > 0.0F;
	}

	private void syncViewerCount() {
		if (this.world == null || this.pos == null) {
			return;
		}

		this.world.addBlockEvent(this.pos, this.getBlockType(), 1, this.numPlayersUsing);
		this.world.notifyNeighborsOfStateChange(this.pos, this.getBlockType(), true);
		this.world.notifyNeighborsOfStateChange(this.pos.down(), this.getBlockType(), true);
		this.refreshRender();
	}

	private void recalculatePlayersUsing() {
		this.numPlayersUsing = 0;
		float range = 5.0F;
		AxisAlignedBB searchBox = new AxisAlignedBB(
			this.pos.getX() - range, this.pos.getY() - range, this.pos.getZ() - range,
			this.pos.getX() + 1 + range, this.pos.getY() + 1 + range, this.pos.getZ() + 1 + range);

		for (EntityPlayer player : this.world.getEntitiesWithinAABB(EntityPlayer.class, searchBox)) {
			if (player.openContainer instanceof ContainerChest) {
				IInventory inventory = ((ContainerChest)player.openContainer).getLowerChestInventory();

				if (inventory == this || inventory instanceof InventoryLargeChest
						&& ((InventoryLargeChest)inventory).isPartOfLargeChest(this)) {
					++this.numPlayersUsing;
				}
			}
		}
	}

	private void playDoorSound(SoundEvent soundEvent) {
		BlockPos joinedPos = this.getJoinedCabinetPos();
		double x = this.pos.getX() + 0.5D;
		double y = this.pos.getY() + 0.5D;
		double z = this.pos.getZ() + 0.5D;

		if (joinedPos != null) {
			x = (x + joinedPos.getX() + 0.5D) / 2.0D;
			y = (y + joinedPos.getY() + 0.5D) / 2.0D;
			z = (z + joinedPos.getZ() + 0.5D) / 2.0D;
		}

		this.world.playSound(null, x, y, z, soundEvent, SoundCategory.BLOCKS, 0.5F,
			this.world.rand.nextFloat() * 0.1F + 0.9F);
	}

	private boolean shouldPlayDoorSound() {
		BlockPos joinedPos = this.getJoinedCabinetPos();
		return joinedPos == null || this.comparePositions(this.pos, joinedPos) <= 0;
	}

	private BlockPos getJoinedCabinetPos() {
		if (this.world == null || this.pos == null) {
			return null;
		}

		IBlockState state = this.world.getBlockState(this.pos);

		if (!(state.getBlock() instanceof CabinetBlock)) {
			return null;
		}

		if (this.verticalJoinDirection == EnumFacing.UP || this.verticalJoinDirection == EnumFacing.DOWN) {
			return this.pos.offset(this.verticalJoinDirection);
		}

		CabinetBlock.CabinetType type = state.getValue(CabinetBlock.TYPE);
		EnumFacing facing = state.getValue(CabinetBlock.FACING);

		if (type == CabinetBlock.CabinetType.LEFT) {
			return this.pos.offset(facing.rotateYCCW());
		}
		if (type == CabinetBlock.CabinetType.RIGHT) {
			return this.pos.offset(facing.rotateY());
		}

		return null;
	}

	private int comparePositions(BlockPos first, BlockPos second) {
		if (first.getY() != second.getY()) {
			return first.getY() < second.getY() ? -1 : 1;
		}
		if (first.getZ() != second.getZ()) {
			return first.getZ() < second.getZ() ? -1 : 1;
		}
		if (first.getX() != second.getX()) {
			return first.getX() < second.getX() ? -1 : 1;
		}

		return 0;
	}

	@Override
	public boolean isItemValidForSlot(int index, ItemStack stack) {
		return true;
	}

	@Override
	public int getField(int id) {
		return 0;
	}

	@Override
	public void setField(int id, int value) {
	}

	@Override
	public int getFieldCount() {
		return 0;
	}

	@Override
	public void clear() {
		this.inventory.clear();
		this.markDirty();
	}

	@Override
	public boolean isEmpty() {
		for (ItemStack stack : this.inventory) {
			if (!stack.isEmpty()) return false;
		}
		return true;
	}

	@Override
	public int[] getSlotsForFace(EnumFacing side) {
		return this.getAllSlots();
	}

	@Override
	public boolean canInsertItem(int index, ItemStack itemStackIn, EnumFacing direction) {
		return direction == null || direction != this.getFrontFacing();
	}

	@Override
	public boolean canExtractItem(int index, ItemStack stack, EnumFacing direction) {
		return true;
	}

	@Override
	public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
		return capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(capability, facing);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
		if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
			return (T)this.getItemHandler(facing);
		}

		return super.getCapability(capability, facing);
	}

	private IItemHandler getItemHandler(EnumFacing facing) {
		if (facing == null) {
			if (this.unsidedHandler == null) {
				this.unsidedHandler = new InvWrapper(this);
			}

			return this.unsidedHandler;
		}

		int index = facing.ordinal();

		if (this.sidedHandlers[index] == null) {
			this.sidedHandlers[index] = new SidedInvWrapper(this, facing);
		}

		return this.sidedHandlers[index];
	}

	private EnumFacing getFrontFacing() {
		if (this.world == null || this.pos == null) {
			return EnumFacing.NORTH;
		}

		IBlockState state = this.world.getBlockState(this.pos);
		return state.getBlock() instanceof CabinetBlock ? state.getValue(CabinetBlock.FACING) : EnumFacing.NORTH;
	}

	@Override
	public SurfaceSetting getSurfaceSetting() {
		return this.surfaceSetting;
	}

	@Override public double getSurfaceOffsetX() {
		IBlockState state = this.world == null ? null : this.world.getBlockState(this.pos);
		return state != null && state.getBlock() instanceof CabinetBlock
			? ((CabinetBlock)state.getBlock()).getDisplayItemXOffset(state) - 0.5D : 0;
	}
	@Override public double getSurfaceOffsetZ() {
		IBlockState state = this.world == null ? null : this.world.getBlockState(this.pos);
		return state != null && state.getBlock() instanceof CabinetBlock
			? ((CabinetBlock)state.getBlock()).getDisplayItemZOffset(state) - 0.5D : 0;
	}
	@Override public EnumFacing.Axis getSurfaceAxis() {
		IBlockState state = this.world == null ? null : this.world.getBlockState(this.pos);
		return state != null && state.getBlock() instanceof CabinetBlock
			? ((CabinetBlock)state.getBlock()).getSurfaceSettingAxis(state) : null;
	}

	@Override
	public void markSurfaceSettingChanged() {
		this.markForDisplayUpdate();
	}

	/**
	 * Reads a stored per-direction cabinet join exclusion.
	 * @param direction neighboring direction
	 * @return whether that connection is blocked
	 */
	public boolean isConnectionBlocked(EnumFacing direction) {
		return (this.blockedConnections & this.directionToMask(direction)) != 0;
	}

	/**
	 * Updates a supported direction's join exclusion and synchronizes a changed value.
	 * @param direction neighboring direction
	 * @param blocked whether to prevent joining
	 */
	public void setConnectionBlocked(EnumFacing direction, boolean blocked) {
		int mask = this.directionToMask(direction);

		if (mask == 0) {
			return;
		}

		int oldBlockedConnections = this.blockedConnections;

		if (blocked) {
			this.blockedConnections |= mask;
		} else {
			this.blockedConnections &= ~mask;
		}

		if (this.blockedConnections != oldBlockedConnections) {
			this.markForDisplayUpdate();
		}
	}

	/**
	 * Gets the stored vertical partner direction.
	 * @return UP, DOWN or null for no vertical join
	 */
	public EnumFacing getVerticalJoinDirection() {
		return this.verticalJoinDirection;
	}

	/**
	 * Stores a vertical partner direction and synchronizes the display. Nonvertical values clear it.
	 * @param direction UP, DOWN or null
	 */
	public void setVerticalJoinDirection(EnumFacing direction) {
		EnumFacing normalizedDirection = direction == EnumFacing.UP || direction == EnumFacing.DOWN ? direction : null;

		if (this.verticalJoinDirection != normalizedDirection) {
			this.verticalJoinDirection = normalizedDirection;
			this.markForDisplayUpdate();
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound compound) {
		super.readFromNBT(compound);
		this.inventory = NonNullList.withSize(this.getSizeInventory(), ItemStack.EMPTY);
		this.inventoryData.read(compound, "Items", this.inventory.size(), this::getStackInSlot,
			(slot, stack) -> this.inventory.set(slot, stack));

		if (compound.hasKey("CustomName", 8)) {
			this.customName = compound.getString("CustomName");
		} else {
			this.customName = null;
		}

		this.surfaceSetting.readFromNBT(compound);

		this.blockedConnections = compound.getInteger("BlockedConnections") & 63;
		this.verticalJoinDirection = null;

		if (compound.hasKey("VerticalJoinDirection", 3)) {
			EnumFacing direction = EnumFacing.byIndex(compound.getInteger("VerticalJoinDirection"));

			if (direction == EnumFacing.UP || direction == EnumFacing.DOWN) {
				this.verticalJoinDirection = direction;
			}
		}
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound compound) {
		super.writeToNBT(compound);
		this.inventoryData.write(compound, "Items", this.inventory.size(), this::getStackInSlot);

		if (this.hasCustomName()) {
			compound.setString("CustomName", this.customName);
		} else {
			compound.removeTag("CustomName");
		}

		this.surfaceSetting.writeToNBT(compound);

		compound.setInteger("BlockedConnections", this.blockedConnections & 63);

		if (this.verticalJoinDirection != null) {
			compound.setInteger("VerticalJoinDirection", this.verticalJoinDirection.getIndex());
		} else {
			compound.removeTag("VerticalJoinDirection");
		}

		return compound;
	}

	@Override
	public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
		return oldState.getBlock() != newState.getBlock();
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
		NBTTagCompound tag = this.writeToNBT(new NBTTagCompound());
		tag.removeTag("Items");
		tag.removeTag("ItemsUnresolved");
		return tag;
	}

	/**
	 * Copies raw item data that could not be loaded into the inventory.
	 * @return compound containing unresolved Items data
	 */
	public NBTTagCompound getUnresolvedItems() {
		NBTTagCompound data = new NBTTagCompound();
		this.inventoryData.writeUnresolved(data, "Items");
		return data;
	}

	/**
	 * Reports whether the latest inventory read restored previously unresolved item data.
	 * @return whether items were recovered
	 */
	public boolean hasRestoredItems() {
		return this.inventoryData.hasRestoredItems();
	}

	private void markForDisplayUpdate() {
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

	private int directionToMask(EnumFacing direction) {
		switch (direction) {
		case NORTH:
			return 1;
		case EAST:
			return 2;
		case SOUTH:
			return 4;
		case WEST:
			return 8;
		case UP:
			return 16;
		case DOWN:
			return 32;
		default:
			return 0;
		}
	}

}
