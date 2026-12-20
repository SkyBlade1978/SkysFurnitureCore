package zone.moddev.mc.skysfurniturecore.api.block;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import zone.moddev.mc.skysfurniturecore.api.storage.GridStorageTile;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageCellDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageGuiHandler;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageLayoutDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.StoragePanel;
import zone.moddev.mc.skysfurniturecore.api.storage.StoragePartTile;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** Multipart placement, routing and shared storage mechanics for a content-defined layout. */
public abstract class GridStorageBlock extends StorageBlock {

	/**
	 * Creates a multipart storage controller; its layout must be available during base construction.
	 * @param material Minecraft block material
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 */
	protected GridStorageBlock(Material material, float resistance, float hardness) {
		super(material, resistance, hardness);
	}
	/**
	 * Defines the multipart grid, named cells, capacities and generated panels.
	 * @return storage layout
	 */
	public abstract StorageLayoutDefinition getLayoutDefinition();
	/**
	 * Supplies the registered hidden block used for non-owner grid positions.
	 * @return multipart storage part block
	 */
	public abstract StoragePartBlock getPartBlock();
	@Override
	protected final StorageDefinition getStorageDefinition() {
		return this.getLayoutDefinition().getStorage();
	}
	@Override
	protected final boolean usesBakedOpenStates() {
		return false;
	}
	@Override
	public EnumBlockRenderType getRenderType(IBlockState state) {
		return EnumBlockRenderType.ENTITYBLOCK_ANIMATED;
	}

	/**
	 * Rotates canonical south-facing storage geometry around the block center.
	 * @param box canonical box in block units
	 * @param facing target facing
	 * @return rotated box
	 */
	public static AxisAlignedBB rotateBounds(AxisAlignedBB box, EnumFacing facing) {
		return rotate(box, facing);
	}

	/**
	 * Maps a grid cell to world coordinates; columns extend along facing.rotateYCCW().
	 * @param origin controller position
	 * @param facing structure facing
	 * @param column zero-based column
	 * @param level vertical block offset
	 * @return part position
	 */
	public static BlockPos partPosition(BlockPos origin, EnumFacing facing, int column, int level) {
		return origin.offset(facing.rotateYCCW(), column).up(level);
	}

	/**
	 * Validates every required grid position, support, border, loaded chunk and player edit permission without placing blocks.
	 * @param world containing world
	 * @param origin proposed controller position
	 * @param facing structure facing
	 * @param player placing player, or null to omit edit checks
	 * @param side placement face
	 * @param stack held structure item
	 * @return whether the whole structure can be placed
	 */
	public boolean canPlaceStructure(World world, BlockPos origin, EnumFacing facing, EntityPlayer player, EnumFacing side, ItemStack stack) {
		for (int column = 0; column < this.getLayoutDefinition().getColumns(); column++) {
			for (int level = 0; level < this.getLayoutDefinition().getHeightBlocks(); level++) {
				BlockPos part = partPosition(origin, facing, column, level);
				if (part.getY() < 0 || part.getY() >= world.getHeight() || !world.isBlockLoaded(part) || !world.getWorldBorder().contains(part)
						|| !world.getBlockState(part).getBlock().isReplaceable(world, part) || world.getTileEntity(part) != null
						|| player != null && !player.canPlayerEdit(part, side, stack)) return false;
				if (level == 0 && !world.isSideSolid(part.down(), EnumFacing.UP)) {
					return false;
				}
			}
		}
		return true;
	}

	/** Preflight the entire footprint, and restore replaced plants if any write fails. */
	public boolean placeStructure(World world, BlockPos origin, EnumFacing facing, EntityLivingBase placer, ItemStack stack) {
		EntityPlayer player = placer instanceof EntityPlayer ? (EntityPlayer)placer : null;
		if (!this.canPlaceStructure(world, origin, facing, player, EnumFacing.UP, stack)) {
			return false;
		}
		if (world.isRemote) {
			return true;
		}
		Map<BlockPos, IBlockState> previous = new LinkedHashMap<>();
		for (int column = 0; column < this.getLayoutDefinition().getColumns(); column++) {
			for (int level = 0; level < this.getLayoutDefinition().getHeightBlocks(); level++) {
				BlockPos part = partPosition(origin, facing, column, level);
				previous.put(part, world.getBlockState(part));
			}
		}

		boolean complete = false;
		try {
			for (BlockPos part : previous.keySet()) {
				Block block = part.equals(origin) ? this : this.getPartBlock();
				if (!world.setBlockState(part, block.getDefaultState().withProperty(FACING, facing), 2)) {
					return false;
				}
				TileEntity tile = world.getTileEntity(part);
				if (part.equals(origin)) {
					if (!(tile instanceof GridStorageTile)) {
						return false;
					}
				} else {
					if (!(tile instanceof StoragePartTile)) {
						return false;
					}
					((StoragePartTile)tile).setOwner(origin);
				}
			}
			ItemBlock.setTileEntityNBT(world, player, origin, stack);
			complete = true;
		} finally {
			if (!complete) {
				GridStorageTile owner = owner(world, origin);
				if (owner != null) owner.dismantling = true;
				previous.forEach((part, state) -> world.setBlockState(part, state, 2));
			}
		}

		previous.keySet().forEach(part -> {
			IBlockState state = world.getBlockState(part);
			world.notifyBlockUpdate(part, state, state, 3);
			world.notifyNeighborsOfStateChange(part, state.getBlock(), true);
		});
		return true;
	}

	/**
	 * Resolves a loaded controller from an owner or valid hidden part without forcing chunk loads.
	 * @param world containing block access
	 * @param pos queried structure position
	 * @return controller tile, or null
	 */
	public static GridStorageTile owner(IBlockAccess world, BlockPos pos) {
		if (world instanceof World && !((World)world).isBlockLoaded(pos)) {
			return null;
		}
		TileEntity tile = world.getTileEntity(pos);
		if (tile instanceof GridStorageTile) {
			return (GridStorageTile)tile;
		}
		if (!(tile instanceof StoragePartTile)) {
			return null;
		}
		GridStorageTile owner = ((StoragePartTile)tile).getOwner(world);
		if (owner == null || !(world.getBlockState(owner.getPos()).getBlock() instanceof GridStorageBlock)) {
			return null;
		}
		GridStorageBlock block = (GridStorageBlock)world.getBlockState(owner.getPos()).getBlock();
		return world.getBlockState(pos).getBlock() == block.getPartBlock() ? owner : null;
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
			EnumFacing side, float x, float y, float z) {
		return this.activatePart(world, pos, player, new Vec3d(pos).add(x, y, z));
	}

	/**
	 * Targets the current door/drawer panels from any structure part and opens the matching storage cell.
	 * @param world containing world
	 * @param part clicked part position
	 * @param player interacting player
	 * @param point world-space hit point in block units
	 * @return whether a cell was targeted
	 */
	public boolean activatePart(World world, BlockPos part, EntityPlayer player, Vec3d point) {
		GridStorageTile owner = owner(world, part);
		if (owner == null || owner.dismantling || player.isSneaking()) {
			return false;
		}
		EnumFacing facing = world.getBlockState(owner.getPos()).getValue(FACING);
		Vec3d local = point.subtract(new Vec3d(owner.getPos()));
		AxisAlignedBB pointBox = new AxisAlignedBB(local.x, local.y, local.z,
			local.x, local.y, local.z);
		AxisAlignedBB canonical = rotate(pointBox, facing == EnumFacing.EAST ? EnumFacing.WEST : facing == EnumFacing.WEST ? EnumFacing.EAST : facing);
		for (StorageCellDefinition cell : owner.getLayout().getCells()) {
			for (StoragePanel panel : owner.getLayout().getCellPanels(cell.getKey(), owner.isDrawerOpen(cell.getKey()))) {
				if (contains(panel.getBounds(), canonical.minX, canonical.minY, canonical.minZ)) {
					if (!world.isRemote) StorageGuiHandler.openCell(player, owner, cell.getKey());
					return true;
				}
			}
		}
		return false;
	}

	private static boolean contains(AxisAlignedBB box, double x, double y, double z) {
		return x >= box.minX - 0.001 && x <= box.maxX + 0.001 && y >= box.minY - 0.001 && y <= box.maxY + 0.001
			&& z >= box.minZ - 0.001 && z <= box.maxZ + 0.001;
	}

	@Override
	protected List<AxisAlignedBB> getStorageBoxes(IBlockState state, IBlockAccess world, BlockPos pos) {
		return this.boxesForPart(world, pos);
	}

	/** Clip across width and height only, so open doors and drawers retain their outward collision. */
	public List<AxisAlignedBB> boxesForPart(IBlockAccess world, BlockPos part) {
		List<AxisAlignedBB> boxes = new ArrayList<>();
		GridStorageTile owner = owner(world, part);
		if (owner == null) {
			return boxes;
		}
		EnumFacing facing = world.getBlockState(owner.getPos()).getValue(FACING);
		EnumFacing right = facing.rotateYCCW();
		BlockPos delta = part.subtract(owner.getPos());
		int column = delta.getX() * right.getXOffset() + delta.getZ() * right.getZOffset();
		int level = delta.getY();
		List<StoragePanel> panels = new ArrayList<>(owner.getLayout().getFramePanels());
		for (StorageCellDefinition cell : owner.getLayout().getCells()) {
			panels.addAll(owner.getLayout().getCellPanels(cell.getKey(), owner.isDrawerOpen(cell.getKey())));
		}
		for (StoragePanel panel : panels) {
			AxisAlignedBB box = panel.getBounds();
			double left = column == 0 ? box.minX : Math.max(column, box.minX);
			double rightEdge = column == owner.getLayout().getColumns() - 1 ? box.maxX : Math.min(column + 1, box.maxX);
			double bottom = Math.max(level, box.minY), top = Math.min(level + 1, box.maxY);
			if (left >= rightEdge || bottom >= top) continue;
			AxisAlignedBB clipped = new AxisAlignedBB(left, bottom, box.minZ, rightEdge, top, box.maxZ);
			boxes.add(rotate(clipped, facing).offset(-delta.getX(), -delta.getY(), -delta.getZ()));
		}
		return boxes;
	}

	/**
	 * Unions this part's current collision panels.
	 * @param world containing block access
	 * @param part part position
	 * @return part-local bounds, or the null bounding box when none exist
	 */
	public AxisAlignedBB boundsForPart(IBlockAccess world, BlockPos part) {
		AxisAlignedBB bounds = null;
		for (AxisAlignedBB box : this.boxesForPart(world, part)) bounds = bounds == null ? box : bounds.union(box);
		return bounds == null ? NULL_AABB : bounds;
	}

	/**
	 * Ray-traces this part's current panels and chooses the nearest hit.
	 * @param world containing world
	 * @param part part position
	 * @param start world-space ray origin
	 * @param end world-space ray end
	 * @return nearest hit, or null
	 */
	public RayTraceResult tracePart(World world, BlockPos part, Vec3d start, Vec3d end) {
		RayTraceResult closest = null;
		for (AxisAlignedBB box : this.boxesForPart(world, part)) {
			RayTraceResult hit = this.rayTrace(part, start, end, box);
			if (hit != null && (closest == null || start.squareDistanceTo(hit.hitVec) < start.squareDistanceTo(closest.hitVec))) closest = hit;
		}
		return closest;
	}

	/**
	 * Removes a structure through its controller once, optionally spawning its configured drops under doTileDrops. Server only.
	 * @param world containing world
	 * @param part any valid structure position
	 * @param dropItem whether to spawn drops
	 */
	public void dismantle(World world, BlockPos part, boolean dropItem) {
		GridStorageTile tile = owner(world, part);
		if (tile == null || tile.dismantling || world.isRemote) return;
		tile.dismantling = true;
		BlockPos origin = tile.getPos();
		if (dropItem && world.getGameRules().getBoolean("doTileDrops")) {
			for (ItemStack item : this.getDrops(world, origin, world.getBlockState(origin), 0)) {
				InventoryHelper.spawnItemStack(world, origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5, item);
			}
		}
		world.setBlockToAir(origin);
	}

	@Override
	public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean harvest) {
		this.dismantle(world, pos, !player.capabilities.isCreativeMode);
		return true;
	}

	@Override
	public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, TileEntity tile, ItemStack tool) {
		// The whole structure and its inventories have already been handled exactly once.
	}

	@Override
	public void breakBlock(World world, BlockPos pos, IBlockState state) {
		GridStorageTile tile = owner(world, pos);
		if (!world.isRemote && tile != null) {
			tile.dismantling = true;
			EnumFacing facing = state.getValue(FACING);
			for (int column = 0; column < tile.getLayout().getColumns(); column++) {
				for (int level = 0; level < tile.getLayout().getHeightBlocks(); level++) {
					BlockPos part = partPosition(pos, facing, column, level);
					if (part.equals(pos) || !world.isBlockLoaded(part) || world.getBlockState(part).getBlock() != this.getPartBlock()) continue;
					TileEntity linked = world.getTileEntity(part);
					if (linked instanceof StoragePartTile && pos.equals(((StoragePartTile)linked).getOwnerPos())) world.setBlockToAir(part);
				}
			}
		}
		super.breakBlock(world, pos, state);
	}
}
