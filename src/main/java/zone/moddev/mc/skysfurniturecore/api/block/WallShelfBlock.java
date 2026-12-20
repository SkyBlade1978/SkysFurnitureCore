package zone.moddev.mc.skysfurniturecore.api.block;

import java.util.List;
import java.util.Random;

import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;
import zone.moddev.mc.skysfurniturecore.api.storage.WallShelfTile;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceAttachments;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceAttachmentDefinition;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceAttachmentStates;
import zone.moddev.mc.skysfurniturecore.client.particle.SurfaceDisplayEffects;
import zone.moddev.mc.skysfurniturecore.client.particle.SurfaceEffectRegistry.Location;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceContentRegistry;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceDisplayBlocker;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceItemHit;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfacePlacementPolicy;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting;
import zone.moddev.mc.skysfurniturecore.api.surface.WallShelfDefinition;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;

import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Joining wall shelf with corner shapes, loose displays and embedded media/attachments.
 */
public abstract class WallShelfBlock extends HorizontalFurnitureBlock {
	/**
	 * Defines boards, supports and embedded slot geometry.
	 * @return wall-shelf definition
	 */
	public abstract WallShelfDefinition getWallShelfDefinition();
	/**
	 * Derived straight/corner support shape for shelf geometry and models.
	 */
	public static final PropertyEnum<ShelfSupport> SUPPORT = PropertyEnum.create("support", ShelfSupport.class);
	/**
	 * Supplies content-owned attachment state values; the default has no attachments.
	 * @return attachment-state schema
	 */
	protected SurfaceAttachmentStates<?> getAttachmentStates() {
		return SurfaceAttachmentStates.EMPTY;
	}
	/**
	 * Saved flag enabling shelf tile data when contents require it.
	 */
	public static final PropertyBool DATA = PropertyBool.create("data");

	private enum ShelfShape {
		STRAIGHT, INNER_LEFT, INNER_RIGHT, OUTER_LEFT, OUTER_RIGHT
	}

	/**
	 * Model and collision support category selected from neighboring wall shelves.
	 */
	public static enum ShelfSupport implements IStringSerializable {
		/**
		 * Straight shelf continuation without its own end support.
		 */
		STRAIGHT("straight"),

		/**
		 * Straight shelf with a support bracket.
		 */
		STRAIGHT_SUPPORT("straight_support"),

		/**
		 * Concave corner joining two wall runs.
		 */
		INNER_CORNER("inner_corner"),

		/**
		 * Convex corner joining two wall runs.
		 */
		OUTER_CORNER("outer_corner");

		private final String name;

		private ShelfSupport(String name) {
			this.name = name;
		}

		@Override
		public String getName() {
			return this.name;
		}

		@Override
		public String toString() {
			return this.name;
		}
	}

	/**
	 * Saved embedded-content categories; capacities here are defaults and may be overridden by shelving display definitions.
	 */
	public static enum ShelfContentKind implements IStringSerializable {
		/**
		 * No embedded category; loose surface displays may use the level.
		 */
		NONE("none", 0),

		/**
		 * One registered embedded attachment.
		 */
		ATTACHMENT("attachment", 1),

		/**
		 * Flower pot and its optional plant, stored as two entries.
		 */
		FLOWER_POT("flower_pot", 2),

		/**
		 * Row of books retaining each book's NBT.
		 */
		BOOKS("books", 5),

		/**
		 * Row of independently selectable music discs.
		 */
		RECORDS("records", 6),

		/**
		 * Individually stored bottles rendered through their surface descriptors.
		 */
		BOTTLES("bottles",
			3),

		/**
		 * Saved category for a low-capacity large-vessel arrangement.
		 */
		DRINKWARE_LARGE("drinkware_large", 4),

		/**
		 * Saved category for a medium-vessel arrangement.
		 */
		DRINKWARE_MEDIUM("drinkware_medium", 6),

		/**
		 * Saved category for a high-capacity small-vessel arrangement.
		 */
		DRINKWARE_SMALL("drinkware_small", 9);

		private final String name;
		private final int capacity;

		private ShelfContentKind(String name, int capacity) {
			this.name = name;
			this.capacity = capacity;

		}

		@Override
		public String getName() {
			return this.name;
		}

		/**
		 * Gets this built-in category's default embedded capacity.
		 * @return maximum item count
		 */
		public int getCapacity() {
			return this.capacity;
		}

		/**
		 * Recognizes vanilla book types and ItemRecord implementations.
		 * @param stack candidate media
		 * @return BOOKS, RECORDS or NONE
		 */
		public static ShelfContentKind forMedia(ItemStack stack) {
			if (stack == null || stack.getCount() <= 0) {
				return NONE;
			}

			Item item = stack.getItem();
			if (item == Items.BOOK || item == Items.WRITABLE_BOOK || item == Items.WRITTEN_BOOK || item == Items.ENCHANTED_BOOK) {
				return BOOKS;
			}

			return item instanceof ItemRecord ? RECORDS : NONE;
		}

		/**
		 * Resolves a saved category name without throwing for unknown values.
		 * @param name saved category name
		 * @return matching kind, or NONE
		 */
		public static ShelfContentKind byName(String name) {
			for (ShelfContentKind kind : values()) {
				if (kind.name.equals(name)) {
					return kind;
				}
			}

			return NONE;
		}

		@Override
		public String toString() {
			return this.name;
		}
	}

	private static class ShelfRenderState {
		private final EnumFacing facing;
		private final ShelfSupport support;

		ShelfRenderState(EnumFacing facing, ShelfSupport support) {
			this.facing = facing;
			this.support = support;
		}

		// Keep the old bridge shape for Eclipse sessions that still have a stale nested class loaded.
		@SuppressWarnings("unused")
		ShelfRenderState(EnumFacing facing, ShelfSupport support, ShelfRenderState ignored) {
			this(facing, support);
		}
	}

	/**
	 * Creates an empty straight wall shelf with a support bracket.
	 * @param materialIn Minecraft block material
	 * @param name legacy naming argument; registration assigns names separately
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 */
	public WallShelfBlock(Material materialIn, String name, float resistance, float hardness) {
		super(materialIn);
		SurfacePlacementPolicy.register(this);
		this.blockResistance = resistance;
		this.blockHardness = hardness;
		this.setSoundType(SoundType.WOOD);
		this.setHarvestLevel("axe", 0);

		this.setLightOpacity(0);
		this.setDefaultState(
				this.getAttachmentStates().apply(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(SUPPORT, ShelfSupport.STRAIGHT_SUPPORT)

						.withProperty(DATA, Boolean.valueOf(false)), SurfaceAttachmentStates.NONE));
	}

	@Override
	public boolean canPlaceBlockAt(World worldIn, BlockPos pos) {
		for (EnumFacing facing : FACING.getAllowedValues()) {
			if (this.canShelfStay(worldIn, pos, facing)) {
				return super.canPlaceBlockAt(worldIn, pos);
			}
		}

		return false;
	}

	@Override
	public boolean canPlaceBlockOnSide(World worldIn, BlockPos pos, EnumFacing side) {
		return side.getAxis().isHorizontal() && this.canShelfStay(worldIn, pos, side) && super.canPlaceBlockOnSide(worldIn, pos, side);
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		EnumFacing facing = side.getAxis().isHorizontal() ? side : EnumFacing.NORTH;

		if (!this.canShelfStay(world, pos, facing)) {
			for (EnumFacing candidate : FACING.getAllowedValues()) {
				if (this.canAttachTo(world, pos, candidate)) {
					facing = candidate;
					break;
				}
			}
		}

		return this.getDefaultState().withProperty(FACING, facing).withProperty(DATA, Boolean.valueOf(false))

				.withProperty(SUPPORT, this.getRenderState(world, pos, facing).support);
	}

	@Override
	public IBlockState getActualState(IBlockState state, IBlockAccess worldIn, BlockPos pos) {
		ShelfRenderState renderState = this.getRenderState(worldIn, pos, state.getValue(FACING));
		return this.getAttachmentStates().apply(state.withProperty(FACING, renderState.facing).withProperty(SUPPORT, renderState.support), this.getShelfContents(worldIn, pos));
	}

	@Override
	public void onBlockAdded(World worldIn, BlockPos pos, IBlockState state) {
		super.onBlockAdded(worldIn, pos, state);
		this.notifyShelfAndNeighbors(worldIn, pos);
	}

	@Override
	public void neighborChanged(IBlockState state, World worldIn, BlockPos pos, Block blockIn, BlockPos fromPos) {
		if (!this.canShelfStay(worldIn, pos, state.getValue(FACING))) {
			if (!worldIn.isRemote) {
				this.dropBlockAsItem(worldIn, pos, state, 0);
			}

			worldIn.setBlockState(pos, Blocks.AIR.getDefaultState(), 3);
			return;
		}

		this.refreshDisplayBlocker(worldIn, pos);
		this.notifyShelfAndNeighbors(worldIn, pos);
	}

	@Override
	public void breakBlock(World worldIn, BlockPos pos, IBlockState state) {
		if (!worldIn.isRemote) {
			TileEntity tileEntity = worldIn.getTileEntity(pos);

			if (tileEntity instanceof WallShelfTile) {
				WallShelfTile shelf = (WallShelfTile) tileEntity;
				shelf.dropDisplayedItem(worldIn, pos);
				shelf.dropEmbeddedItems(worldIn, pos);
			}

			SurfaceDisplayBlocker.release(worldIn, pos);
		}

		super.breakBlock(worldIn, pos, state);
		this.notifyShelfNeighbors(worldIn, pos);
	}

	@Override
	public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, EnumFacing side, float hitX,
			float hitY, float hitZ) {
		ItemStack heldItem = playerIn.getHeldItem(hand);
		if (this.isWallShelfItem(heldItem)) {
			if (this.tryPlaceShelfFromShelfClick(worldIn, pos, state, playerIn, hand, heldItem, side, hitX, hitY, hitZ)) {
				return true;
			}

			return false;
		}

		if (playerIn.isSneaking()) {
			return false;
		}

		ShelfContentKind heldContent = this.getEmbeddedContentKindForItem(heldItem);
		WallShelfTile shelf = this.getShelfEntity(worldIn, pos);

		if (shelf != null && shelf.getEmbeddedKind() == ShelfContentKind.FLOWER_POT) {
			if (this.canHandleFlowerPotClick(shelf, heldItem)) {
				if (worldIn.isRemote) {
					return true;
				}

				this.handleFlowerPotClick(worldIn, pos, shelf, playerIn, hand, heldItem);
			}

			return true;
		}

		if (heldContent != ShelfContentKind.NONE && !(shelf != null && shelf.hasDisplayedItem() && this.isVesselClusterKind(heldContent))) {
			if (worldIn.isRemote) {
				return true;
			}

			if (shelf != null && shelf.getEmbeddedKind() == heldContent && this.isVesselClusterKind(heldContent)
					&& shelf.getEmbeddedCount() >= this.getEmbeddedCapacityForPosition(worldIn, pos, heldContent)) {
				this.removeAllEmbeddedItemsFromShelf(worldIn, pos, shelf, playerIn);
				return true;
			}

			if (shelf != null && shelf.hasEmbeddedContent() && !this.canAddEmbeddedContentAt(worldIn, pos, shelf, heldContent)
					&& this.isSameShelfStack(shelf.getLastEmbeddedItem(), heldItem)) {
				this.removeLastEmbeddedItemFromShelf(worldIn, pos, shelf, playerIn);
				return true;
			}

			if (shelf != null && this.canAddEmbeddedContentAt(worldIn, pos, shelf, heldContent) && shelf.addEmbeddedContent(heldContent, heldItem)) {
				if (!playerIn.capabilities.isCreativeMode) {
			heldItem.shrink(1);
				}
			}

			return true;
		}

		if (shelf != null && shelf.hasEmbeddedContent()) {
			if (!worldIn.isRemote && (heldItem.isEmpty())) {
				this.removeLastEmbeddedItemFromShelf(worldIn, pos, shelf, playerIn);
			}
			return true;
		}
		if (shelf == null || this.isDisplayExcluded(heldItem))
			return false;
		boolean handled = SurfaceDisplayBlocker.interact(worldIn, pos, shelf, playerIn, hand, heldItem, hitX, hitZ);
		this.releaseEmptyDisplay(worldIn, pos);
		return handled;
	}

	private boolean isSameShelfStack(ItemStack storedItem, ItemStack heldItem) {
		return storedItem != null && !heldItem.isEmpty() && storedItem.isItemEqual(heldItem) && ItemStack.areItemStackTagsEqual(storedItem, heldItem);
	}

	private void removeLastEmbeddedItemFromShelf(World worldIn, BlockPos pos, WallShelfTile shelf, EntityPlayer playerIn) {
		ItemStack embeddedItem = shelf.removeLastEmbeddedItem();

		if (embeddedItem != null) {
			this.returnShelfItem(worldIn, pos, playerIn, embeddedItem);
		}

		this.releaseEmptyDisplay(worldIn, pos);
	}

	private void removeAllEmbeddedItemsFromShelf(World worldIn, BlockPos pos, WallShelfTile shelf, EntityPlayer playerIn) {
		for (ItemStack embeddedItem : shelf.removeAllEmbeddedItems()) {
			this.returnShelfItem(worldIn, pos, playerIn, embeddedItem);
		}

		this.releaseEmptyDisplay(worldIn, pos);
	}

	private boolean canHandleFlowerPotClick(WallShelfTile shelf, ItemStack heldItem) {
		ItemStack lastItem = shelf.getLastEmbeddedItem();

		if (lastItem != null && !this.isSameShelfStack(lastItem, shelf.getFirstEmbeddedItem())) {
			return heldItem.isEmpty() || this.isSameShelfStack(lastItem, heldItem);
		}

		return heldItem.isEmpty() || this.isSameShelfStack(lastItem, heldItem) || this.isFlowerPotPlantItem(heldItem);
	}

	private void handleFlowerPotClick(World worldIn, BlockPos pos, WallShelfTile shelf, EntityPlayer playerIn, EnumHand hand, ItemStack heldItem) {
		ItemStack lastItem = shelf.getLastEmbeddedItem();

		if (lastItem != null && !this.isSameShelfStack(lastItem, shelf.getFirstEmbeddedItem())) {
			this.removeLastEmbeddedItemFromShelf(worldIn, pos, shelf, playerIn);
			return;
		}

		if (this.isFlowerPotPlantItem(heldItem) && shelf.addEmbeddedContent(ShelfContentKind.FLOWER_POT, heldItem)) {
			if (!playerIn.capabilities.isCreativeMode) {
				heldItem.shrink(1);

				if (heldItem.getCount() <= 0) {
					playerIn.setHeldItem(hand, ItemStack.EMPTY);
				}
			}

			return;
		}

		this.removeLastEmbeddedItemFromShelf(worldIn, pos, shelf, playerIn);
	}

	private void returnShelfItem(World worldIn, BlockPos pos, EntityPlayer playerIn, ItemStack itemStack) {
		if (!playerIn.inventory.addItemStackToInventory(itemStack)) {
			EntityItem entityItem = new EntityItem(worldIn, pos.getX() + 0.5D, pos.getY() + 0.9D, pos.getZ() + 0.5D, itemStack);
			worldIn.spawnEntity(entityItem);
		}
	}

	private boolean isDisplayExcluded(ItemStack heldItem) {
		return SurfaceDisplayBlocker.placesAsBlock(heldItem);
	}

	/**
	 * Attempts one automation-fed embedded or loose display item without shrinking the source stack.
	 * @param world containing world
	 * @param pos shelf position
	 * @param shelf target tile
	 * @param stack offered stack
	 * @param simulate whether to leave storage unchanged
	 * @return whether one item is accepted
	 */
	public boolean feedDisplay(World world, BlockPos pos, WallShelfTile shelf, ItemStack stack, boolean simulate) {
		if (shelf.getEmbeddedKind() == ShelfContentKind.FLOWER_POT) {
			return this.isFlowerPotPlantItem(stack) && shelf.canAddEmbeddedContent(ShelfContentKind.FLOWER_POT)
					&& (simulate || shelf.addEmbeddedContent(ShelfContentKind.FLOWER_POT, stack));
		}

		ShelfContentKind kind = this.getEmbeddedContentKindForItem(stack);
		if (kind != ShelfContentKind.NONE && !(shelf.hasDisplayedItem() && this.isVesselClusterKind(kind))) {
			return this.canAddEmbeddedContentAt(world, pos, shelf, kind) && (simulate || shelf.addEmbeddedContent(kind, stack));
		}

		if (shelf.hasEmbeddedContent() || stack.getItem() == Items.SIGN || this.isDisplayExcluded(stack) || !SurfaceDisplayBlocker.hasRoom(world, pos)) {
			return false;
		}

		SurfaceSetting setting = shelf.getSurfaceSetting();
		EnumFacing facing = world.getBlockState(pos).getActualState(world, pos).getValue(FACING);
		EnumFacing.Axis axis = shelf.getSurfaceAxis();
		if (!setting.canInsert(stack, facing, 0.5F, 0.5F, axis)) {
			return false;
		}
		if (simulate) {
			return true;
		}
		if (!this.reserveDisplaySpace(world, pos, stack)) {
			return false;
		}

		setting.insert(stack, facing, 0.5F, 0.5F, axis);
		shelf.markSurfaceSettingChanged();
		return true;
	}

	private boolean reserveDisplaySpace(World worldIn, BlockPos pos, ItemStack heldItem) {
		return this.requiresClearBlockAbove(heldItem) ? SurfaceDisplayBlocker.reserve(worldIn, pos) : SurfaceDisplayBlocker.reserveForShelf(worldIn, pos);
	}

	private boolean requiresClearBlockAbove(ItemStack heldItem) {
		return false;
	}

	private ShelfContentKind getEmbeddedContentKindForItem(ItemStack heldItem) {
		if (heldItem.isEmpty()) {
			return ShelfContentKind.NONE;
		}

		SurfaceContentRegistry.Descriptor descriptor = SurfaceContentRegistry.describe(heldItem);
		if (descriptor.getCategory() == SurfaceSetting.Category.DRINKWARE) {
			return descriptor.getWidth() >= 0.3D
					? ShelfContentKind.DRINKWARE_LARGE
					: descriptor.getWidth() >= 0.22D ? ShelfContentKind.DRINKWARE_MEDIUM : ShelfContentKind.DRINKWARE_SMALL;
		}
		if (descriptor.getCategory() == SurfaceSetting.Category.BOTTLE || heldItem.getItem() == Items.GLASS_BOTTLE || heldItem.getItem() == Items.POTIONITEM
				|| heldItem.getItem() == Items.SPLASH_POTION || heldItem.getItem() == Items.LINGERING_POTION) {
			return ShelfContentKind.BOTTLES;
		}

		SurfaceAttachmentDefinition attachment = SurfaceAttachments.find(this, heldItem);
		if (attachment != null && attachment.allowsEmbedding() && this.getAttachmentStates().contains(attachment.getStateName())) {
			return ShelfContentKind.ATTACHMENT;
		}

		if (this.isFlowerPotItem(heldItem)) {
			return ShelfContentKind.FLOWER_POT;
		}
		return ShelfContentKind.forMedia(heldItem);
	}

	private boolean isVesselClusterKind(ShelfContentKind kind) {
		return kind == ShelfContentKind.BOTTLES || kind == ShelfContentKind.DRINKWARE_LARGE || kind == ShelfContentKind.DRINKWARE_MEDIUM
				|| kind == ShelfContentKind.DRINKWARE_SMALL;
	}

	private boolean isFlowerPotPlantItem(ItemStack heldItem) {
		Block heldBlock = this.getHeldItemBlock(heldItem);
		return heldBlock == Blocks.RED_FLOWER || heldBlock == Blocks.YELLOW_FLOWER || heldBlock == Blocks.SAPLING || heldBlock == Blocks.BROWN_MUSHROOM
				|| heldBlock == Blocks.RED_MUSHROOM || heldBlock == Blocks.DEADBUSH || heldBlock == Blocks.CACTUS;
	}

	private boolean isFlowerPotItem(ItemStack heldItem) {
		return heldItem != null && heldItem.getItem() == Items.FLOWER_POT;
	}

	private Block getHeldItemBlock(ItemStack heldItem) {
		return heldItem != null && heldItem.getItem() instanceof ItemBlock ? ((ItemBlock) heldItem.getItem()).getBlock() : null;
	}

	private boolean hasRegistryPath(Block block, String path) {
		return block != null && block.getRegistryName() != null && path.equals(block.getRegistryName().getPath());
	}

	private boolean isItemFromBlock(ItemStack heldItem, Block block) {
		return heldItem != null && block != null && heldItem.getItem() == Item.getItemFromBlock(block);
	}

	private boolean isWallShelfItem(ItemStack heldItem) {
		return !heldItem.isEmpty() && heldItem.getItem() instanceof ItemBlock && ((ItemBlock) heldItem.getItem()).getBlock() instanceof WallShelfBlock;
	}

	/**
	 * Places a held shelf beside the clicked shelf, trying the other lateral side when appropriate. Requires a valid shelf ItemBlock.
	 * @param worldIn containing world
	 * @param pos clicked shelf position
	 * @param state clicked shelf state
	 * @param playerIn placing player
	 * @param hand active hand
	 * @param heldItem held shelf block item
	 * @param side clicked world side
	 * @param hitX local hit X
	 * @param hitY local hit Y
	 * @param hitZ local hit Z
	 * @return whether placement succeeded
	 */
	public boolean tryPlaceShelfFromShelfClick(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, ItemStack heldItem, EnumFacing side,
			float hitX, float hitY, float hitZ) {
		EnumFacing currentFacing = state.getValue(FACING);
		EnumFacing placementSide = this.getShelfPlacementSide(currentFacing, side, hitX, hitZ);

		if (!placementSide.getAxis().isHorizontal()) {
			return false;
		}

		Block shelfBlock = ((ItemBlock) heldItem.getItem()).getBlock();

		if (this.tryPlaceShelfFromShelfClickSide(worldIn, pos, currentFacing, playerIn, hand, heldItem, placementSide, hitX, hitY, hitZ, shelfBlock)) {
			return true;
		}

		if (!this.isShelfLateralSide(currentFacing, side)) {
			EnumFacing otherSide = placementSide == this.rotateClockwise(currentFacing) ? this.rotateCounterClockwise(currentFacing) : this.rotateClockwise(currentFacing);

			if (this.tryPlaceShelfFromShelfClickSide(worldIn, pos, currentFacing, playerIn, hand, heldItem, otherSide, hitX, hitY, hitZ, shelfBlock)) {
				return true;
			}
		}

		return false;
	}

	private boolean tryPlaceShelfFromShelfClickSide(World worldIn, BlockPos pos, EnumFacing currentFacing, EntityPlayer playerIn, EnumHand hand, ItemStack heldItem,
			EnumFacing placementSide, float hitX, float hitY, float hitZ, Block shelfBlock) {
		if (this.tryPlaceShelf(worldIn, pos.offset(placementSide), currentFacing, shelfBlock, playerIn, hand, heldItem, hitX, hitY, hitZ)) {
			return true;
		}

		EnumFacing outerCornerFacing = this.getOuterCornerPlacementFacing(currentFacing, placementSide);

		if (this.tryPlaceShelf(worldIn, pos.offset(placementSide), outerCornerFacing, shelfBlock, playerIn, hand, heldItem, hitX, hitY, hitZ)) {
			return true;
		}

		if (this.tryPlaceShelf(worldIn, pos.offset(placementSide).offset(currentFacing.getOpposite()), placementSide, shelfBlock, playerIn, hand, heldItem, hitX, hitY, hitZ)) {
			return true;
		}

		return this.tryPlaceShelf(worldIn, pos.offset(placementSide).offset(currentFacing), placementSide.getOpposite(), shelfBlock, playerIn, hand, heldItem, hitX, hitY, hitZ);
	}

	private EnumFacing getShelfPlacementSide(EnumFacing shelfFacing, EnumFacing clickedSide, float hitX, float hitZ) {
		if (this.isShelfLateralSide(shelfFacing, clickedSide)) {
			return clickedSide;
		}

		EnumFacing right = this.rotateClockwise(shelfFacing);
		double lateralOffset = (hitX - 0.5F) * right.getXOffset() + (hitZ - 0.5F) * right.getZOffset();

		if (lateralOffset >= 0.0D) {
			return right;
		}

		return this.rotateCounterClockwise(shelfFacing);
	}

	private boolean isShelfLateralSide(EnumFacing shelfFacing, EnumFacing clickedSide) {
		return clickedSide == this.rotateClockwise(shelfFacing) || clickedSide == this.rotateCounterClockwise(shelfFacing);
	}

	private EnumFacing getOuterCornerPlacementFacing(EnumFacing shelfFacing, EnumFacing placementSide) {
		if (placementSide == this.rotateCounterClockwise(shelfFacing)) {
			return this.rotateClockwise(shelfFacing);
		}

		if (placementSide == this.rotateClockwise(shelfFacing)) {
			return shelfFacing.getOpposite();
		}

		return placementSide.getOpposite();
	}

	private boolean tryPlaceShelf(World worldIn, BlockPos placePos, EnumFacing shelfFacing, Block shelfBlock, EntityPlayer playerIn, EnumHand hand, ItemStack heldItem, float hitX,
			float hitY, float hitZ) {
		if (!(shelfBlock instanceof WallShelfBlock) || placePos.getY() < 0 || placePos.getY() >= worldIn.getHeight() || !worldIn.getWorldBorder().contains(placePos)
				|| !worldIn.isBlockModifiable(playerIn, placePos) || !worldIn.getBlockState(placePos).getBlock().isReplaceable(worldIn, placePos)
				|| !((WallShelfBlock) shelfBlock).canShelfStay(worldIn, placePos, shelfFacing) || !playerIn.canPlayerEdit(placePos, shelfFacing, heldItem)) {
			return false;
		}

		if (worldIn.isRemote) {
			return true;
		}

		IBlockState placedState = shelfBlock.getStateForPlacement(worldIn, placePos, shelfFacing, hitX, hitY, hitZ, heldItem.getMetadata(), playerIn, hand);

		if (placedState == null || !worldIn.setBlockState(placePos, placedState, 3)) {
			return false;
		}

		IBlockState actualState = worldIn.getBlockState(placePos);

		if (actualState.getBlock() == shelfBlock) {
			ItemBlock.setTileEntityNBT(worldIn, playerIn, placePos, heldItem);
			shelfBlock.onBlockPlacedBy(worldIn, placePos, actualState, playerIn, heldItem);
		}

		SoundType soundType = shelfBlock.getSoundType(actualState, worldIn, placePos, playerIn);
		worldIn.playSound(playerIn, placePos, soundType.getPlaceSound(), SoundCategory.BLOCKS, (soundType.getVolume() + 1.0F) / 2.0F, soundType.getPitch() * 0.8F);

		if (!playerIn.capabilities.isCreativeMode) {
			heldItem.shrink(1);

			if (heldItem.getCount() <= 0) {
				playerIn.setHeldItem(hand, ItemStack.EMPTY);
			}
		}

		return true;
	}

	@Override
	public boolean hasTileEntity(IBlockState state) {
		return true;
	}

	@Override
	public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
		return SurfaceItemHit.trace(world, pos, start, end, super.collisionRayTrace(state, world, pos, start, end));
	}

	@Override
	public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean willHarvest) {
		return SurfaceItemHit.removeIfHit(world, pos, player) || super.removedByPlayer(state, world, pos, player, willHarvest);
	}

	@Override
	public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, TileEntity tile, ItemStack tool) {
		if (world.getBlockState(pos).getBlock() != this)
			super.harvestBlock(world, player, pos, state, tile, tool);
	}

	@Override
	public abstract TileEntity createTileEntity(World world, IBlockState state);

	@Override
	public boolean isFullCube(IBlockState state) {
		return false;
	}

	@Override
	public boolean isOpaqueCube(IBlockState state) {
		return false;
	}

	@Override
	public float getAmbientOcclusionLightValue(IBlockState state) {
		return this.getAttachmentStates().isEmpty(state) ? super.getAmbientOcclusionLightValue(state) : 1.0F;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public BlockRenderLayer getRenderLayer() {
		return BlockRenderLayer.CUTOUT;
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
		return this.getBoardBox(state, source, pos);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public AxisAlignedBB getSelectedBoundingBox(IBlockState state, World worldIn, BlockPos pos) {
		return SurfaceItemHit.selected(worldIn, pos, this.getBoardBox(state, worldIn, pos).offset(pos));
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World worldIn, BlockPos pos, AxisAlignedBB entityBox, List<AxisAlignedBB> collidingBoxes, Entity entityIn, boolean isActualState) {
		ShelfRenderState renderState = this.getRenderState(worldIn, pos, state.getValue(FACING));
		super.addCollisionBoxToList(pos, entityBox, collidingBoxes, this.getBoardBox(renderState));
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		return this.getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3))

				.withProperty(DATA, Boolean.valueOf((meta & 4) != 0));
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		int meta = state.getValue(FACING).getHorizontalIndex();
		return state.getValue(DATA).booleanValue() ? meta | 4 : meta;
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, new IProperty[]{FACING, SUPPORT, this.getAttachmentStates().getProperty(), DATA});
	}

	@Override
	public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) {
		TileEntity tile = world.getTileEntity(pos);
		return tile instanceof WallShelfTile ? ((WallShelfTile) tile).getEmbeddedLightLevel() : 0;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random random) {
		TileEntity tile = world.getTileEntity(pos);
		if (tile instanceof WallShelfTile) {
			List<ItemStack> items = ((WallShelfTile) tile).getEmbeddedItems();
			if (!items.isEmpty()) {
				ShelfRenderState render = this.getRenderState(world, pos, state.getValue(FACING));
				SurfaceDisplayEffects.tickEmbedded(world, new Vec3d(pos).add(.5, 0, .5), items.get(0), -render.facing.getHorizontalAngle() + 180, Location.INSET_WALL_SHELF,
						random);
			}
		}
	}

	private boolean canAttachTo(IBlockAccess worldIn, BlockPos pos, EnumFacing facing) {
		BlockPos supportPos = pos.offset(facing.getOpposite());
		return worldIn.getBlockState(supportPos).isSideSolid(worldIn, supportPos, facing);
	}

	private boolean canShelfStay(IBlockAccess worldIn, BlockPos pos, EnumFacing facing) {
		return this.canAttachTo(worldIn, pos, facing) || this.isShelfSupportedOutsideCorner(worldIn, pos, facing);
	}

	private ShelfRenderState getRenderState(IBlockAccess worldIn, BlockPos pos, EnumFacing facing) {
		ShelfShape shape = this.getShelfShape(worldIn, pos, facing);

		switch (shape) {
			case OUTER_LEFT :
				return new ShelfRenderState(this.canAttachTo(worldIn, pos, facing) ? facing : facing.getOpposite(), ShelfSupport.OUTER_CORNER);
			case OUTER_RIGHT :
				return new ShelfRenderState(this.canAttachTo(worldIn, pos, facing) ? this.rotateClockwise(facing) : this.rotateCounterClockwise(facing), ShelfSupport.OUTER_CORNER);
			case INNER_LEFT :
				return new ShelfRenderState(facing, ShelfSupport.INNER_CORNER);
			case INNER_RIGHT :
				return new ShelfRenderState(this.rotateClockwise(facing), ShelfSupport.INNER_CORNER);
			default :
				return new ShelfRenderState(facing, this.hasStraightSupport(worldIn, pos, facing) ? ShelfSupport.STRAIGHT_SUPPORT : ShelfSupport.STRAIGHT);
		}
	}

	private ShelfShape getShelfShape(IBlockAccess worldIn, BlockPos pos, EnumFacing facing) {
		if (!this.canAttachTo(worldIn, pos, facing)) {
			return this.getShelfSupportedOutsideCornerShape(worldIn, pos, facing);
		}

		IBlockState frontState = worldIn.getBlockState(pos.offset(facing));

		if (this.isWallSupportedShelf(frontState, worldIn, pos.offset(facing))) {
			EnumFacing frontFacing = frontState.getValue(FACING);

			if (frontFacing.getAxis() != facing.getAxis() && this.isDifferentShelf(worldIn, pos, facing, frontFacing.getOpposite())) {
				if (this.canAttachTo(worldIn, pos, frontFacing)) {
					return frontFacing == this.rotateCounterClockwise(facing) ? ShelfShape.INNER_LEFT : ShelfShape.INNER_RIGHT;
				}
			}
		}

		IBlockState backState = worldIn.getBlockState(pos.offset(facing.getOpposite()));

		if (this.isWallSupportedShelf(backState, worldIn, pos.offset(facing.getOpposite()))) {
			EnumFacing backFacing = backState.getValue(FACING);

			if (backFacing.getAxis() != facing.getAxis() && this.isDifferentShelf(worldIn, pos, facing, backFacing)) {
				return backFacing == this.rotateCounterClockwise(facing) ? ShelfShape.INNER_LEFT : ShelfShape.INNER_RIGHT;
			}
		}

		return ShelfShape.STRAIGHT;
	}

	private boolean isShelfSupportedOutsideCorner(IBlockAccess worldIn, BlockPos pos, EnumFacing facing) {
		return this.getShelfSupportedOutsideCornerShape(worldIn, pos, facing) != ShelfShape.STRAIGHT;
	}

	private ShelfShape getShelfSupportedOutsideCornerShape(IBlockAccess worldIn, BlockPos pos, EnumFacing facing) {
		IBlockState frontState = worldIn.getBlockState(pos.offset(facing));

		if (this.isWallSupportedShelf(frontState, worldIn, pos.offset(facing))) {
			EnumFacing frontFacing = frontState.getValue(FACING);

			if (frontFacing.getAxis() != facing.getAxis() && !this.canAttachTo(worldIn, pos, frontFacing)
					&& this.isDifferentShelf(worldIn, pos, facing, frontFacing.getOpposite())) {
				return frontFacing == this.rotateCounterClockwise(facing) ? ShelfShape.OUTER_LEFT : ShelfShape.OUTER_RIGHT;
			}
		}

		return ShelfShape.STRAIGHT;
	}

	private boolean isWallSupportedShelf(IBlockState state, IBlockAccess worldIn, BlockPos pos) {
		return state.getBlock() == this && this.canAttachTo(worldIn, pos, state.getValue(FACING));
	}

	private boolean isWallSupportedShelfFacing(IBlockAccess worldIn, BlockPos pos, EnumFacing facing) {
		IBlockState state = worldIn.getBlockState(pos);
		return state.getBlock() == this && state.getValue(FACING) == facing && this.canAttachTo(worldIn, pos, facing);
	}

	private boolean isDifferentShelf(IBlockAccess worldIn, BlockPos pos, EnumFacing facing, EnumFacing offset) {
		return !this.isWallSupportedShelfFacing(worldIn, pos.offset(offset), facing);
	}

	private boolean hasStraightSupport(IBlockAccess worldIn, BlockPos pos, EnumFacing facing) {
		boolean hasLeft = this.isWallSupportedShelfFacing(worldIn, pos.offset(this.rotateCounterClockwise(facing)), facing);
		boolean hasRight = this.isWallSupportedShelfFacing(worldIn, pos.offset(this.rotateClockwise(facing)), facing);

		if (!hasLeft || !hasRight) {
			return true;
		}

		int runCoordinate = facing.getAxis() == EnumFacing.Axis.Z ? pos.getX() : pos.getZ();
		return Math.floorMod(runCoordinate, 3) == 0;
	}

	/**
	 * Computes the current straight or corner board box from neighboring support state.
	 * @param state current shelf state
	 * @param worldIn containing block access
	 * @param pos shelf position
	 * @return rotated block-local board box
	 */
	protected AxisAlignedBB getBoardBox(IBlockState state, IBlockAccess worldIn, BlockPos pos) {
		ShelfRenderState renderState = this.getRenderState(worldIn, pos, state.getValue(FACING));
		return this.getBoardBox(renderState);
	}

	/**
	 * Chooses and rotates the board geometry for an already resolved support shape.
	 * @param renderState connection-derived facing and support
	 * @return block-local board box
	 */
	protected AxisAlignedBB getBoardBox(ShelfRenderState renderState) {
		switch (renderState.support) {
			case INNER_CORNER :
				return this.rotateToFacing(this.getWallShelfDefinition().getInnerBoard(), renderState.facing);
			case OUTER_CORNER :
				return this.rotateToFacing(this.getWallShelfDefinition().getOuterBoard(), renderState.facing);
			default :
				return this.rotateToFacing(this.getWallShelfDefinition().getStraightBoard(), renderState.facing);
		}
	}

	private void notifyShelfAndNeighbors(World worldIn, BlockPos pos) {
		this.notifyShelf(worldIn, pos);
		this.notifyShelfNeighbors(worldIn, pos);
	}

	private void notifyShelfNeighbors(World worldIn, BlockPos pos) {
		for (EnumFacing direction : EnumFacing.Plane.HORIZONTAL) {
			this.notifyShelf(worldIn, pos.offset(direction));
			this.notifyShelf(worldIn, pos.offset(direction).offset(this.rotateClockwise(direction)));
			this.notifyShelf(worldIn, pos.offset(direction).offset(this.rotateCounterClockwise(direction)));
		}
	}

	private void notifyShelf(World worldIn, BlockPos pos) {
		if (worldIn.isRemote) {
			return;
		}

		IBlockState state = worldIn.getBlockState(pos);

		if (state.getBlock() == this) {
			worldIn.notifyBlockUpdate(pos, state, state, 3);
		}
	}

	/**
	 * Rotates canonical north-facing geometry around the block center.
	 * @param box canonical box in block units
	 * @param facing target facing
	 * @return rotated box
	 */
	protected AxisAlignedBB rotateToFacing(AxisAlignedBB box, EnumFacing facing) {
		switch (facing) {
			case EAST :
				return this.rotateClockwise(box);
			case SOUTH :
				return this.rotateHalfTurn(box);
			case WEST :
				return this.rotateCounterClockwise(box);
			default :
				return box;
		}
	}

	private AxisAlignedBB rotateClockwise(AxisAlignedBB box) {
		return new AxisAlignedBB(1.0D - box.maxZ, box.minY, box.minX, 1.0D - box.minZ, box.maxY, box.maxX);
	}

	private AxisAlignedBB rotateHalfTurn(AxisAlignedBB box) {
		return new AxisAlignedBB(1.0D - box.maxX, box.minY, 1.0D - box.maxZ, 1.0D - box.minX, box.maxY, 1.0D - box.minZ);
	}

	private AxisAlignedBB rotateCounterClockwise(AxisAlignedBB box) {
		return new AxisAlignedBB(box.minZ, box.minY, 1.0D - box.maxX, box.maxZ, box.maxY, 1.0D - box.minX);
	}

	private EnumFacing rotateClockwise(EnumFacing facing) {
		switch (facing) {
			case NORTH :
				return EnumFacing.EAST;
			case EAST :
				return EnumFacing.SOUTH;
			case SOUTH :
				return EnumFacing.WEST;
			case WEST :
				return EnumFacing.NORTH;
			default :
				return facing;
		}
	}

	private EnumFacing rotateCounterClockwise(EnumFacing facing) {
		switch (facing) {
			case NORTH :
				return EnumFacing.WEST;
			case WEST :
				return EnumFacing.SOUTH;
			case SOUTH :
				return EnumFacing.EAST;
			case EAST :
				return EnumFacing.NORTH;
			default :
				return facing;
		}
	}

	private WallShelfTile getShelfEntity(World worldIn, BlockPos pos) {
		if (worldIn.getBlockState(pos).getBlock() != this) {
			return null;
		}

		TileEntity tileEntity = worldIn.getTileEntity(pos);
		return tileEntity instanceof WallShelfTile ? (WallShelfTile) tileEntity : null;
	}

	/**
	 * Releases reserved display space when the server-side shelf has no stored content.
	 * @param worldIn containing world
	 * @param pos shelf position
	 */
	public void releaseEmptyDisplay(World worldIn, BlockPos pos) {
		if (worldIn.isRemote) {
			return;
		}

		TileEntity tileEntity = worldIn.getTileEntity(pos);

		if (!(tileEntity instanceof WallShelfTile)) {
			return;
		}

		WallShelfTile shelf = (WallShelfTile) tileEntity;

		if (shelf.hasStoredData()) {
			return;
		}

		SurfaceDisplayBlocker.release(worldIn, pos);
	}

	private void refreshDisplayBlocker(World worldIn, BlockPos pos) {
		if (worldIn.isRemote) {
			return;
		}

		WallShelfTile shelf = this.getShelfEntity(worldIn, pos);

		if (shelf != null && shelf.hasDisplayedItem()) {
			this.reserveDisplaySpace(worldIn, pos, shelf.getDisplayedItem());
		}
	}

	private String getShelfContents(IBlockAccess worldIn, BlockPos pos) {
		TileEntity tileEntity = worldIn.getTileEntity(pos);
		return tileEntity instanceof WallShelfTile ? ((WallShelfTile) tileEntity).getShelfContents() : SurfaceAttachmentStates.NONE;
	}

	private boolean canAddEmbeddedContentAt(IBlockAccess worldIn, BlockPos pos, WallShelfTile shelf, ShelfContentKind kind) {
		if (shelf == null) {
			return kind != null && kind != ShelfContentKind.NONE && this.getEmbeddedCapacityForPosition(worldIn, pos, kind) > 0;
		}

		return shelf.canAddEmbeddedContent(kind) && shelf.getEmbeddedCount() < this.getEmbeddedCapacityForPosition(worldIn, pos, kind);
	}

	private int getEmbeddedCapacityForPosition(IBlockAccess worldIn, BlockPos pos, ShelfContentKind kind) {
		if (kind != ShelfContentKind.BOOKS && kind != ShelfContentKind.BOTTLES && kind != ShelfContentKind.DRINKWARE_LARGE && kind != ShelfContentKind.DRINKWARE_MEDIUM
				&& kind != ShelfContentKind.DRINKWARE_SMALL) {
			return kind.getCapacity();
		}

		IBlockState state = worldIn.getBlockState(pos);

		if (state.getBlock() != this) {
			return kind.getCapacity();
		}

		ShelfRenderState renderState = this.getRenderState(worldIn, pos, state.getValue(FACING));

		if (renderState.support != ShelfSupport.INNER_CORNER && renderState.support != ShelfSupport.OUTER_CORNER) {
			return kind.getCapacity();
		}

		switch (kind) {
			case BOTTLES :
				return 3;
			case DRINKWARE_LARGE :
				return 3;
			case DRINKWARE_MEDIUM :
				return 4;
			case DRINKWARE_SMALL :
				return 6;
			case BOOKS :
				return Math.min(4, kind.getCapacity());
			default :
				return kind.getCapacity();
		}
	}
}
