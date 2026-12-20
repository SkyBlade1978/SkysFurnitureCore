package zone.moddev.mc.skysfurniturecore.api.block;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceDisplayBlocker;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceItemHit;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfacePlacementPolicy;
import zone.moddev.mc.skysfurniturecore.api.surface.TableDefinition;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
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
 * Connectable table frame with lazily created display storage and optional embedded attachments.
 */
public abstract class TableBlock extends Block {

	/**
	 * Defines tabletop, supports and optional lower shelf from shared geometry.
	 * @return table definition
	 */
	public abstract TableDefinition getTableDefinition();

	/**
	 * Derived horizontal connection bits for joined table geometry.
	 */
	public static final PropertyInteger CONNECTIONS = PropertyInteger.create("connections", 0, 15);
	/**
	 * Saved flag enabling a tile only when display or connection data is needed.
	 */
	public static final PropertyBool DATA = PropertyBool.create("data");

	/**
	 * Connection bit for a table to the north.
	 */
	protected static final int NORTH = 1;
	/**
	 * Connection bit for a table to the east.
	 */
	protected static final int EAST = 2;
	/**
	 * Connection bit for a table to the south.
	 */
	protected static final int SOUTH = 4;
	/**
	 * Connection bit for a table to the west.
	 */
	protected static final int WEST = 8;

	private static final Map<UUID, EnumFacing> PENDING_SNEAK_PLACEMENT_SIDES = new HashMap<>();

	/**
	 * Creates a wooden table without connections or display tile data.
	 * @param materialIn Minecraft block material
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 */
	public TableBlock(Material materialIn, float resistance, float hardness) {
		super(materialIn);
		this.blockResistance = resistance;
		this.blockHardness = hardness;
		this.setSoundType(SoundType.WOOD);
		SurfacePlacementPolicy.register(this);
		this.setHarvestLevel("axe", 0);

		this.setDefaultState(this.blockState.getBaseState().withProperty(CONNECTIONS, Integer.valueOf(0)).withProperty(DATA, Boolean.valueOf(false)));
	}

	@Override
	public boolean canPlaceBlockAt(World worldIn, BlockPos pos) {
		int connections = this.getConnectionMask(worldIn, pos);
		return super.canPlaceBlockAt(worldIn, pos) && (this.hasSupport(worldIn, pos) || !this.requiresSupport(connections));
	}

	@Override
	public boolean canPlaceBlockOnSide(World worldIn, BlockPos pos, EnumFacing side) {
		return this.canPlaceBlockAt(worldIn, pos);
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		if (!world.isRemote && placer != null) {
			if (placer.isSneaking() && facing.getAxis().isHorizontal()) {
				PENDING_SNEAK_PLACEMENT_SIDES.put(placer.getUniqueID(), facing);
			} else {
				PENDING_SNEAK_PLACEMENT_SIDES.remove(placer.getUniqueID());
			}
		}

		return this.getDefaultState();
	}

	@Override
	public void onBlockPlacedBy(World worldIn, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
		if (!worldIn.isRemote && placer != null) {
			EnumFacing clickedSide = PENDING_SNEAK_PLACEMENT_SIDES.remove(placer.getUniqueID());

			if (clickedSide != null && clickedSide.getAxis().isHorizontal()) {
				this.blockConnectionBetween(worldIn, pos, clickedSide.getOpposite());
			}
		}
	}

	@Override
	public void onBlockAdded(World worldIn, BlockPos pos, IBlockState state) {
		super.onBlockAdded(worldIn, pos, state);

		if (!worldIn.isRemote) {
			this.updateTableAndNeighbors(worldIn, pos);
		}
	}

	@Override
	public void neighborChanged(IBlockState state, World worldIn, BlockPos pos, Block blockIn, BlockPos fromPos) {
		if (!worldIn.isRemote) {
			this.updateTableAndNeighbors(worldIn, pos);
		}
	}

	@Override
	public void breakBlock(World worldIn, BlockPos pos, IBlockState state) {
		if (!worldIn.isRemote) {
			TileEntity tileEntity = worldIn.getTileEntity(pos);

			if (tileEntity instanceof TableTile) {
				TableTile table = (TableTile) tileEntity;
				SurfaceDisplayBlocker.dropItems(worldIn, pos, table);
				table.dropEmbeddedItem(worldIn, pos);
			}

			SurfaceDisplayBlocker.release(worldIn, pos);
		}

		super.breakBlock(worldIn, pos, state);

		if (!worldIn.isRemote) {
			this.updateHorizontalNeighbors(worldIn, pos);
		}
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hitX, float hitY,
			float hitZ) {
		ItemStack held = player.getHeldItem(hand);
		if (player.isSneaking() || this.isDisplayExcluded(held)) {
			return false;
		}
		TableTile table = this.getTableEntity(world, pos, false);
		if (side != EnumFacing.UP && (table == null || table.getSurfaceHeight() >= 1.0D || !table.getSurfaceSetting().hasAnyItem()))
			return false;
		if (table == null) {
			if (held.isEmpty())
				return false;
			if (!SurfaceDisplayBlocker.hasRoom(world, pos) || world.isRemote)
				return true;
			table = this.getTableEntity(world, pos, true);
		}
		boolean handled = SurfaceDisplayBlocker.interact(world, pos, table, player, hand, held, hitX, hitZ);
		this.removeTableEntityIfEmpty(world, pos);
		return handled;
	}

	@Override
	public boolean isSideSolid(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
		return side == EnumFacing.UP && this.supportsSurfaceBlocks();
	}

	/**
	 * Gets the ordinary item display height, slightly above the tabletop.
	 * @return height in block units
	 */
	public double getDisplayItemYOffset() {
		return this.getDisplayBlockSurfaceYOffset() + 0.04D;
	}

	/**
	 * Gets the physical tabletop height for fitted/block displays.
	 * @return height in block units
	 */
	public double getDisplayBlockSurfaceYOffset() {
		return this.getTopShape().maxY;
	}

	/**
	 * Checks whether an item reserves a real block position rather than an ordinary display.
	 * @param stack candidate item
	 * @return whether ordinary loose display should exclude it
	 */
	protected boolean isDisplayExcluded(ItemStack stack) {
		return SurfaceDisplayBlocker.placesAsBlock(stack);
	}

	/**
	 * Controls whether physical block-style surface placements are permitted.
	 * @return true by default
	 */
	protected boolean supportsSurfaceBlocks() {
		return true;
	}

	/**
	 * Compares item type, metadata and NBT without comparing quantity.
	 * @param first first stack
	 * @param second second stack
	 * @return whether both non-null stacks match
	 */
	protected boolean isSameItemStack(ItemStack first, ItemStack second) {
		return first != null && second != null && ItemStack.areItemsEqual(first, second) && ItemStack.areItemStackTagsEqual(first, second);
	}

	/**
	 * Recognizes the vanilla flower-pot item.
	 * @param stack candidate stack
	 * @return whether it is a flower pot
	 */
	protected boolean isFlowerPotItem(ItemStack stack) {
		return stack != null && stack.getItem() == Items.FLOWER_POT;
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
	@SideOnly(Side.CLIENT)
	public AxisAlignedBB getSelectedBoundingBox(IBlockState state, World world, BlockPos pos) {
		return SurfaceItemHit.selected(world, pos, this.getBoundingBox(state, world, pos).offset(pos));
	}

	@Override
	public boolean hasTileEntity(IBlockState state) {
		return state.getValue(DATA).booleanValue();
	}

	@Override
	public TileEntity createTileEntity(World world, IBlockState state) {
		return state.getValue(DATA).booleanValue() ? this.createTableTile() : null;
	}

	@Override
	public boolean isFullCube(IBlockState state) {
		return false;
	}

	@Override
	public boolean isOpaqueCube(IBlockState state) {
		return false;
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
		return this.getTopBoundingBox(this.getConnectionMask(source, pos));
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World worldIn, BlockPos pos, AxisAlignedBB entityBox, List<AxisAlignedBB> collidingBoxes, Entity entityIn, boolean isActualState) {
		int connections = this.getConnectionMask(worldIn, pos);
		addCollisionBoxToList(pos, entityBox, collidingBoxes, this.getTopBoundingBox(connections));
		for (AxisAlignedBB support : this.getTableDefinition().getSupports(connections)) {
			addCollisionBoxToList(pos, entityBox, collidingBoxes, support);
		}
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		return this.getDefaultState().withProperty(DATA, Boolean.valueOf((meta & 1) != 0));
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return state.getValue(DATA).booleanValue() ? 1 : 0;
	}

	@Override
	public IBlockState getActualState(IBlockState state, IBlockAccess worldIn, BlockPos pos) {
		return state.withProperty(CONNECTIONS, Integer.valueOf(this.getConnectionMask(worldIn, pos)));
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, new IProperty[]{CONNECTIONS, DATA});
	}

	private boolean hasSupport(World worldIn, BlockPos pos) {
		BlockPos supportPos = pos.down();
		return worldIn.getBlockState(supportPos).isSideSolid(worldIn, supportPos, EnumFacing.UP);
	}

	private void updateTableAndNeighbors(World worldIn, BlockPos pos) {
		this.updateTableState(worldIn, pos);
		this.updateHorizontalNeighbors(worldIn, pos);
	}

	private void updateHorizontalNeighbors(World worldIn, BlockPos pos) {
		for (EnumFacing facing : EnumFacing.Plane.HORIZONTAL) {
			BlockPos neighborPos = pos.offset(facing);
			IBlockState neighborState = worldIn.getBlockState(neighborPos);

			if (neighborState.getBlock() == this) {
				this.updateTableState(worldIn, neighborPos);
			}
		}
	}

	private void updateTableState(World worldIn, BlockPos pos) {
		IBlockState state = worldIn.getBlockState(pos);

		if (state.getBlock() != this) {
			return;
		}

		this.clearOrphanedBlockedConnections(worldIn, pos);
		int connections = this.getConnectionMask(worldIn, pos);

		if (this.requiresSupport(connections) && !this.hasSupport(worldIn, pos)) {
			this.dropBlockAsItem(worldIn, pos, state, 0);
			worldIn.setBlockState(pos, Blocks.AIR.getDefaultState(), 3);
			return;
		}

		this.removeTableEntityIfEmpty(worldIn, pos);
		worldIn.notifyBlockUpdate(pos, state, state, 3);
	}

	/**
	 * Computes horizontal connections to compatible neighboring tables.
	 * @param worldIn containing block access
	 * @param pos table position
	 * @return NORTH/EAST/SOUTH/WEST bit mask
	 */
	protected int getConnectionMask(IBlockAccess worldIn, BlockPos pos) {
		int connections = 0;

		if (this.connectsTo(worldIn, pos, EnumFacing.NORTH)) {
			connections |= NORTH;
		}
		if (this.connectsTo(worldIn, pos, EnumFacing.EAST)) {
			connections |= EAST;
		}
		if (this.connectsTo(worldIn, pos, EnumFacing.SOUTH)) {
			connections |= SOUTH;
		}
		if (this.connectsTo(worldIn, pos, EnumFacing.WEST)) {
			connections |= WEST;
		}

		return connections;
	}

	private boolean connectsTo(IBlockAccess worldIn, BlockPos pos, EnumFacing direction) {
		BlockPos neighborPos = pos.offset(direction);

		return worldIn.getBlockState(neighborPos).getBlock() == this && !this.isConnectionBlocked(worldIn, pos, direction)
				&& !this.isConnectionBlocked(worldIn, neighborPos, direction.getOpposite());
	}

	/**
	 * Extends tabletop edges to connected neighbors.
	 * @param connections horizontal connection mask
	 * @return block-local top bounds
	 */
	protected AxisAlignedBB getTopBoundingBox(int connections) {
		double minX = this.isConnected(connections, WEST) ? 0.0D : this.getTopShape().minX;
		double maxX = this.isConnected(connections, EAST) ? 1.0D : this.getTopShape().maxX;
		double minZ = this.isConnected(connections, NORTH) ? 0.0D : this.getTopShape().minZ;
		double maxZ = this.isConnected(connections, SOUTH) ? 1.0D : this.getTopShape().maxZ;

		return new AxisAlignedBB(minX, this.getTopShape().minY, minZ, maxX, this.getTopShape().maxY, maxZ);
	}

	/**
	 * Tests a direction bit in a connection mask.
	 * @param connections current mask
	 * @param mask direction bit
	 * @return whether that connection is present
	 */
	protected boolean isConnected(int connections, int mask) {
		return (connections & mask) != 0;
	}

	/**
	 * Checks whether the definition supplies any support geometry for this connection mask.
	 * @param connections horizontal connection mask
	 * @return whether supports are needed
	 */
	protected boolean requiresSupport(int connections) {
		return !this.getTableDefinition().getSupports(connections).isEmpty();
	}

	private void blockConnectionBetween(World worldIn, BlockPos pos, EnumFacing direction) {
		BlockPos neighborPos = pos.offset(direction);

		if (worldIn.getBlockState(neighborPos).getBlock() != this) {
			return;
		}

		this.setConnectionBlocked(worldIn, pos, direction, true);
		this.setConnectionBlocked(worldIn, neighborPos, direction.getOpposite(), true);
		this.updateTableState(worldIn, pos);
		this.updateTableState(worldIn, neighborPos);
	}

	private boolean isConnectionBlocked(IBlockAccess worldIn, BlockPos pos, EnumFacing direction) {
		TileEntity tileEntity = worldIn.getTileEntity(pos);

		return tileEntity instanceof TableTile && ((TableTile) tileEntity).isConnectionBlocked(direction);
	}

	private void setConnectionBlocked(World worldIn, BlockPos pos, EnumFacing direction, boolean blocked) {
		TableTile table = this.getTableEntity(worldIn, pos, blocked);

		if (table != null) {
			table.setConnectionBlocked(direction, blocked);
			this.removeTableEntityIfEmpty(worldIn, pos);
		}
	}

	private void clearOrphanedBlockedConnections(World worldIn, BlockPos pos) {
		TileEntity tileEntity = worldIn.getTileEntity(pos);

		if (!(tileEntity instanceof TableTile)) {
			return;
		}

		TableTile table = (TableTile) tileEntity;

		for (EnumFacing direction : EnumFacing.Plane.HORIZONTAL) {
			if (table.isConnectionBlocked(direction) && worldIn.getBlockState(pos.offset(direction)).getBlock() != this) {
				table.setConnectionBlocked(direction, false);
			}
		}
	}

	/**
	 * Finds display storage, optionally enabling the DATA state and creating a tile on the server.
	 * @param worldIn containing world
	 * @param pos table position
	 * @param create whether missing storage may be created
	 * @return table tile, or null
	 */
	protected TableTile getTableEntity(World worldIn, BlockPos pos, boolean create) {
		IBlockState state = worldIn.getBlockState(pos);

		if (state.getBlock() != this) {
			return null;
		}

		if (!state.getValue(DATA).booleanValue()) {
			if (!create || worldIn.isRemote || !worldIn.setBlockState(pos, state.withProperty(DATA, Boolean.valueOf(true)), 2)) {
				return null;
			}

			state = worldIn.getBlockState(pos);
		}

		TileEntity tileEntity = worldIn.getTileEntity(pos);

		if (tileEntity instanceof TableTile) {
			return (TableTile) tileEntity;
		}

		if (!create || worldIn.isRemote) {
			return null;
		}

		tileEntity = this.createTileEntity(worldIn, state);

		if (tileEntity != null) {
			worldIn.setTileEntity(pos, tileEntity);
		}

		return tileEntity instanceof TableTile ? (TableTile) tileEntity : null;
	}

	/**
	 * Releases unused display blockers and removes an empty table tile/DATA state on the server.
	 * @param worldIn containing world
	 * @param pos table position
	 */
	public void removeTableEntityIfEmpty(World worldIn, BlockPos pos) {
		if (worldIn.isRemote) {
			return;
		}

		TileEntity tileEntity = worldIn.getTileEntity(pos);

		if (!(tileEntity instanceof TableTile)) {
			return;
		}

		TableTile table = (TableTile) tileEntity;

		if (!table.hasDisplayedItem()) {
			SurfaceDisplayBlocker.release(worldIn, pos);
		}

		if (table.hasStoredData()) {
			return;
		}

		IBlockState state = worldIn.getBlockState(pos);

		if (state.getBlock() == this && state.getValue(DATA).booleanValue()) {
			worldIn.setBlockState(pos, state.withProperty(DATA, Boolean.valueOf(false)), 2);
		} else {
			worldIn.removeTileEntity(pos);
		}
	}

	/** Child mods keep their tile registration by overriding this factory. */
	protected TableTile createTableTile() {
		return new TableTile();
	}

	/** Dining chairs can tuck under ordinary tables, but not low tables. */
	public boolean acceptsDiningChair() {
		return this.getDisplayBlockSurfaceYOffset() >= 1.0D;
	}

	/** Unjoined top, in block coordinates. Joined edges extend to their neighbour. */
	protected AxisAlignedBB getTopShape() {
		return this.getTableDefinition().getTop();
	}

}
