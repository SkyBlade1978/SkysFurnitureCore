package zone.moddev.mc.skysfurniturecore.api.storage;

import java.util.ArrayList;
import java.util.List;

import zone.moddev.mc.skysfurniturecore.api.block.WallShelfBlock;
import zone.moddev.mc.skysfurniturecore.api.block.WallShelfBlock.ShelfContentKind;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceAttachmentDefinition;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceAttachmentStates;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceAttachments;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceDisplayBlocker;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceReservationRepair;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSettingHost;
import zone.moddev.mc.skysfurniturecore.api.surface.WallShelfDefinition;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Wall-shelf contents combining loose surface displays with mutually exclusive embedded media or attachments.
 */
public abstract class WallShelfTile extends DisplayStorageTile implements SurfaceSettingHost {

	private String attachmentState = SurfaceAttachmentStates.NONE;
	private String legacyAttachment;

	private final SurfaceSetting setting = new SurfaceSetting();
	@Override
	public SurfaceSetting getSurfaceSetting() {
		return this.setting;
	}

	@Override
	public void markSurfaceSettingChanged() {
		this.markForUpdate();
	}

	@Override
	public double getSurfaceHeight() {
		return this.definition.getSurfaceHeight();
	}

	private EnumFacing getShelfFacing() {
		return this.world == null ? EnumFacing.NORTH : this.world.getBlockState(this.pos).getActualState(this.world, this.pos).getValue(WallShelfBlock.FACING);
	}

	@Override
	public double getSurfaceOffsetX() {
		return -this.getShelfFacing().getXOffset() * this.definition.getDisplayOffset();
	}

	@Override
	public double getSurfaceOffsetZ() {
		return -this.getShelfFacing().getZOffset() * this.definition.getDisplayOffset();
	}

	@Override
	public EnumFacing.Axis getSurfaceAxis() {
		return this.getShelfFacing().getAxis() == EnumFacing.Axis.X ? EnumFacing.Axis.Z : EnumFacing.Axis.X;
	}

	@Override
	public void onLoad() {
		super.onLoad();
		if (this.restoreLegacyAttachment())
			this.markForUpdate(true);
		if (this.hasDisplayedItem()) {
			SurfaceReservationRepair.enqueue(this.world, this.pos);
		}
	}

	@Override
	protected boolean tryFeed(ItemStack stack, boolean simulate) {
		Block block = this.world.getBlockState(this.pos).getBlock();
		return block instanceof WallShelfBlock && ((WallShelfBlock) block).feedDisplay(this.world, this.pos, this, stack, simulate);
	}
	private final WallShelfDefinition definition;

	/**
	 * Creates empty embedded slots from the wall-shelf definition.
	 * @param definition geometry and embedded capacity definition
	 */
	protected WallShelfTile(WallShelfDefinition definition) {
		this.definition = definition;
		this.embeddedItems = new ItemStack[definition.getEmbeddedSlots()];
	}

	private ShelfContentKind embeddedKind = ShelfContentKind.NONE;
	private final ItemStack[] embeddedItems;

	/**
	 * Checks the loose surface display.
	 * @return whether any loose item is present
	 */
	public boolean hasDisplayedItem() {
		return this.setting.hasAnyItem();
	}

	/**
	 * Reads the surface system's compatibility item.
	 * @return live displayed stack, or null
	 */
	public ItemStack getDisplayedItem() {
		return this.setting.getCompatibilityItem();
	}

	/**
	 * Gets the compatibility item's saved orientation.
	 * @return display facing
	 */
	public EnumFacing getDisplayedItemFacing() {
		return this.setting.getCompatibilityFacing();
	}

	/**
	 * Checks both loose and embedded contents.
	 * @return whether the shelf has items
	 */
	public boolean hasStoredData() {
		return this.hasDisplayedItem() || this.hasEmbeddedContent();
	}

	/**
	 * Checks for a nonempty embedded category.
	 * @return whether embedded items are present
	 */
	public boolean hasEmbeddedContent() {
		return this.embeddedKind != ShelfContentKind.NONE && this.getEmbeddedCount() > 0;
	}

	/**
	 * Reads the last occupied embedded slot without removing it.
	 * @return live stack, or null
	 */
	public ItemStack getLastEmbeddedItem() {
		for (int i = this.embeddedItems.length - 1; i >= 0; i--) {
			ItemStack itemStack = this.embeddedItems[i];

			if (itemStack != null && itemStack.getCount() > 0) {
				return itemStack;
			}
		}

		return null;
	}

	/**
	 * Reads the first occupied embedded slot without removing it.
	 * @return live stack, or null
	 */
	public ItemStack getFirstEmbeddedItem() {
		for (ItemStack itemStack : this.embeddedItems) {
			if (itemStack != null && itemStack.getCount() > 0) {
				return itemStack;
			}
		}

		return null;
	}

	/**
	 * Copies occupied embedded slots in display order.
	 * @return independent item list and stacks
	 */
	public List<ItemStack> getEmbeddedItems() {
		List<ItemStack> items = new ArrayList<>();

		for (ItemStack itemStack : this.embeddedItems) {
			if (itemStack != null && itemStack.getCount() > 0) {
				items.add(itemStack.copy());
			}
		}

		return items;
	}

	/**
	 * Gets the embedded category, normalizing an empty display to NONE.
	 * @return content category
	 */
	public ShelfContentKind getEmbeddedKind() {
		return this.hasEmbeddedContent() ? this.embeddedKind : ShelfContentKind.NONE;
	}

	/**
	 * Builds the blockstate/model content name from attachment state or media count.
	 * @return registered visual state name
	 */
	public String getShelfContents() {
		ShelfContentKind kind = this.getEmbeddedKind();
		if (kind == ShelfContentKind.ATTACHMENT)
			return this.attachmentState;
		if (kind == ShelfContentKind.FLOWER_POT)
			return SurfaceAttachmentStates.FLOWER_POT;
		if (kind == ShelfContentKind.BOOKS || kind == ShelfContentKind.RECORDS) {
			return kind.getName() + "_" + this.getEmbeddedCount();
		}
		return SurfaceAttachmentStates.NONE;
	}

	/**
	 * Looks up light emission from the registered embedded attachment.
	 * @return light level, or zero without a matching attachment
	 */
	public int getEmbeddedLightLevel() {
		if (this.getEmbeddedKind() != ShelfContentKind.ATTACHMENT)
			return 0;
		SurfaceAttachmentDefinition definition = SurfaceAttachments.get(this.world == null ? null : this.getBlockType(), this.attachmentState);
		if (definition == null) {
			for (ItemStack stack : this.embeddedItems) {
				if (stack != null) {
					definition = SurfaceAttachments.find(stack);
					break;
				}
			}
		}
		return definition == null ? 0 : definition.getLightLevel();
	}

	/**
	 * Checks category compatibility and capacity, excluding shelves with loose displayed items.
	 * @param kind proposed embedded category
	 * @return whether another item fits
	 */
	public boolean canAddEmbeddedContent(ShelfContentKind kind) {
		return kind != null && kind != ShelfContentKind.NONE && !this.hasDisplayedItem() && (this.embeddedKind == ShelfContentKind.NONE || this.embeddedKind == kind)
				&& this.getEmbeddedCount() < kind.getCapacity();
	}

	/**
	 * Copies one compatible embedded item, updating state and lighting. Does not shrink the offered stack.
	 * @param kind embedded category
	 * @param itemStack offered item
	 * @return whether insertion succeeded
	 */
	public boolean addEmbeddedContent(ShelfContentKind kind, ItemStack itemStack) {
		if (!this.canAddEmbeddedContent(kind) || itemStack == null || itemStack.getCount() <= 0) {
			return false;
		}

		int oldLight = this.getEmbeddedLightLevel();

		if (this.embeddedKind == ShelfContentKind.NONE) {
			this.embeddedKind = kind;
			if (kind == ShelfContentKind.ATTACHMENT) {
				SurfaceAttachmentDefinition attachment = SurfaceAttachments.find(itemStack);
				if (attachment == null || !attachment.allowsEmbedding()) {
					this.embeddedKind = ShelfContentKind.NONE;
					return false;
				}
				this.attachmentState = attachment.getStateName();
			}
		}

		ItemStack storedStack = itemStack.copy();
		storedStack.setCount(1);
		this.embeddedItems[this.getEmbeddedCount()] = storedStack;
		this.markForUpdate(oldLight != this.getEmbeddedLightLevel());
		return true;
	}

	/**
	 * Removes the last embedded item and updates visual/light state.
	 * @return removed exact stack, or null
	 */
	public ItemStack removeLastEmbeddedItem() {
		int oldLight = this.getEmbeddedLightLevel();

		for (int i = this.embeddedItems.length - 1; i >= 0; i--) {
			ItemStack itemStack = this.embeddedItems[i];

			if (itemStack != null && itemStack.getCount() > 0) {
				this.embeddedItems[i] = null;

				if (this.getEmbeddedCount() == 0) {
					this.embeddedKind = ShelfContentKind.NONE;
				}

				this.markForUpdate(oldLight != this.getEmbeddedLightLevel());
				return itemStack;
			}
		}

		return null;
	}

	/**
	 * Empties embedded storage and updates visual/light state.
	 * @return removed exact stacks
	 */
	public List<ItemStack> removeAllEmbeddedItems() {
		int oldLight = this.getEmbeddedLightLevel();
		List<ItemStack> drops = new ArrayList<>();

		for (int i = 0; i < this.embeddedItems.length; i++) {
			ItemStack itemStack = this.embeddedItems[i];

			if (itemStack != null && itemStack.getCount() > 0) {
				drops.add(itemStack);
				this.embeddedItems[i] = null;
			}
		}

		this.embeddedKind = ShelfContentKind.NONE;
		this.markForUpdate(oldLight != this.getEmbeddedLightLevel());
		return drops;
	}

	/**
	 * Replaces the loose display using its current compatibility facing.
	 * @param displayedItem replacement item, or null to clear it
	 */
	public void setDisplayedItem(ItemStack displayedItem) {
		this.setDisplayedItem(displayedItem, this.setting.getCompatibilityFacing());
	}

	/**
	 * Replaces the loose display and synchronizes. Callers handle item consumption or recovery.
	 * @param displayedItem replacement item, or null
	 * @param facing display orientation
	 */
	public void setDisplayedItem(ItemStack displayedItem, EnumFacing facing) {
		this.setting.setSingleItem(displayedItem, facing);
		this.markForUpdate();
	}

	/**
	 * Removes and synchronizes the compatibility display item.
	 * @return removed stack, or null
	 */
	public ItemStack removeDisplayedItem() {
		ItemStack stack = this.setting.removeCompatibilityItem();
		this.markForUpdate();
		return stack;
	}

	/**
	 * Drops loose surface contents and releases their display blockers. Call on the server.
	 * @param worldIn containing world
	 * @param pos drop position
	 */
	public void dropDisplayedItem(World worldIn, BlockPos pos) {
		SurfaceDisplayBlocker.dropItems(worldIn, pos, this);
		SurfaceDisplayBlocker.release(worldIn, pos);
	}

	/**
	 * Empties embedded storage and spawns its items. Call on the server.
	 * @param worldIn containing world
	 * @param pos drop position
	 */
	public void dropEmbeddedItems(World worldIn, BlockPos pos) {
		for (ItemStack itemStack : this.removeAllEmbeddedItems()) {
			Block.spawnAsEntity(worldIn, pos, itemStack);
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound compound) {
		super.readFromNBT(compound);
		this.clearEmbeddedItems();
		this.attachmentState = SurfaceAttachmentStates.NONE;
		this.legacyAttachment = null;

		this.setting.readFromNBT(compound);

		if (compound.hasKey("EmbeddedKind")) {
			String savedKind = compound.getString("EmbeddedKind");
			this.embeddedKind = ShelfContentKind.byName(savedKind);
			if (this.embeddedKind == ShelfContentKind.NONE && !SurfaceAttachmentStates.NONE.equals(savedKind)) {
				this.embeddedKind = ShelfContentKind.ATTACHMENT;
				this.attachmentState = savedKind;
			}
			NBTTagList list = compound.getTagList("EmbeddedItems", 10);

			for (int i = 0; i < list.tagCount(); i++) {
				NBTTagCompound itemTag = list.getCompoundTagAt(i);
				int slot = itemTag.getByte("Slot") & 255;

				if (slot >= 0 && slot < this.embeddedItems.length) {
					this.embeddedItems[slot] = new ItemStack(itemTag);
				}
			}

			if (this.getEmbeddedCount() == 0) {
				this.embeddedKind = ShelfContentKind.NONE;
			}
		} else if (compound.hasKey("EmbeddedLamp")) {
			this.legacyAttachment = compound.getString("EmbeddedLamp");
			this.restoreLegacyAttachment();
		} else {
			this.embeddedKind = ShelfContentKind.NONE;
		}
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound compound) {
		super.writeToNBT(compound);

		this.setting.writeToNBT(compound);

		if (this.hasEmbeddedContent()) {
			compound.setString("EmbeddedKind", this.embeddedKind == ShelfContentKind.ATTACHMENT ? this.attachmentState : this.embeddedKind.getName());
			NBTTagList list = new NBTTagList();

			for (int i = 0; i < this.embeddedItems.length; i++) {
				ItemStack itemStack = this.embeddedItems[i];

				if (itemStack != null && itemStack.getCount() > 0) {
					NBTTagCompound itemTag = new NBTTagCompound();
					itemTag.setByte("Slot", (byte) i);
					itemStack.writeToNBT(itemTag);
					list.appendTag(itemTag);
				}
			}

			compound.setTag("EmbeddedItems", list);
		} else {
			compound.removeTag("EmbeddedKind");
			compound.removeTag("EmbeddedItems");
		}

		if (this.legacyAttachment != null)
			compound.setString("EmbeddedLamp", this.legacyAttachment);
		else
			compound.removeTag("EmbeddedLamp");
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

	/**
	 * Counts occupied embedded item positions.
	 * @return item count
	 */
	public int getEmbeddedCount() {
		int count = 0;

		for (ItemStack itemStack : this.embeddedItems) {
			if (itemStack != null && itemStack.getCount() > 0) {
				count++;
			}
		}

		return count;
	}

	private void clearEmbeddedItems() {
		for (int i = 0; i < this.embeddedItems.length; i++) {
			this.embeddedItems[i] = null;
		}
	}

	private boolean restoreLegacyAttachment() {
		// Tile NBT can be read before its world is assigned, so keep the old tag until its owner can resolve it.
		if (this.legacyAttachment == null || this.world == null)
			return false;
		SurfaceAttachmentDefinition definition = SurfaceAttachments.get(this.getBlockType(), this.legacyAttachment);
		if (definition != null && definition.restoresLegacyItem()) {
			this.embeddedKind = ShelfContentKind.ATTACHMENT;
			this.attachmentState = definition.getStateName();
			this.embeddedItems[0] = definition.createItem();
			this.legacyAttachment = null;
			return true;
		}
		return false;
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

	@Override
	public boolean allowsSurfaceAbove(IBlockAccess world, BlockPos pos) {
		return world.getBlockState(pos.up()).getBlock() instanceof WallShelfBlock;
	}

	@Override
	public void afterSurfaceInteraction() {
		if (this.world != null && this.getBlockType() instanceof WallShelfBlock) {
			((WallShelfBlock) this.getBlockType()).releaseEmptyDisplay(this.world, this.pos);
		}
	}
}
