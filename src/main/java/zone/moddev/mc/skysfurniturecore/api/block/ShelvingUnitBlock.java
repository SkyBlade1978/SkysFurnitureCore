package zone.moddev.mc.skysfurniturecore.api.block;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import zone.moddev.mc.skysfurniturecore.api.block.WallShelfBlock.ShelfContentKind;
import zone.moddev.mc.skysfurniturecore.api.storage.FurnitureLabel;
import zone.moddev.mc.skysfurniturecore.api.storage.ShelvingUnitTile;
import zone.moddev.mc.skysfurniturecore.api.storage.ShelvingUnitTile.ShelfLevel;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageGuiHandler;
import zone.moddev.mc.skysfurniturecore.api.surface.ShelfLayout;
import zone.moddev.mc.skysfurniturecore.api.surface.ShelvingDefinition;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceContentRegistry;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceDisplayBlocker;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceInteractionRegistry;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceItemHit;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting.Slot;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSettingInteraction;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSettingInteraction.Result;
import zone.moddev.mc.skysfurniturecore.client.particle.SurfaceDisplayEffects;
import zone.moddev.mc.skysfurniturecore.client.render.SurfaceDisplayRenderHelper;
import zone.moddev.mc.skysfurniturecore.SkysFurnitureCore;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Connectable multi-level shelving with media pickers, homogeneous arrangements, labels and shared surface displays.
 */
public abstract class ShelvingUnitBlock extends ConnectedRackBlock {

	private static final int BOTTLE_HIT_STRIDE = 64;
	private static final int ITEM_HIT = 100;
	private static final int MEDIA_HIT = 10000;
	private static final int BOTTLE_HIT = 20000;
	private static final int ARRANGEMENT_HIT = 30000;
	private static final int TRAY_SLOT = Arrays.stream(ShelfLayout.values()).mapToInt(ShelfLayout::getCapacity).max().getAsInt();
	private static final int ARRANGEMENT_HIT_STRIDE = TRAY_SLOT + 1;
	private static final int LABEL_HIT = 50000;
	/**
	 * Canonical narrow label geometry in block units, positioned per level before rotation.
	 */
	public static final AxisAlignedBB LABEL_BOARD = FurnitureLabel.BOARD;
	// Match the floor and four rims of the produce tray model.
	private static final AxisAlignedBB[] TRAY_PARTS = {
		new AxisAlignedBB(-0.40D, 0, -0.215D, 0.40D, 0.5D / 16, 0.215D),
		new AxisAlignedBB(-0.40D, 0.5D / 16, -0.215D, 0.40D, 0.075D, -0.19D),
		new AxisAlignedBB(-0.40D, 0.5D / 16, 0.19D, 0.40D, 0.075D, 0.215D),
		new AxisAlignedBB(-0.40D, 0.5D / 16, -0.19D, -0.375D, 0.075D, 0.19D),
		new AxisAlignedBB(0.375D, 0.5D / 16, -0.19D, 0.40D, 0.075D, 0.19D)
	};
	// Low, middle and high sections of the sloped gemstone platter leave the stones selectable.
	private static final AxisAlignedBB[] GEM_PLATTER_PARTS = {
		new AxisAlignedBB(-6.6D / 16, 0, -3.45D / 16, 6.6D / 16, 1.65D / 16, -1.1D / 16),
		new AxisAlignedBB(-6.6D / 16, 1.0D / 16, -1.1D / 16, 6.6D / 16, 2.55D / 16, 1.1D / 16),
		new AxisAlignedBB(-6.6D / 16, 1.85D / 16, 1.1D / 16, 6.6D / 16, 3.55D / 16, 3.45D / 16)
	};
	private static final double[] BOOK_ROW_WIDTHS = { 3.7D, 6.45D, 8.79D, 10.75D, 15.05D };

	/**
	 * Creates an empty connectable shelving unit.
	 * @param material Minecraft block material
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 */
	public ShelvingUnitBlock(Material material, float resistance, float hardness) {
		super(material, resistance, hardness);
	}

	/**
	 * Classifies books, records and bottle descriptors for built-in shelf storage.
	 * @param stack candidate item
	 * @return media kind, or NONE
	 */
	public static ShelfContentKind classifyMedia(ItemStack stack) {
		ShelfContentKind kind = ShelfContentKind.forMedia(stack);
		if (kind != ShelfContentKind.NONE) {
			return kind;
		}
		return SurfaceSetting.classify(stack) == SurfaceSetting.Category.BOTTLE
			? ShelfContentKind.BOTTLES : ShelfContentKind.NONE;
	}

	@Override
	public boolean isRackFamily(Block block) {
		return block instanceof ShelvingUnitBlock;
	}

	@Override
	protected double getRackDepth() {
		return this.getShelvingDefinition().getDepth();
	}

	/**
	 * Defines shelf levels, frame dimensions and content capacities.
	 * @return shelving definition
	 */
	public abstract ShelvingDefinition getShelvingDefinition();

	@Override
	public abstract TileEntity createTileEntity(World world, IBlockState state);

	/**
	 * Filters automation candidates, excluding labels, rack blocks and unsupported physical block placements.
	 * @param stack offered item
	 * @return whether it is eligible for shelf feeding
	 */
	public static boolean canFeedDisplay(ItemStack stack) {
		return stack != null && stack.getItem() != Items.SIGN
			&& (!(stack.getItem() instanceof ItemBlock) || !(((ItemBlock)stack.getItem()).getBlock() instanceof ConnectedRackBlock))
			&& (!SurfaceDisplayBlocker.placesAsBlock(stack) || stack.getItem() == Items.FLOWER_POT
				|| SurfaceContentRegistry.describe(stack).hasFittedShelfModel());
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
			EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
		ItemStack held = player.getHeldItem(hand);
		if (this.isRackItem(held)) {
			return this.tryPlaceRackFromRackClick(world, pos, state, player, hand, held, side, hitX, hitY, hitZ);
		}

		int levelIndex = this.getShelvingDefinition().levelAt(hitY);
		if (!held.isEmpty() && held.getItem() == Items.SIGN) {
			this.openLabel(world, pos, player, hand, levelIndex);
			return true;
		}

		if (player.isSneaking()) {
			return false;
		}

		boolean hasItem = !held.isEmpty();
		ShelvingUnitTile tile = this.getRackTile(world, pos, ShelvingUnitTile.class);

		if (tile == null) {
			return world.isRemote && hasItem;
		}

		ShelfLevel level = tile.getLevel(levelIndex);
		if (!hasItem && level.getLabelSign() != null && this.getLabelBounds(state, levelIndex)
				.grow(0.001D, 0.001D, 0.001D).contains(new Vec3d(hitX, hitY, hitZ))) {
			this.openLabel(world, pos, player, hand, levelIndex);
			return true;
		}

		ShelfContentKind mediaKind = level.getMediaKind();
		if (!hasItem && mediaKind != ShelfContentKind.NONE) {
			if (!world.isRemote) {
				player.openGui(SkysFurnitureCore.instance, StorageGuiHandler.shelvingMediaId(mediaKind, levelIndex), world,
					pos.getX(), pos.getY(), pos.getZ());
			}
			return true;
		}

		ShelfLayout layout = level.getShelfLayout();
		if (!hasItem && layout != ShelfLayout.NONE) {
			if (!world.isRemote) {
				this.takeArrangementItem(world, pos, state, tile, level, player);
			}
			return true;
		}

		ShelfContentKind heldKind = classifyMedia(held);
		boolean hasSurfaceItems = level.getSurfaceSetting().hasAnyItem();
		if (hasSurfaceItems && (heldKind == ShelfContentKind.BOOKS || heldKind == ShelfContentKind.RECORDS)) {
			return false;
		}

		boolean structuredItem = heldKind != ShelfContentKind.NONE
			|| SurfaceContentRegistry.describe(held).getShelfLayout() != ShelfLayout.NONE;
		if (level.getMediaCount() > 0 || (structuredItem && !hasSurfaceItems)) {
			if (!world.isRemote && level.addMedia(held)) {
				if (!player.capabilities.isCreativeMode) {
			held.shrink(1);
				}
				level.markSurfaceSettingChanged();
			}
			return true;
		}

		double scale = level.getScale();
		float x = (float)(0.5D + (hitX - 0.5D - level.getSurfaceOffsetX()) / scale);
		float z = (float)(0.5D + (hitZ - 0.5D - level.getSurfaceOffsetZ()) / scale);
		Result result = SurfaceSettingInteraction.handle(level, player, hand, held, x, z, level.getSurfaceAxis(), true);
		return result != Result.NOT_HANDLED;
	}

	private boolean takeArrangementItem(World world, BlockPos pos, IBlockState state, ShelvingUnitTile tile,
			ShelfLevel level, EntityPlayer player) {
		if (level.getShelfLayout() == ShelfLayout.GEM_PLATTER) {
			// Legacy right-click packets round hit coordinates to a sixteenth of a block.
			RayTraceResult hit = SurfaceItemHit.traceFromPlayer(state, world, pos, player);
			if (hit != null && hit.subHit >= ARRANGEMENT_HIT && hit.subHit < LABEL_HIT
					&& getHitLevel(tile, hit.subHit) == level) {
				int index = getHitArrangementSlot(hit.subHit);
				if (index != TRAY_SLOT) {
					return level.takeShelfItem(player, index);
				}
			}
		}

		return level.takeShelfItem(player);
	}

	private void openLabel(World world, BlockPos pos, EntityPlayer player, EnumHand hand, int levelIndex) {
		if (!world.isRemote) {
			player.openGui(SkysFurnitureCore.instance, StorageGuiHandler.shelvingLabelId(levelIndex, hand), world,
				pos.getX(), pos.getY(), pos.getZ());
		}
	}

	/**
	 * Copies a sign label to a valid level and synchronizes it on the server. Callers consume the sign separately.
	 * @param world containing world
	 * @param pos rack position
	 * @param levelIndex zero-based level index
	 * @param sign offered sign
	 * @param text non-null label text
	 * @return whether the label was written
	 */
	public boolean writeLabel(World world, BlockPos pos, int levelIndex, ItemStack sign, String text) {
		if (world.isRemote || sign == null || sign.getItem() != Items.SIGN || sign.getCount() < 1) {
			return false;
		}

		ShelvingUnitTile tile = this.getRackTile(world, pos, ShelvingUnitTile.class);
		if (tile == null) {
			return false;
		}

		ShelfLevel level = tile.getLevel(levelIndex);
		level.setLabel(sign, text);
		level.markSurfaceSettingChanged();
		return true;
	}

	/**
	 * Gets the lower edge of a level's front label.
	 * @param levelIndex zero-based level index
	 * @return block-local height in block units
	 */
	public double getLabelHeight(int levelIndex) {
		return this.getShelvingDefinition().getLevels().get(levelIndex).getSurfaceHeight() - this.getBoardThickness();
	}

	/**
	 * Positions a level's label board for standing/wall placement and facing.
	 * @param state current rack state
	 * @param levelIndex zero-based level index
	 * @return block-local hit box
	 */
	public AxisAlignedBB getLabelBounds(IBlockState state, int levelIndex) {
		double front = state.getValue(STANDING) ? (1 - this.getRackDepth()) / 2 : 1 - this.getRackDepth();
		return this.rotateToFacing(LABEL_BOARD.offset(0.5D, getLabelHeight(levelIndex), front), state.getValue(FACING));
	}

	@Override
	public void breakBlock(World world, BlockPos pos, IBlockState state) {
		TileEntity tile = world.getTileEntity(pos);

		if (!world.isRemote && tile instanceof ShelvingUnitTile) {
			ShelvingUnitTile shelves = (ShelvingUnitTile)tile;
			for (int index = 0; index < shelves.getLevels().size(); index++) {
				ShelfLevel level = shelves.getLevel(index);
				SurfaceDisplayBlocker.dropItems(world, pos, level);
				SurfaceInteractionRegistry.drop(world, pos, level.getLabelSign());
				for (ItemStack stack = level.removeLastMedia(); stack != null; stack = level.removeLastMedia()) {
					SurfaceInteractionRegistry.drop(world, pos, stack);
				}
			}
		}

		super.breakBlock(world, pos, state);
		this.notifyRackNeighbors(world, pos);
	}

	@Override
	public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) {
		TileEntity tile = world.getTileEntity(pos);
		return tile instanceof ShelvingUnitTile ? ((ShelvingUnitTile)tile).getDisplayLight() : 0;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random random) {
		TileEntity tile = world.getTileEntity(pos);
		if (tile instanceof ShelvingUnitTile) {
			SurfaceDisplayEffects.tickShelf((ShelvingUnitTile)tile, random);
		}
	}

	/**
	 * Adjusts the lowest shelf at a vertically connected join.
	 * @param state current rack state
	 * @param world containing block access
	 * @param pos rack position
	 * @return height in block units
	 */
	public double getBottomShelfHeight(IBlockState state, IBlockAccess world, BlockPos pos) {
		double height = this.getShelvingDefinition().getLevels().get(0).getSurfaceHeight();
		return (this.getActualState(state, world, pos).getValue(CONNECTIONS) & DOWN) != 0
			? height - this.getBoardThickness() / 2 : height;
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB filter,
			List<AxisAlignedBB> boxes, Entity entity, boolean isActualState) {
		for (AxisAlignedBB board : this.getBoards(state, world, pos)) {
			addCollisionBoxToList(pos, filter, boxes, board);
		}
	}

	/**
	 * Builds rotated collision boards for the current rack connections and placement.
	 * @param state current rack state
	 * @param world containing block access
	 * @param pos rack position
	 * @return block-local board boxes
	 */
	protected AxisAlignedBB[] getBoards(IBlockState state, IBlockAccess world, BlockPos pos) {
		int connections = this.getActualState(state, world, pos).getValue(CONNECTIONS);
		double thickness = this.getBoardThickness();
		double left = (connections & LEFT) != 0 ? thickness / 2 : thickness;
		double right = 1 - ((connections & RIGHT) != 0 ? thickness / 2 : thickness);
		double bottom = this.getBottomShelfHeight(state, world, pos);
		double top = 1 - ((connections & UP) != 0 ? thickness / 2 : thickness);
		double front = state.getValue(STANDING) ? (1 - this.getRackDepth()) / 2 : 1 - this.getRackDepth();
		double back = front + this.getRackDepth();
		List<AxisAlignedBB> boards = new ArrayList<>();
		boards.add(new AxisAlignedBB(0, 0, front, 1, bottom, back));
		boards.add(new AxisAlignedBB(0, top, front, 1, 1, back));
		boards.add(new AxisAlignedBB(0, bottom, front, left, top, back));
		boards.add(new AxisAlignedBB(right, bottom, front, 1, top, back));
		for (int index = 1; index < this.getShelvingDefinition().getLevels().size(); index++) {
			double height = this.getShelvingDefinition().getLevels().get(index).getSurfaceHeight();
			boards.add(new AxisAlignedBB(left, height - thickness, front, right, height, back));
		}
		return boards.stream().map(board -> this.rotateToFacing(board, state.getValue(FACING))).toArray(AxisAlignedBB[]::new);
	}

	@Override
	public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
		Vec3d origin = new Vec3d(pos);
		Vec3d localStart = start.subtract(origin);
		Vec3d localEnd = end.subtract(origin);
		RayTraceResult nearest = null;

		for (AxisAlignedBB board : this.getBoards(state, world, pos)) {
			nearest = nearerHit(nearest, board, pos, origin, localStart, localEnd, -1);
		}

		TileEntity tile = world.getTileEntity(pos);

		if (tile instanceof ShelvingUnitTile) {
			ShelvingUnitTile shelves = (ShelvingUnitTile)tile;

			for (int index = 0; index < shelves.getLevels().size(); index++) {
				ShelfLevel level = shelves.getLevel(index);
				if (level.getLabelSign() != null) {
					nearest = nearerHit(nearest, this.getLabelBounds(state, index), pos,
						origin, localStart, localEnd, LABEL_HIT + index);
				}

				if (level.getMediaKind() == ShelfContentKind.BOTTLES) {
					for (int bottle = 0; bottle < level.getMediaCount(); bottle++) {
						int hit = BOTTLE_HIT + index * BOTTLE_HIT_STRIDE + bottle;
						nearest = nearerHit(nearest, level.getBottleBounds(bottle), pos, origin, localStart, localEnd, hit);
					}
					continue;
				}

				ShelfLayout layout = level.getShelfLayout();
				if (layout != ShelfLayout.NONE) {
					int firstHit = ARRANGEMENT_HIT + index * ARRANGEMENT_HIT_STRIDE;
					int visibleItems = level.getVisibleArrangementCount();
					for (int item = 0; item < visibleItems; item++) {
						nearest = nearerHit(nearest, this.getArrangementBounds(state, level, item), pos,
							origin, localStart, localEnd, firstHit + item);
					}
					if (layout.hasTray()) {
						AxisAlignedBB[] parts = layout == ShelfLayout.GEM_PLATTER ? GEM_PLATTER_PARTS : TRAY_PARTS;
						for (AxisAlignedBB part : parts) {
							nearest = nearerHit(nearest, this.positionArrangementBounds(state, level, part), pos,
								origin, localStart, localEnd, firstHit + TRAY_SLOT);
						}
					}
					continue;
				}

				nearest = nearerHit(nearest, this.getMediaBounds(state, level), pos, origin, localStart, localEnd,
					MEDIA_HIT + index);

				for (Slot slot : Slot.values()) {
					AxisAlignedBB bounds = getItemBounds(level, slot, world.isRemote);
					nearest = nearerHit(nearest, bounds, pos, origin, localStart, localEnd, itemHit(index, slot));
				}
			}
		}

		return nearest;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public AxisAlignedBB getSelectedBoundingBox(IBlockState state, World world, BlockPos pos) {
		RayTraceResult hit = Minecraft.getMinecraft().objectMouseOver;
		TileEntity tile = world.getTileEntity(pos);

		if (hit != null && pos.equals(hit.getBlockPos()) && hit.subHit >= ITEM_HIT
				&& tile instanceof ShelvingUnitTile) {
			ShelfLevel level = getHitLevel((ShelvingUnitTile)tile, hit.subHit);
			AxisAlignedBB bounds;
			if (hit.subHit >= LABEL_HIT) {
				bounds = this.getLabelBounds(state, hit.subHit - LABEL_HIT);
			} else if (hit.subHit >= ARRANGEMENT_HIT) {
				bounds = this.getArrangementBounds(state, level, getHitArrangementSlot(hit.subHit));
			} else if (hit.subHit >= BOTTLE_HIT) {
				bounds = level.getBottleBounds(getHitBottle(hit.subHit));
			} else {
				bounds = hit.subHit >= MEDIA_HIT ? this.getMediaBounds(state, level)
					: getItemBounds(level, getHitSlot(hit.subHit), true);
			}

			if (bounds != null) {
				return bounds.offset(pos);
			}
		}

		return super.getSelectedBoundingBox(state, world, pos);
	}

	@Override
	public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player,
			boolean willHarvest) {
		RayTraceResult hit = SurfaceItemHit.traceFromPlayer(state, world, pos, player);
		TileEntity tile = world.getTileEntity(pos);

		if (hit == null || hit.subHit < ITEM_HIT || !(tile instanceof ShelvingUnitTile)) {
			return super.removedByPlayer(state, world, pos, player, willHarvest);
		}

		ShelfLevel level = getHitLevel((ShelvingUnitTile)tile, hit.subHit);
		ItemStack removed;
		if (hit.subHit >= LABEL_HIT) {
			removed = level.removeLabel();
		} else if (hit.subHit >= ARRANGEMENT_HIT) {
			int displaySlot = getHitArrangementSlot(hit.subHit);
			removed = displaySlot == TRAY_SLOT ? level.removeLastMedia() : level.removeMedia(displaySlot);
		} else if (hit.subHit >= BOTTLE_HIT) {
			removed = level.removeMedia(getHitBottle(hit.subHit));
		} else {
			removed = hit.subHit >= MEDIA_HIT ? level.removeLastMedia()
				: level.getSurfaceSetting().remove(getHitSlot(hit.subHit));
		}
		level.markSurfaceSettingChanged();

		if (!world.isRemote && !player.capabilities.isCreativeMode) {
			SurfaceInteractionRegistry.drop(world, pos, removed);
		}

		return true;
	}

	/**
	 * Gets one arrangement item's hit box or the tray/platter box for TRAY_SLOT.
	 * @param state current rack state
	 * @param level target shelf level
	 * @param index arrangement index or TRAY_SLOT
	 * @return block-local bounds, or null
	 */
	public AxisAlignedBB getArrangementBounds(IBlockState state, ShelfLevel level, int index) {
		ShelfLayout.Placement placement = index == TRAY_SLOT ? null : level.getShelfPlacement(index);
		AxisAlignedBB bounds = null;
		ShelfLayout layout = level.getShelfLayout();
		if (index == TRAY_SLOT && layout.hasTray()) {
			bounds = layout == ShelfLayout.GEM_PLATTER ? ShelfLayout.getGemPlatterBounds() : ShelfLayout.getTrayBounds();
		} else if (placement != null) {
			bounds = placement.bounds;
		}

		return bounds == null ? null : this.positionArrangementBounds(state, level, bounds);
	}

	private AxisAlignedBB positionArrangementBounds(IBlockState state, ShelfLevel level, AxisAlignedBB bounds) {
		double depthCentre = state.getValue(STANDING) ? 0.5D : 1 - this.getRackDepth() / 2;
		double scale = level.getDisplayDefinition().getArrangementScale();
		AxisAlignedBB fitted = new AxisAlignedBB(bounds.minX * scale, bounds.minY * scale, bounds.minZ * scale,
			bounds.maxX * scale, bounds.maxY * scale, bounds.maxZ * scale);
		return this.rotateToFacing(fitted.offset(0.5D, level.getSurfaceHeight(), depthCentre), state.getValue(FACING));
	}

	@Override
	public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state,
			TileEntity tile, ItemStack tool) {
		if (world.getBlockState(pos).getBlock() != this) {
			super.harvestBlock(world, player, pos, state, tile, tool);
		}
	}

	private AxisAlignedBB getMediaBounds(IBlockState state, ShelfLevel level) {
		int count = level.getMediaCount();
		if (count == 0) {
			return null;
		}

		// Match the shelving media models before applying their common render scale.
		boolean books = level.getMediaKind() == ShelfContentKind.BOOKS;
		double scale = level.getDisplayDefinition().getMediaScale() / 16;
		double halfWidth = (books ? BOOK_ROW_WIDTHS[count - 1] : 16.0D) * scale * 0.5D;
		double height = books ? (count == 1 ? 7.0D : 7.45D) : 7.05D;
		double depthCentre = state.getValue(STANDING) ? 0.5D : 1 - this.getRackDepth() / 2;
		double front = depthCentre + ((books ? 6.92D : 7.0D) - 10.625D) * scale;
		double back = depthCentre + ((books ? 14.0D : 14.3D) - 10.625D) * scale;
		double y = level.getSurfaceHeight();
		return this.rotateToFacing(new AxisAlignedBB(0.5D - halfWidth, y, front,
			0.5D + halfWidth, y + height * scale, back), state.getValue(FACING));
	}

	/**
	 * Fits a loose surface item's bounds to the shelf using the same scale and offset as rendering.
	 * @param level target shelf level
	 * @param slot surface slot
	 * @param client whether client model bounds may be consulted; false on the server
	 * @return block-local bounds, or null
	 */
	public static AxisAlignedBB getItemBounds(ShelfLevel level, Slot slot, boolean client) {
		if (level.getSurfaceSetting().getItem(slot) == null) {
			return null;
		}

		AxisAlignedBB bounds = client ? SurfaceDisplayRenderHelper.getItemBounds(level.getSurfaceSetting(), slot)
			: level.getSurfaceSetting().getItemBounds(slot);

		if (bounds == null) {
			return null;
		}

		double scale = level.getScale();
		double x = 0.5D + level.getSurfaceOffsetX() - 0.5D * scale;
		double z = 0.5D + level.getSurfaceOffsetZ() - 0.5D * scale;
		double y = level.getSurfaceHeight();
		return new AxisAlignedBB(x + bounds.minX * scale, y + bounds.minY * scale, z + bounds.minZ * scale,
			x + bounds.maxX * scale, y + bounds.maxY * scale, z + bounds.maxZ * scale);
	}

	private static RayTraceResult nearerHit(RayTraceResult nearest, AxisAlignedBB box, BlockPos pos,
			Vec3d origin, Vec3d start, Vec3d end, int item) {
		RayTraceResult hit = box == null ? null : box.calculateIntercept(start, end);

		if (hit == null || (nearest != null && origin.add(start).squareDistanceTo(nearest.hitVec)
				<= start.squareDistanceTo(hit.hitVec))) {
			return nearest;
		}

		RayTraceResult result = new RayTraceResult(hit.hitVec.add(origin), hit.sideHit, pos);
		result.subHit = item;
		return result;
	}

	private static int itemHit(int level, Slot slot) {
		return ITEM_HIT + level * Slot.values().length + slot.getIndex();
	}

	private static ShelfLevel getHitLevel(ShelvingUnitTile tile, int hit) {
		int level;
		if (hit >= LABEL_HIT) level = hit - LABEL_HIT;
		else if (hit >= ARRANGEMENT_HIT) level = (hit - ARRANGEMENT_HIT) / ARRANGEMENT_HIT_STRIDE;
		else if (hit >= BOTTLE_HIT) level = (hit - BOTTLE_HIT) / BOTTLE_HIT_STRIDE;
		else level = hit >= MEDIA_HIT ? hit - MEDIA_HIT : (hit - ITEM_HIT) / Slot.values().length;
		return tile.getLevel(level);
	}

	private static int getHitArrangementSlot(int hit) {
		return (hit - ARRANGEMENT_HIT) % ARRANGEMENT_HIT_STRIDE;
	}

	private static int getHitBottle(int hit) {
		return (hit - BOTTLE_HIT) % BOTTLE_HIT_STRIDE;
	}

	private static Slot getHitSlot(int hit) {
		return Slot.byIndex((hit - ITEM_HIT) % Slot.values().length);
	}

	/**
	 * Gets the configured frame/shelf board thickness.
	 * @return thickness in block units
	 */
	public double getBoardThickness() {
		return this.getShelvingDefinition().getBoardThickness();
	}
}
