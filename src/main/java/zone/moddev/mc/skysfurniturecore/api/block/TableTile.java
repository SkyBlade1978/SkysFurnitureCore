package zone.moddev.mc.skysfurniturecore.api.block;

import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceAttachments;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceAttachmentDefinition;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceAttachmentStates;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceDisplayBlocker;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceInteractionRegistry;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceReservationRepair;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting.Slot;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSettingHost;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Saved table displays, embedded attachments and manually blocked table joins.
 */
public class TableTile extends TileEntity implements SurfaceSettingHost {
	@Override
	public void onLoad() {
		super.onLoad();
		SurfaceReservationRepair.enqueue(this.world, this.pos);
	}

	@Override
	public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
		return oldState != newState;
	}
	private final SurfaceSetting surfaceSetting = new SurfaceSetting();
	private ItemStack embeddedItem;
	private ItemStack embeddedFlowerPotPlant;
	private String embeddedContent = SurfaceAttachmentStates.NONE;
	private int blockedConnections;

	@Override
	public double getSurfaceHeight() {
		return this.getBlockType() instanceof TableBlock ? ((TableBlock) this.getBlockType()).getDisplayBlockSurfaceYOffset() : 1.0D;
	}

	/**
	 * Checks for loose surface items.
	 * @return whether the surface is occupied
	 */
	public boolean hasDisplayedItem() {
		return this.surfaceSetting.hasAnyItem();
	}

	/**
	 * Checks the four saved join-exclusion bits.
	 * @return whether any horizontal join is blocked
	 */
	public boolean hasBlockedConnections() {
		return (this.blockedConnections & 15) != 0;
	}

	/**
	 * Checks loose items, attachments and join exclusions before discarding an otherwise empty tile.
	 * @return whether persistent state remains
	 */
	public boolean hasStoredData() {
		return this.hasDisplayedItem() || this.hasEmbeddedContent() || this.hasBlockedConnections();
	}

	/**
	 * Reads the live surface compatibility stack; treat it as read-only.
	 * @return stack, or null
	 */
	public ItemStack getDisplayedItem() {
		return this.surfaceSetting.getCompatibilityItem();
	}

	/**
	 * Gets the compatibility display's saved orientation.
	 * @return display facing
	 */
	public EnumFacing getDisplayedItemFacing() {
		return this.surfaceSetting.getCompatibilityFacing();
	}

	/**
	 * Checks that a named attachment has a nonempty stored item.
	 * @return whether an attachment is present
	 */
	public boolean hasEmbeddedContent() {
		return !SurfaceAttachmentStates.NONE.equals(this.embeddedContent) && this.embeddedItem != null && this.embeddedItem.getCount() > 0;
	}

	/**
	 * Gets the attachment's visual state name.
	 * @return attachment state, or NONE
	 */
	public String getEmbeddedContent() {
		return this.hasEmbeddedContent() ? this.embeddedContent : SurfaceAttachmentStates.NONE;
	}

	/**
	 * Looks up emitted light from the registered attachment.
	 * @return light level, or zero without a matching attachment
	 */
	public int getEmbeddedLightLevel() {
		SurfaceAttachmentDefinition attachment = SurfaceAttachments.get(this.world == null ? null : this.getBlockType(), this.getEmbeddedContent());
		if (attachment == null)
			attachment = SurfaceAttachments.find(this.embeddedItem);
		return this.hasEmbeddedContent() && attachment != null ? attachment.getLightLevel() : 0;
	}

	/**
	 * Reads the live attachment item; treat it as read-only.
	 * @return stored stack, or null
	 */
	public ItemStack getEmbeddedItem() {
		return this.embeddedItem;
	}

	/**
	 * Reads the live plant in an embedded flower pot.
	 * @return plant stack, or null
	 */
	public ItemStack getEmbeddedFlowerPotPlant() {
		return this.embeddedFlowerPotPlant;
	}

	/**
	 * Checks for a nonempty plant in the embedded pot.
	 * @return whether a plant is stored
	 */
	public boolean hasEmbeddedFlowerPotPlant() {
		return this.embeddedFlowerPotPlant != null && this.embeddedFlowerPotPlant.getCount() > 0;
	}

	/**
	 * Checks that a nonempty attachment state can occupy an otherwise clear table display.
	 * @param content proposed attachment state name
	 * @return whether it can be set
	 */
	public boolean canSetEmbeddedContent(String content) {
		return content != null && !SurfaceAttachmentStates.NONE.equals(content) && !this.hasDisplayedItem() && !this.hasEmbeddedContent();
	}

	/**
	 * Copies one attachment item and updates display/lighting without consuming the source stack.
	 * @param content attachment state name
	 * @param itemStack offered item
	 * @return whether it was stored
	 */
	public boolean setEmbeddedContent(String content, ItemStack itemStack) {
		if (!this.canSetEmbeddedContent(content) || itemStack == null || itemStack.getCount() <= 0) {
			return false;
		}

		int oldLight = this.getEmbeddedLightLevel();
		ItemStack storedStack = itemStack.copy();
		storedStack.setCount(1);
		this.embeddedContent = content;
		this.embeddedItem = storedStack;
		this.markForUpdate(oldLight != this.getEmbeddedLightLevel());
		return true;
	}

	/**
	 * Removes the attachment and clears its plant reference, then updates display/lighting. Retrieve any plant separately before calling.
	 * @return removed attachment item, or null
	 */
	public ItemStack removeEmbeddedItem() {
		int oldLight = this.getEmbeddedLightLevel();
		ItemStack itemStack = this.embeddedItem;
		this.embeddedItem = null;
		this.embeddedFlowerPotPlant = null;
		this.embeddedContent = SurfaceAttachmentStates.NONE;
		this.markForUpdate(oldLight != this.getEmbeddedLightLevel());
		return itemStack;
	}

	/**
	 * Copies one plant into an empty embedded pot without consuming the source stack.
	 * @param itemStack offered plant
	 * @return whether it was stored
	 */
	public boolean setEmbeddedFlowerPotPlant(ItemStack itemStack) {
		if (!SurfaceAttachmentStates.FLOWER_POT.equals(this.getEmbeddedContent()) || this.hasEmbeddedFlowerPotPlant() || itemStack == null || itemStack.getCount() <= 0) {
			return false;
		}

		this.embeddedFlowerPotPlant = itemStack.copy();
		this.embeddedFlowerPotPlant.setCount(1);
		this.markForUpdate();
		return true;
	}

	/**
	 * Clears and synchronizes the embedded pot's plant.
	 * @return removed exact plant, or null
	 */
	public ItemStack removeEmbeddedFlowerPotPlant() {
		ItemStack itemStack = this.embeddedFlowerPotPlant;
		this.embeddedFlowerPotPlant = null;
		this.markForUpdate();
		return itemStack;
	}

	/**
	 * Replaces loose surface content using the current compatibility facing.
	 * @param displayedItem replacement item, or null
	 */
	public void setDisplayedItem(ItemStack displayedItem) {
		this.setDisplayedItem(displayedItem, this.getDisplayedItemFacing());
	}

	/**
	 * Replaces loose surface content and synchronizes it. Callers handle consumption or recovery of previous items.
	 * @param displayedItem replacement item, or null
	 * @param facing display facing
	 */
	public void setDisplayedItem(ItemStack displayedItem, EnumFacing facing) {
		this.surfaceSetting.setSingleItem(displayedItem, facing);
		this.markSurfaceSettingChanged();
	}

	/**
	 * Removes and synchronizes the compatibility item.
	 * @return removed stack, or null
	 */
	public ItemStack removeDisplayedItem() {
		ItemStack itemStack = this.surfaceSetting.removeCompatibilityItem();
		this.markSurfaceSettingChanged();
		return itemStack;
	}

	@Override
	public SurfaceSetting getSurfaceSetting() {
		return this.surfaceSetting;
	}

	@Override
	public void markSurfaceSettingChanged() {
		this.markForUpdate(true);
	}

	/**
	 * Empties all loose surface slots, drops their items and releases blockers. Server only.
	 * @param worldIn containing world
	 * @param pos drop position
	 */
	public void dropDisplayedItem(World worldIn, BlockPos pos) {
		for (Slot slot : Slot.values()) {
			ItemStack itemStack = this.surfaceSetting.remove(slot);

			if (itemStack == null) {
				continue;
			}

			SurfaceInteractionRegistry.drop(worldIn, pos, itemStack);
		}

		this.markSurfaceSettingChanged();
		SurfaceDisplayBlocker.release(worldIn, pos);
	}

	/**
	 * Drops the embedded plant and attachment separately, clearing their stored state. Server only.
	 * @param worldIn containing world
	 * @param pos drop position
	 */
	public void dropEmbeddedItem(World worldIn, BlockPos pos) {
		ItemStack plantStack = this.removeEmbeddedFlowerPotPlant();

		if (plantStack != null) {
			Block.spawnAsEntity(worldIn, pos, plantStack);
		}

		ItemStack itemStack = this.removeEmbeddedItem();

		if (itemStack != null) {
			Block.spawnAsEntity(worldIn, pos, itemStack);
		}
	}

	/**
	 * Tests a saved horizontal join exclusion.
	 * @param direction neighboring direction
	 * @return whether joining is blocked
	 */
	public boolean isConnectionBlocked(EnumFacing direction) {
		return (this.blockedConnections & this.directionToMask(direction)) != 0;
	}

	/**
	 * Changes a horizontal join exclusion and synchronizes it. Unsupported directions are ignored.
	 * @param direction neighboring direction
	 * @param blocked whether to block joining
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
			this.markForUpdate();
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound compound) {
		super.readFromNBT(compound);
		this.surfaceSetting.readFromNBT(compound);

		if (compound.hasKey("EmbeddedContent") && compound.hasKey("EmbeddedItem")) {
			this.embeddedContent = compound.getString("EmbeddedContent");
			this.embeddedItem = new ItemStack(compound.getCompoundTag("EmbeddedItem"));

			if (!this.hasEmbeddedContent()) {
				this.embeddedContent = SurfaceAttachmentStates.NONE;
				this.embeddedItem = null;
			}
		} else {
			this.embeddedContent = SurfaceAttachmentStates.NONE;
			this.embeddedItem = null;
		}

		if (compound.hasKey("EmbeddedFlowerPotPlant")) {
			this.embeddedFlowerPotPlant = new ItemStack(compound.getCompoundTag("EmbeddedFlowerPotPlant"));
		} else {
			this.embeddedFlowerPotPlant = null;
		}

		this.blockedConnections = compound.getInteger("BlockedConnections") & 15;
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound compound) {
		super.writeToNBT(compound);

		this.surfaceSetting.writeToNBT(compound);

		if (this.hasEmbeddedContent()) {
			NBTTagCompound itemTag = new NBTTagCompound();
			this.embeddedItem.writeToNBT(itemTag);
			compound.setString("EmbeddedContent", this.embeddedContent);
			compound.setTag("EmbeddedItem", itemTag);

			if (this.hasEmbeddedFlowerPotPlant()) {
				NBTTagCompound plantTag = new NBTTagCompound();
				this.embeddedFlowerPotPlant.writeToNBT(plantTag);
				compound.setTag("EmbeddedFlowerPotPlant", plantTag);
			} else {
				compound.removeTag("EmbeddedFlowerPotPlant");
			}
		} else {
			compound.removeTag("EmbeddedContent");
			compound.removeTag("EmbeddedItem");
			compound.removeTag("EmbeddedFlowerPotPlant");
		}

		compound.setInteger("BlockedConnections", this.blockedConnections & 15);

		return compound;
	}

	@Override
	public SPacketUpdateTileEntity getUpdatePacket() {
		return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag());
	}

	@Override
	public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
		int oldLight = this.getEmbeddedLightLevel();
		this.readFromNBT(pkt.getNbtCompound());
		this.refreshRender();

		if (oldLight != this.getEmbeddedLightLevel()) {
			this.refreshLighting();
		}
	}

	@Override
	public NBTTagCompound getUpdateTag() {
		return this.writeToNBT(new NBTTagCompound());
	}

	private void markForUpdate() {
		this.markForUpdate(false);
	}

	private void markForUpdate(boolean lightChanged) {
		this.markDirty();

		if (this.world != null && !this.world.isRemote) {
			this.world.notifyBlockUpdate(this.pos, this.world.getBlockState(this.pos), this.world.getBlockState(this.pos), 3);
		}

		if (lightChanged) {
			this.refreshLighting();
		}
	}

	private void refreshLighting() {
		if (this.world == null || this.pos == null) {
			return;
		}

		this.world.checkLight(this.pos);

		for (EnumFacing facing : EnumFacing.values()) {
			this.world.checkLight(this.pos.offset(facing));
		}

		if (this.world.isRemote) {
			this.world.markBlockRangeForRenderUpdate(this.pos.add(-15, -15, -15), this.pos.add(15, 15, 15));
		}
	}

	private void refreshRender() {
		if (this.world != null && this.world.isRemote && this.pos != null) {
			this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
		}
	}

	private int directionToMask(EnumFacing direction) {
		switch (direction) {
			case NORTH :
				return 1;
			case EAST :
				return 2;
			case SOUTH :
				return 4;
			case WEST :
				return 8;
			default :
				return 0;
		}
	}

	@Override
	public void afterSurfaceInteraction() {
		if (this.world != null && this.getBlockType() instanceof TableBlock) {
			((TableBlock) this.getBlockType()).removeTableEntityIfEmpty(this.world, this.pos);
		}
	}
}
