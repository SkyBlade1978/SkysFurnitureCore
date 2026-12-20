package zone.moddev.mc.skysfurniturecore.api.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import zone.moddev.mc.skysfurniturecore.api.block.ConnectedRackBlock;
import zone.moddev.mc.skysfurniturecore.api.block.ShelvingUnitBlock;
import zone.moddev.mc.skysfurniturecore.api.block.WallShelfBlock.ShelfContentKind;
import zone.moddev.mc.skysfurniturecore.api.network.ShelfMapSync;
import zone.moddev.mc.skysfurniturecore.api.surface.ShelfDisplayDefinition;
import zone.moddev.mc.skysfurniturecore.api.surface.ShelfLayout;
import zone.moddev.mc.skysfurniturecore.api.surface.ShelvingDefinition;
import zone.moddev.mc.skysfurniturecore.api.surface.ShelvingDefinition.Level;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceContentRegistry;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceLights;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting.Slot;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSettingHost;
import zone.moddev.mc.skysfurniturecore.api.surface.VanillaShelfDisplay;

import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;

/**
 * Multi-level shelving state with separate media, labels and loose surface items on each level.
 */
public abstract class ShelvingUnitTile extends DisplayStorageTile {

	/**
	 * Maximum label text length accepted by shelving label screens.
	 */
	public static final int LABEL_MAX_LENGTH = FurnitureLabel.MAX_LENGTH;

	private final ShelvingDefinition definition;
	private final List<ShelfLevel> levels = new ArrayList<>();

	/**
	 * Creates one saved level for each level in the shelving definition.
	 * @param definition level geometry and display configuration
	 */
	protected ShelvingUnitTile(ShelvingDefinition definition) {
		this.definition = definition;
		for (int index = 0; index < definition.getLevels().size(); index++) {
			this.levels.add(new ShelfLevel(index));
		}
	}

	/**
	 * Gets a read-only list of the live shelf levels.
	 * @return levels in definition order
	 */
	public List<ShelfLevel> getLevels() {
		return Collections.unmodifiableList(this.levels);
	}

	/**
	 * Gets a level by its zero-based definition index.
	 * @param index level index
	 * @return live shelf level
	 */
	public ShelfLevel getLevel(int index) {
		return this.levels.get(index);
	}

	/**
	 * Gets a level by its stable saved key.
	 * @param key registered level key
	 * @return live shelf level
	 * @throws IllegalArgumentException for an unknown key
	 */
	public ShelfLevel getLevel(String key) {
		for (ShelfLevel level : this.levels) {
			if (level.getKey().equals(key)) return level;
		}
		throw new IllegalArgumentException("Unknown shelf: " + key);
	}
	@Override
	protected boolean tryFeed(ItemStack stack, boolean simulate) {
		IBlockState state = this.getShelvingState();
		if (!(state.getBlock() instanceof ShelvingUnitBlock) || !ShelvingUnitBlock.canFeedDisplay(stack)) {
			return false;
		}

		for (int index = this.levels.size() - 1; index >= 0; index--) {
			if (this.levels.get(index).tryFeed(stack, simulate)) return true;
		}
		return false;
	}

	/**
	 * Checks that all levels have no labels, media or loose surface items.
	 * @return whether every level is empty
	 */
	public boolean isEmpty() {
		return this.levels.stream().allMatch(ShelfLevel::isEmpty);
	}

	/**
	 * Gets the brightest displayed light across all levels.
	 * @return emitted light level from 0 to 15
	 */
	public int getDisplayLight() {
		return this.levels.stream().mapToInt(ShelfLevel::getLight).max().orElse(0);
	}

	@Override
	public void onLoad() {
		super.onLoad();
		ShelfMapSync.INSTANCE.update(this);
	}

	@Override
	public void invalidate() {
		ShelfMapSync.INSTANCE.remove(this);
		super.invalidate();
	}

	@Override
	public void onChunkUnload() {
		ShelfMapSync.INSTANCE.remove(this);
		super.onChunkUnload();
	}

	@Override
	public void readFromNBT(NBTTagCompound compound) {
		super.readFromNBT(compound);
		for (ShelfLevel level : this.levels) {
			level.readItems(compound.getCompoundTag(level.getDefinition().getSavedTag()));
		}
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound compound) {
		super.writeToNBT(compound);
		for (ShelfLevel level : this.levels) {
			compound.setTag(level.getDefinition().getSavedTag(), level.writeItems());
		}
		return compound;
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
	public void onDataPacket(NetworkManager network, SPacketUpdateTileEntity packet) {
		this.readFromNBT(packet.getNbtCompound());
		this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
		this.world.checkLight(this.pos);
	}

	private IBlockState getShelvingState() {
		return this.world == null ? null : this.world.getBlockState(this.pos);
	}

	/**
	 * Reads the owner's facing, using north when no compatible shelving state is available.
	 * @return horizontal display facing
	 */
	public EnumFacing getFacing() {
		IBlockState state = this.getShelvingState();
		return state != null && state.getBlock() instanceof ShelvingUnitBlock
			? state.getValue(BlockHorizontal.FACING) : EnumFacing.NORTH;
	}

	private double getWallOffset() {
		IBlockState state = this.getShelvingState();
		return state != null && state.getBlock() instanceof ShelvingUnitBlock && !state.getValue(ConnectedRackBlock.STANDING)
			? -(1 - this.definition.getDepth()) / 2 : 0.0D;
	}

	/**
	 * Independent saved contents and interaction host for one named shelf level.
	 */
	public final class ShelfLevel implements SurfaceSettingHost {

		private final int index;
		private final SurfaceSetting setting = new SurfaceSetting();
		private final List<ItemStack> media = new ArrayList<>();
		private int mediaRevision;
		private final FurnitureLabel label = new FurnitureLabel();

		private ShelfLevel(int index) {
			this.index = index;
		}

		/**
		 * Gets this level's position in definition order.
		 * @return zero-based level index
		 */
		public int getIndex() { return this.index; }
		/**
		 * Gets the shelving unit's shared layout and capacity settings.
		 * @return display definition
		 */
		public ShelfDisplayDefinition getDisplayDefinition() { return definition.getDisplay(); }
		/**
		 * Gets capacity for a built-in media category.
		 * @param kind books, records or bottles
		 * @return configured category capacity
		 */
		public int getMediaCapacity(ShelfContentKind kind) { return this.getDisplayDefinition().getCapacity(kind); }
		/**
		 * Gets the level's stable saved identity.
		 * @return definition key
		 */
		public String getKey() { return this.getDefinition().getKey(); }
		/**
		 * Gets this level's geometry and height configuration.
		 * @return level definition
		 */
		public Level getDefinition() {
			return definition.getLevels().get(this.index);
		}

		@Override
		public SurfaceSetting getSurfaceSetting() {
			return this.setting;
		}

		/**
		 * Checks the label, media list and loose surface display.
		 * @return whether the level has no stored content
		 */
		public boolean isEmpty() {
			return this.label.getSign() == null && this.media.isEmpty() && !this.setting.hasAnyItem();
		}

		/**
		 * Gets the level's live saved label.
		 * @return label state
		 */
		public FurnitureLabel getLabel() {
			return this.label;
		}

		/**
		 * Gets the label's stored sign; treat it as read-only.
		 * @return live sign stack, or null
		 */
		public ItemStack getLabelSign() {
			return this.label.getSign();
		}

		/**
		 * Gets the level's filtered label text.
		 * @return label text
		 */
		public String getLabelText() {
			return this.label.getText();
		}

		/**
		 * Changes the level's label; callers handle item consumption and owner synchronization.
		 * @param sign label sign
		 * @param text non-null label text
		 */
		public void setLabel(ItemStack sign, String text) {
			this.label.set(sign, text);
		}

		/**
		 * Detaches the label; callers return the sign and synchronize the owner.
		 * @return stored sign, or null
		 */
		public ItemStack removeLabel() {
			return this.label.remove();
		}

		/**
		 * Gets the number of individually stored media/arrangement items.
		 * @return item count
		 */
		public int getMediaCount() {
			return this.media.size();
		}

		/**
		 * Classifies the first stored item as books, records, bottles or an ordinary arrangement.
		 * @return media category, or NONE
		 */
		public ShelfContentKind getMediaKind() {
			return ShelvingUnitBlock.classifyMedia(this.getMediaItem(0));
		}

		/**
		 * Resolves the first item's arrangement layout, including fallback layouts for older over-capacity displays.
		 * @return applicable shelf layout, or NONE for built-in media
		 */
		public ShelfLayout getShelfLayout() {
			ShelfLayout layout = this.getMediaKind() == ShelfContentKind.NONE
				? SurfaceContentRegistry.describe(this.getMediaItem(0)).getShelfLayout()
				: ShelfLayout.NONE;
			if (layout != ShelfLayout.NONE && this.media.size() > layout.getCapacity()) {
				// Keep previously stocked rows visible and retrievable when an add-on refines its display capacity.
				if (this.media.size() <= 2) return ShelfLayout.FOOD_PAIR;
				if (this.media.size() <= 4) return ShelfLayout.FOOD_FOUR;
				if (this.media.size() <= 6) return ShelfLayout.SMALL_FOOD_ROWS;
			}
			return layout;
		}

		/**
		 * Computes one item's arrangement transform from its descriptor.
		 * @param index zero-based item index
		 * @return placement, or null when absent or outside visible capacity
		 */
		public ShelfLayout.Placement getShelfPlacement(int index) {
			ShelfLayout layout = this.getShelfLayout();
			ItemStack stack = this.getMediaItem(index);
			if (stack == null || index >= layout.getCapacity()) {
				return null;
			}
			VanillaShelfDisplay display = VanillaShelfDisplay.find(stack);
			SurfaceContentRegistry.Descriptor descriptor = display == null
				? SurfaceContentRegistry.describe(stack) : display.getShelfModel();
			return layout.place(index, descriptor);
		}

		/**
		 * Gets the number of arrangement items that fit the current visual layout.
		 * @return visible item count
		 */
		public int getVisibleArrangementCount() {
			return Math.min(this.getMediaCount(), this.getShelfLayout().getCapacity());
		}

		/**
		 * Gets the change counter used by picker screens to reject stale selections.
		 * @return current revision
		 */
		public int getMediaRevision() {
			return this.mediaRevision;
		}

		/** Treat displayed stacks as read-only. */
		public ItemStack getMediaItem(int index) {
			return index >= 0 && index < this.media.size() ? this.media.get(index) : null;
		}

		/**
		 * Copies one stored media item.
		 * @param index zero-based item index
		 * @return exact copy, or null
		 */
		public ItemStack copyMediaItem(int index) {
			ItemStack item = this.getMediaItem(index);
			return item == null ? null : item.copy();
		}

		/**
		 * Attempts to copy one item into the arrangement without consuming the offered stack.
		 * @param stack offered item
		 * @return whether it was accepted
		 */
		public boolean addMedia(ItemStack stack) {
			return this.addMedia(stack, false);
		}

		private boolean addMedia(ItemStack stack, boolean loading) {
			if (!this.canAddMedia(stack, loading)) {
				return false;
			}

			ItemStack stored = stack.copy();
			stored.setCount(1);
			this.media.add(stored);
			this.mediaRevision++;
			return true;
		}

		private boolean canAddMedia(ItemStack stack, boolean loading) {
			return stack != null && stack.getCount() > 0 && !this.setting.hasAnyItem()
				&& (loading || this.media.size() < shelfCapacity(stack))
				&& (this.media.isEmpty() || matchesDisplay(this.media.get(0), stack));
		}

		private boolean tryFeed(ItemStack stack, boolean simulate) {
			ShelfContentKind kind = ShelvingUnitBlock.classifyMedia(stack);
			boolean hasSurfaceItems = this.setting.hasAnyItem();
			if (hasSurfaceItems && (kind == ShelfContentKind.BOOKS || kind == ShelfContentKind.RECORDS)) {
				return false;
			}

			boolean structured = kind != ShelfContentKind.NONE
				|| SurfaceContentRegistry.describe(stack).getShelfLayout() != ShelfLayout.NONE;
			if (!this.media.isEmpty() || structured && !hasSurfaceItems) {
				if (simulate) {
					return this.canAddMedia(stack, false);
				}
				if (!this.addMedia(stack)) {
					return false;
				}
			} else {
				EnumFacing facing = getFacing();
				EnumFacing.Axis axis = this.getSurfaceAxis();
				if (!this.setting.canInsert(stack, facing, 0.5F, 0.5F, axis)) {
					return false;
				}
				if (simulate) {
					return true;
				}
				this.setting.insert(stack, facing, 0.5F, 0.5F, axis);
			}

			this.markSurfaceSettingChanged();
			return true;
		}

		private int shelfCapacity(ItemStack stack) {
			ShelfContentKind kind = ShelvingUnitBlock.classifyMedia(stack);
			if (kind != ShelfContentKind.NONE) {
				return this.getMediaCapacity(kind);
			}

			ShelfLayout layout = SurfaceContentRegistry.describe(stack).getShelfLayout();
			return layout.getCapacity();
		}

		private boolean matchesDisplay(ItemStack first, ItemStack incoming) {
			ShelfContentKind kind = ShelvingUnitBlock.classifyMedia(first);
			if (kind != ShelfContentKind.NONE) {
				return kind == ShelvingUnitBlock.classifyMedia(incoming);
			}

			if (first.getItem() == Items.FLINT_AND_STEEL) {
				return incoming != null && incoming.getItem() == Items.FLINT_AND_STEEL;
			}

			if (SurfaceContentRegistry.describe(first).getShelfLayout() == ShelfLayout.GEM_PLATTER) {
				return SurfaceContentRegistry.describe(incoming).getShelfLayout() == ShelfLayout.GEM_PLATTER;
			}

			return ItemStack.areItemsEqual(first, incoming) && ItemStack.areItemStackTagsEqual(first, incoming);
		}

		/**
		 * Transfers the last stored item into the player's inventory if space exists. Call on the server.
		 * @param player recipient
		 * @return whether one item was transferred
		 */
		public boolean takeShelfItem(EntityPlayer player) {
			return this.takeShelfItem(player, this.media.size() - 1);
		}

		/**
		 * Transfers a selected stored item into a matching inventory stack or empty slot. Leaves it on the shelf if no space exists.
		 * @param player recipient
		 * @param index zero-based item index
		 * @return whether one item was transferred
		 */
		public boolean takeShelfItem(EntityPlayer player, int index) {
			ItemStack stack = this.getMediaItem(index);
			if (stack == null) {
				return false;
			}

			InventoryPlayer inventory = player.inventory;
			if (stack.isStackable()) {
				for (ItemStack existing : inventory.mainInventory) {
					if (existing != null && existing.isStackable() && ItemStack.areItemsEqual(existing, stack)
							&& ItemStack.areItemStackTagsEqual(existing, stack)
							&& existing.getCount() < Math.min(existing.getMaxStackSize(), inventory.getInventoryStackLimit())) {
						existing.grow(1);
						this.removeMedia(index);
						inventory.markDirty();
						this.markSurfaceSettingChanged();
						return true;
					}
				}
			}

			int slot = inventory.getFirstEmptyStack();
			if (slot < 0) {
				return false;
			}
			inventory.setInventorySlotContents(slot, this.removeMedia(index));
			inventory.markDirty();
			this.markSurfaceSettingChanged();
			return true;
		}

		/**
		 * Removes the last arrangement item; callers handle return and owner synchronization.
		 * @return removed item, or null when empty
		 */
		public ItemStack removeLastMedia() {
			return this.removeMedia(this.media.size() - 1);
		}

		/**
		 * Removes a selected arrangement item and advances its revision.
		 * @param index zero-based item index
		 * @return removed exact stack, or null for an invalid index
		 */
		public ItemStack removeMedia(int index) {
			if (index < 0 || index >= this.media.size()) {
				return null;
			}

			this.mediaRevision++;
			return this.media.remove(index);
		}

		private void readItems(NBTTagCompound compound) {
			this.setting.readFromNBT(compound);
			this.label.readFromNBT(compound);

			this.media.clear();
			this.mediaRevision++;
			NBTTagList items = compound.getTagList("MediaItems", 10);
			for (int index = 0; index < items.tagCount(); index++) {
				this.addMedia(new ItemStack(items.getCompoundTagAt(index)), true);
			}

			this.migrateSurfaceMedia();
		}

		private void migrateSurfaceMedia() {
			ItemStack first = this.setting.getCompatibilityItem();
			if (!this.media.isEmpty() || first == null || this.setting.getItemCount() > shelfCapacity(first)) {
				return;
			}

			// Migrate complete rows and keep mixed surface settings intact.
			List<ItemStack> items = new ArrayList<>();
			for (Slot slot : Slot.values()) {
				ItemStack item = this.setting.getItem(slot);
				if (item != null) {
					if (!matchesDisplay(first, item)) {
						return;
					}
					items.add(item);
				}
			}

			this.setting.clear();
			for (ItemStack item : items) {
				this.addMedia(item);
			}
		}

		private NBTTagCompound writeItems() {
			NBTTagCompound compound = new NBTTagCompound();
			this.setting.writeToNBT(compound);
			this.label.writeToNBT(compound);

			if (!this.media.isEmpty()) {
				NBTTagList items = new NBTTagList();
				for (ItemStack stack : this.media) {
					items.appendTag(stack.writeToNBT(new NBTTagCompound()));
				}
				compound.setTag("MediaItems", items);
			}

			return compound;
		}

		@Override
		public double getSurfaceHeight() {
			IBlockState state = getShelvingState();
			if (this.index == 0 && state != null && state.getBlock() instanceof ShelvingUnitBlock) {
				return ((ShelvingUnitBlock)state.getBlock()).getBottomShelfHeight(state, world, pos);
			}
			return this.getDefinition().getSurfaceHeight();
		}

		@Override
		public double getSurfaceOffsetX() {
			return getFacing().getXOffset() * getWallOffset();
		}

		@Override
		public double getSurfaceOffsetZ() {
			return getFacing().getZOffset() * getWallOffset();
		}

		@Override
		public EnumFacing.Axis getSurfaceAxis() {
			return getFacing().getAxis() == EnumFacing.Axis.X ? EnumFacing.Axis.Z : EnumFacing.Axis.X;
		}

		/**
		 * Computes a bottle's horizontal displacement from the shelf's center in world-facing axes.
		 * @param index zero-based bottle index
		 * @return offset in block units with zero vertical component
		 */
		public Vec3d getBottleOffset(int index) {
			EnumFacing facing = getFacing();
			EnumFacing left = facing.rotateY();
			double lateral = this.getDisplayDefinition().bottleAcross(index);
			double depth = this.getDisplayDefinition().bottleDepth(index);
			return new Vec3d(lateral * left.getXOffset() + depth * facing.getXOffset(), 0,
				lateral * left.getZOffset() + depth * facing.getZOffset());
		}

		/**
		 * Fits a bottle descriptor within the configured bottle width and height.
		 * @param bottle displayed bottle
		 * @return scale multiplier
		 */
		public double getBottleScale(ItemStack bottle) {
			AxisAlignedBB bounds = SurfaceContentRegistry.describe(bottle).getBounds(EnumFacing.NORTH);
			double halfFootprint = Math.max(Math.max(-bounds.minX, bounds.maxX), Math.max(-bounds.minZ, bounds.maxZ));
			return Math.min(this.getDisplayDefinition().getBottleScale(), Math.min(this.getDisplayDefinition().getBottleWidth() / 2 / halfFootprint, this.getDisplayDefinition().getBottleHeight() / bounds.maxY));
		}

		/**
		 * Builds a displayed bottle's hit box using the same offset and scale as rendering.
		 * @param index zero-based bottle index
		 * @return block-local bounds, or null without an item
		 */
		public AxisAlignedBB getBottleBounds(int index) {
			ItemStack bottle = this.getMediaItem(index);
			if (bottle == null) {
				return null;
			}

			AxisAlignedBB bounds = SurfaceContentRegistry.describe(bottle).getBounds(getFacing());
			Vec3d offset = this.getBottleOffset(index);
			double scale = this.getBottleScale(bottle);
			return new AxisAlignedBB(bounds.minX * scale, bounds.minY * scale, bounds.minZ * scale,
				bounds.maxX * scale, bounds.maxY * scale, bounds.maxZ * scale)
				.offset(0.5D + this.getSurfaceOffsetX() + offset.x, this.getSurfaceHeight(),
					0.5D + this.getSurfaceOffsetZ() + offset.z);
		}

		/**
		 * Fits loose surface items within this level's available width, depth and height.
		 * @return display scale multiplier
		 */
		public double getScale() {
			AxisAlignedBB bounds = this.setting.getCombinedBounds();

			if (bounds == null) {
				return this.getDisplayDefinition().getItemScale();
			}

			double acrossX = Math.max(0.5D - bounds.minX, bounds.maxX - 0.5D);
			double acrossZ = Math.max(0.5D - bounds.minZ, bounds.maxZ - 0.5D);
			boolean alongX = this.getSurfaceAxis() == EnumFacing.Axis.X;
			double halfDepth = alongX ? acrossZ : acrossX;
			double halfWidth = alongX ? acrossX : acrossZ;
			boolean fittedModel = this.setting.getItemCount() == 1
				&& SurfaceContentRegistry.describe(this.setting.getCompatibilityItem()).hasFittedShelfModel();
			return Math.min(fittedModel ? 1.0D : this.getDisplayDefinition().getItemScale(), Math.min(this.getDisplayDefinition().getHeight() / bounds.maxY,
				Math.min(this.getDisplayDefinition().getDepth() / 2 / halfDepth, this.getDisplayDefinition().getWidth() / 2 / halfWidth)));
		}

		@Override
		public void markSurfaceSettingChanged() {
			if (world != null && !world.isRemote) {
				this.migrateSurfaceMedia();
				ShelfMapSync.INSTANCE.update(ShelvingUnitTile.this);
			}
			markDirty();

			if (world != null && !world.isRemote) {
				IBlockState state = world.getBlockState(pos);
				world.notifyBlockUpdate(pos, state, state, 2);
				world.checkLight(pos);
			}
		}

		private int getLight() {
			int light = 0;

			for (SurfaceSetting.Slot slot : SurfaceSetting.Slot.values()) {
				light = Math.max(light, SurfaceLights.getLight(this.setting.getItem(slot)));
			}

			for (ItemStack stack : this.media) {
				light = Math.max(light, SurfaceLights.getLight(stack));
			}

			return light;
		}
	}
}
