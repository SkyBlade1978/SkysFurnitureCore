package zone.moddev.mc.skysfurniturecore.api.block;

import java.util.List;

import zone.moddev.mc.skysfurniturecore.api.geometry.FurnitureBounds;
import zone.moddev.mc.skysfurniturecore.api.storage.CabinetTile;
import zone.moddev.mc.skysfurniturecore.api.storage.ContainerDefinition;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceDisplayBlocker;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfacePlacementPolicy;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.ILockableContainer;
import net.minecraft.world.World;

/**
 * Joinable door-front storage with horizontal/vertical partner state and a placement surface.
 */
public abstract class CabinetBlock extends Block {
	/**
	 * Defines capacity, body dimensions, title and joining policy. Must be available during construction.
	 * @return cabinet definition
	 */
	public abstract ContainerDefinition getContainerDefinition();

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		return FurnitureBounds.rotate(this.getContainerDefinition().getBody(), state.getValue(FACING));
	}

	@Override
	public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		return this.getBoundingBox(state, world, pos);
	}

	@Override
	public boolean isFullCube(IBlockState state) {
		return this.getContainerDefinition().getBody().equals(FULL_BLOCK_AABB);
	}
	/**
	 * Horizontal front direction, retained in the cabinet's facing metadata.
	 */
	public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
	/**
	 * Derived visual state while a cabinet door is open.
	 */
	public static final PropertyBool OPEN = PropertyBool.create("open");
	/**
	 * Derived horizontal join role used by connected cabinet models.
	 */
	public static final PropertyEnum<CabinetType> TYPE = PropertyEnum.create("type", CabinetType.class);
	/**
	 * Derived vertical join role used by stacked cabinet models.
	 */
	public static final PropertyEnum<VerticalCabinetType> VERTICAL = PropertyEnum.create("vertical",
		VerticalCabinetType.class);
	private boolean updatingCabinetJoin;

	/**
	 * Horizontal role of one cabinet in a maximum two-unit join.
	 */
	public static enum CabinetType implements IStringSerializable {
		/**
		 * Cabinet with no horizontal partner.
		 */
		SINGLE("single"),

		/**
		 * Left member of a horizontal cabinet pair.
		 */
		LEFT("left"),

		/**
		 * Right member of a horizontal cabinet pair.
		 */
		RIGHT("right");

		private final String name;

		private CabinetType(String name) {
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
	 * Vertical role of one cabinet in a stacked join.
	 */
	public static enum VerticalCabinetType implements IStringSerializable {
		/**
		 * Cabinet with no vertical partner.
		 */
		SINGLE("single"),

		/**
		 * Lower member of a vertical cabinet pair.
		 */
		LOWER("lower"),

		/**
		 * Upper member of a vertical cabinet pair.
		 */
		UPPER("upper");

		private final String name;

		private VerticalCabinetType(String name) {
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
	 * Creates a closed, unjoined wooden cabinet.
	 * @param materialIn Minecraft block material
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 */
	public CabinetBlock(Material materialIn, float resistance, float hardness) {
		super(materialIn);
		SurfacePlacementPolicy.register(this);
		this.blockResistance = resistance;
		this.blockHardness = hardness;
		this.setSoundType(SoundType.WOOD);
		this.setHarvestLevel("axe", 0);

		this.setDefaultState(this.blockState.getBaseState()
			.withProperty(FACING, EnumFacing.SOUTH)
			.withProperty(OPEN, Boolean.FALSE)
			.withProperty(TYPE, CabinetType.SINGLE)
			.withProperty(VERTICAL, VerticalCabinetType.SINGLE));
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY,
			float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		EnumFacing cabinetFacing = placer == null ? EnumFacing.SOUTH : placer.getHorizontalFacing().getOpposite();
		return this.getDefaultState()
			.withProperty(FACING, cabinetFacing)
			.withProperty(OPEN, Boolean.FALSE)
			.withProperty(TYPE, CabinetType.SINGLE)
			.withProperty(VERTICAL, VerticalCabinetType.SINGLE);
	}

	@Override
	public void onBlockPlacedBy(World worldIn, BlockPos pos, IBlockState state, EntityLivingBase placer,
			ItemStack stack) {
		if (!worldIn.isRemote) {
			CabinetTile cabinet = this.getCabinetEntity(worldIn, pos);

			if (cabinet != null && stack != null && stack.hasDisplayName()) {
				cabinet.setCustomName(stack.getDisplayName());
			}

			if (placer != null && placer.isSneaking()) {
				this.blockPotentialJoins(worldIn, pos, state);
			} else if (!this.tryCreateVerticalJoin(worldIn, pos, state)) {
				this.tryCreateHorizontalJoin(worldIn, pos, state);
			}

			this.updateCabinetAndNeighbors(worldIn, pos);
		}
	}

	@Override
	public void onBlockAdded(World worldIn, BlockPos pos, IBlockState state) {
		super.onBlockAdded(worldIn, pos, state);

		if (!worldIn.isRemote && !this.updatingCabinetJoin) {
			this.updateCabinetAndNeighbors(worldIn, pos);
		}
	}

	@Override
	public void neighborChanged(IBlockState state, World worldIn, BlockPos pos, Block blockIn, BlockPos fromPos) {
		if (!worldIn.isRemote && !this.updatingCabinetJoin) {
			this.updateCabinetAndNeighbors(worldIn, pos);
		}
	}

	@Override
	public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn,
			EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
		ItemStack heldItem = playerIn.getHeldItem(hand);
		if (playerIn.isSneaking()) {
			return false;
		}

		if (this.getContainerDefinition().getSurface() != null && side == EnumFacing.UP) {
			if (SurfaceDisplayBlocker.placesAsBlock(heldItem)) return false;
			CabinetTile cabinet = this.getCabinetEntity(worldIn, pos);
			if (SurfaceDisplayBlocker.interact(worldIn, pos, cabinet, playerIn, hand, heldItem, hitX, hitZ)) {
				return true;
			}
		}

		if (!worldIn.isRemote) {
			ILockableContainer container = this.getLockableContainer(worldIn, pos);

			if (container != null) {
				playerIn.displayGUIChest(container);
			}
		}

		return true;
	}

	private ILockableContainer getLockableContainer(World worldIn, BlockPos pos) {
		IBlockState state = worldIn.getBlockState(pos);
		CabinetTile cabinet = this.getCabinetEntity(worldIn, pos);

		if (state.getBlock() != this || cabinet == null) {
			return null;
		}

		EnumFacing joinDirection = this.findJoinDirection(worldIn, pos, state);

		if (joinDirection == null) {
			joinDirection = this.findVerticalJoinDirection(worldIn, pos, state);
		}

		if (joinDirection == null) {
			return cabinet;
		}

		CabinetTile other = this.getCabinetEntity(worldIn, pos.offset(joinDirection));

		if (other == null) {
			return cabinet;
		}

		if (joinDirection != EnumFacing.UP && joinDirection != EnumFacing.DOWN) {
			return this.getTypeForJoinDirection(state.getValue(FACING), joinDirection) == CabinetType.RIGHT
				? new InventoryLargeChest(this.getContainerName(), other, cabinet)
				: new InventoryLargeChest(this.getContainerName(), cabinet, other);
		}

		return joinDirection == EnumFacing.DOWN
			? new InventoryLargeChest(this.getContainerName(), other, cabinet)
			: new InventoryLargeChest(this.getContainerName(), cabinet, other);
	}

	/**
	 * Gets the configured inventory translation key.
	 * @return container title key
	 */
	protected String getContainerName() {
		return this.getContainerDefinition().getTitle();
	}

	/**
	 * Gets the rotated body's horizontal center for surface displays.
	 * @param state current facing state
	 * @return block-local X in block units
	 */
	public double getDisplayItemXOffset(IBlockState state) {
		AxisAlignedBB body = FurnitureBounds.rotate(this.getContainerDefinition().getBody(), state.getValue(FACING));
		return (body.minX + body.maxX) / 2;
	}
	/**
	 * Gets the rotated body's depth center for surface displays.
	 * @param state current facing state
	 * @return block-local Z in block units
	 */
	public double getDisplayItemZOffset(IBlockState state) {
		AxisAlignedBB body = FurnitureBounds.rotate(this.getContainerDefinition().getBody(), state.getValue(FACING));
		return (body.minZ + body.maxZ) / 2;
	}
	/**
	 * Chooses the wide axis for a rectangular cabinet top.
	 * @param state current facing state
	 * @return world-facing width axis, or null for a square body
	 */
	public EnumFacing.Axis getSurfaceSettingAxis(IBlockState state) {
		AxisAlignedBB body = this.getContainerDefinition().getBody();
		if (body.maxX - body.minX == body.maxZ - body.minZ) return null;
		return state.getValue(FACING).getAxis() == EnumFacing.Axis.X ? EnumFacing.Axis.Z : EnumFacing.Axis.X;
	}

	private void blockPotentialJoins(World worldIn, BlockPos pos, IBlockState state) {
		EnumFacing facing = state.getValue(FACING);
		this.blockJoinToAdjacent(worldIn, pos, state, facing.rotateY());
		this.blockJoinToAdjacent(worldIn, pos, state, facing.rotateYCCW());
		this.blockJoinToAdjacent(worldIn, pos, state, EnumFacing.UP);
		this.blockJoinToAdjacent(worldIn, pos, state, EnumFacing.DOWN);
	}

	private void blockJoinToAdjacent(World worldIn, BlockPos pos, IBlockState state, EnumFacing direction) {
		if (!this.isSameJoinFamily(worldIn, pos, direction, state.getValue(FACING))) {
			return;
		}

		this.setConnectionBlocked(worldIn, pos, direction, true);
		this.setConnectionBlocked(worldIn, pos.offset(direction), direction.getOpposite(), true);
	}

	private void updateCabinetAndNeighbors(World worldIn, BlockPos pos) {
		this.updateCabinetState(worldIn, pos);

		for (EnumFacing facing : EnumFacing.values()) {
			BlockPos neighborPos = pos.offset(facing);
			IBlockState neighborState = worldIn.getBlockState(neighborPos);

			if (neighborState.getBlock() == this) {
				this.updateCabinetState(worldIn, neighborPos);
			}
		}
	}

	private void updateCabinetState(World worldIn, BlockPos pos) {
		IBlockState state = worldIn.getBlockState(pos);

		if (state.getBlock() != this) {
			return;
		}

		this.clearOrphanedBlockedConnections(worldIn, pos);
		this.clearInvalidVerticalJoin(worldIn, pos, state);
		EnumFacing joinDirection = this.findJoinDirection(worldIn, pos, state);
		CabinetType type = joinDirection == null ? CabinetType.SINGLE
			: this.getTypeForJoinDirection(state.getValue(FACING), joinDirection);

		if (state.getValue(TYPE) != type) {
			worldIn.setBlockState(pos, state.withProperty(TYPE, type), 3);
		} else {
			worldIn.notifyBlockUpdate(pos, state, state, 3);
		}
	}

	private EnumFacing findJoinDirection(World worldIn, BlockPos pos, IBlockState state) {
		EnumFacing currentJoin = this.getCurrentJoinDirection(state);

		if (currentJoin != null && this.canMaintainHorizontalJoinWith(worldIn, pos, currentJoin, state)) {
			return currentJoin;
		}

		return null;
	}

	private boolean tryCreateHorizontalJoin(World worldIn, BlockPos pos, IBlockState state) {
		if (!this.getContainerDefinition().pairsHorizontally()) return false;
		if (state.getBlock() != this || state.getValue(TYPE) != CabinetType.SINGLE
				|| this.findVerticalJoinDirection(worldIn, pos, state) != null) {
			return false;
		}

		EnumFacing joinDirection = this.findNewHorizontalJoinDirection(worldIn, pos, state);

		if (joinDirection == null) {
			return false;
		}

		this.setHorizontalJoin(worldIn, pos, state, joinDirection);
		return true;
	}

	private EnumFacing findNewHorizontalJoinDirection(World worldIn, BlockPos pos, IBlockState state) {
		EnumFacing facing = state.getValue(FACING);
		EnumFacing left = facing.rotateY();

		if (this.canCreateHorizontalJoinWith(worldIn, pos, left, state)) {
			return left;
		}

		EnumFacing right = facing.rotateYCCW();
		return this.canCreateHorizontalJoinWith(worldIn, pos, right, state) ? right : null;
	}

	private boolean canMaintainHorizontalJoinWith(World worldIn, BlockPos pos, EnumFacing direction,
			IBlockState state) {
		if (!this.canUseHorizontalJoin(worldIn, pos, direction, state)) {
			return false;
		}

		IBlockState neighborState = worldIn.getBlockState(pos.offset(direction));
		return this.getCurrentJoinDirection(neighborState) == direction.getOpposite();
	}

	private boolean canCreateHorizontalJoinWith(World worldIn, BlockPos pos, EnumFacing direction,
			IBlockState state) {
		if (!this.canUseHorizontalJoin(worldIn, pos, direction, state)) {
			return false;
		}

		IBlockState neighborState = worldIn.getBlockState(pos.offset(direction));
		return state.getValue(TYPE) == CabinetType.SINGLE
			&& neighborState.getValue(TYPE) == CabinetType.SINGLE;
	}

	private boolean canUseHorizontalJoin(World worldIn, BlockPos pos, EnumFacing direction, IBlockState state) {
		if (direction == EnumFacing.UP || direction == EnumFacing.DOWN) {
			return false;
		}

		if (!this.isSameJoinFamily(worldIn, pos, direction, state.getValue(FACING))) {
			return false;
		}

		if (this.isConnectionBlocked(worldIn, pos, direction)
				|| this.isConnectionBlocked(worldIn, pos.offset(direction), direction.getOpposite())) {
			return false;
		}

		IBlockState neighborState = worldIn.getBlockState(pos.offset(direction));

		return this.findVerticalJoinDirection(worldIn, pos, state) == null
			&& this.findVerticalJoinDirection(worldIn, pos.offset(direction), neighborState) == null;
	}

	private void setHorizontalJoin(World worldIn, BlockPos pos, IBlockState state, EnumFacing joinDirection) {
		BlockPos neighborPos = pos.offset(joinDirection);
		IBlockState neighborState = worldIn.getBlockState(neighborPos);
		this.updatingCabinetJoin = true;

		try {
			worldIn.setBlockState(pos,
				state.withProperty(TYPE, this.getTypeForJoinDirection(state.getValue(FACING), joinDirection)), 3);
			worldIn.setBlockState(neighborPos, neighborState.withProperty(TYPE,
				this.getTypeForJoinDirection(state.getValue(FACING), joinDirection.getOpposite())), 3);
		} finally {
			this.updatingCabinetJoin = false;
		}

		this.updateCabinetAndNeighbors(worldIn, pos);
	}

	private boolean tryCreateVerticalJoin(World worldIn, BlockPos pos, IBlockState state) {
		if (!this.getContainerDefinition().pairsVertically()) return false;
		if (state.getBlock() != this || state.getValue(TYPE) != CabinetType.SINGLE) {
			return false;
		}

		EnumFacing joinDirection = this.canCreateVerticalJoinWith(worldIn, pos, EnumFacing.DOWN, state)
			? EnumFacing.DOWN : null;

		if (joinDirection == null && this.canCreateVerticalJoinWith(worldIn, pos, EnumFacing.UP, state)) {
			joinDirection = EnumFacing.UP;
		}

		if (joinDirection == null) {
			return false;
		}

		this.setVerticalJoin(worldIn, pos, joinDirection);
		return true;
	}

	private boolean canCreateVerticalJoinWith(IBlockAccess worldIn, BlockPos pos, EnumFacing direction,
			IBlockState state) {
		if (direction != EnumFacing.UP && direction != EnumFacing.DOWN) {
			return false;
		}
		if (state.getBlock() != this || state.getValue(TYPE) != CabinetType.SINGLE) {
			return false;
		}
		if (!this.isSameJoinFamily(worldIn, pos, direction, state.getValue(FACING))) {
			return false;
		}
		if (this.isConnectionBlocked(worldIn, pos, direction)
				|| this.isConnectionBlocked(worldIn, pos.offset(direction), direction.getOpposite())) {
			return false;
		}

		CabinetTile cabinet = this.getCabinetEntity(worldIn, pos);
		CabinetTile neighbor = this.getCabinetEntity(worldIn, pos.offset(direction));
		IBlockState neighborState = worldIn.getBlockState(pos.offset(direction));

		if (cabinet == null || neighbor == null || cabinet.getVerticalJoinDirection() != null
				|| neighbor.getVerticalJoinDirection() != null || neighborState.getValue(TYPE) != CabinetType.SINGLE) {
			return false;
		}

		BlockPos lowerPos = direction == EnumFacing.UP ? pos : pos.down();
		return !this.isSameJoinFamily(worldIn, lowerPos, EnumFacing.DOWN, state.getValue(FACING));
	}

	private void setVerticalJoin(World worldIn, BlockPos pos, EnumFacing joinDirection) {
		this.setVerticalJoinDirection(worldIn, pos, joinDirection);
		this.setVerticalJoinDirection(worldIn, pos.offset(joinDirection), joinDirection.getOpposite());
		worldIn.notifyBlockUpdate(pos, worldIn.getBlockState(pos), worldIn.getBlockState(pos), 3);
		worldIn.notifyBlockUpdate(pos.offset(joinDirection), worldIn.getBlockState(pos.offset(joinDirection)),
			worldIn.getBlockState(pos.offset(joinDirection)), 3);
	}

	private EnumFacing findVerticalJoinDirection(IBlockAccess worldIn, BlockPos pos, IBlockState state) {
		return this.getValidatedVerticalJoinDirection(worldIn, pos, state);
	}

	private EnumFacing getValidatedVerticalJoinDirection(IBlockAccess worldIn, BlockPos pos, IBlockState state) {
		CabinetTile cabinet = this.getCabinetEntity(worldIn, pos);
		EnumFacing direction = cabinet == null ? null : cabinet.getVerticalJoinDirection();

		if (direction != EnumFacing.UP && direction != EnumFacing.DOWN) {
			return null;
		}

		return this.canMaintainVerticalJoinWith(worldIn, pos, direction, state) ? direction : null;
	}

	private VerticalCabinetType getVerticalType(IBlockAccess worldIn, BlockPos pos, IBlockState state) {
		EnumFacing direction = this.getValidatedVerticalJoinDirection(worldIn, pos, state);

		if (direction == EnumFacing.DOWN) {
			return VerticalCabinetType.UPPER;
		}
		if (direction == EnumFacing.UP) {
			return VerticalCabinetType.LOWER;
		}

		return VerticalCabinetType.SINGLE;
	}

	private boolean canMaintainVerticalJoinWith(IBlockAccess worldIn, BlockPos pos, EnumFacing direction,
			IBlockState state) {
		if (direction != EnumFacing.UP && direction != EnumFacing.DOWN) {
			return false;
		}
		if (state.getBlock() != this || state.getValue(TYPE) != CabinetType.SINGLE) {
			return false;
		}
		if (!this.isSameJoinFamily(worldIn, pos, direction, state.getValue(FACING))) {
			return false;
		}
		if (this.isConnectionBlocked(worldIn, pos, direction)
				|| this.isConnectionBlocked(worldIn, pos.offset(direction), direction.getOpposite())) {
			return false;
		}

		CabinetTile neighbor = this.getCabinetEntity(worldIn, pos.offset(direction));
		IBlockState neighborState = worldIn.getBlockState(pos.offset(direction));
		return neighbor != null && neighborState.getValue(TYPE) == CabinetType.SINGLE
			&& neighbor.getVerticalJoinDirection() == direction.getOpposite();
	}

	private boolean isSameJoinFamily(IBlockAccess worldIn, BlockPos pos, EnumFacing direction, EnumFacing facing) {
		IBlockState neighborState = worldIn.getBlockState(pos.offset(direction));
		return neighborState.getBlock() == this && neighborState.getValue(FACING) == facing;
	}

	private CabinetType getTypeForJoinDirection(EnumFacing facing, EnumFacing joinDirection) {
		return joinDirection == facing.rotateY() ? CabinetType.RIGHT : CabinetType.LEFT;
	}

	private EnumFacing getCurrentJoinDirection(IBlockState state) {
		CabinetType type = state.getValue(TYPE);
		EnumFacing facing = state.getValue(FACING);

		if (type == CabinetType.LEFT) {
			return facing.rotateYCCW();
		}
		if (type == CabinetType.RIGHT) {
			return facing.rotateY();
		}

		return null;
	}

	private boolean isConnectionBlocked(IBlockAccess worldIn, BlockPos pos, EnumFacing direction) {
		TileEntity tileEntity = worldIn.getTileEntity(pos);

		return tileEntity instanceof CabinetTile
			&& ((CabinetTile)tileEntity).isConnectionBlocked(direction);
	}

	private void setConnectionBlocked(World worldIn, BlockPos pos, EnumFacing direction, boolean blocked) {
		CabinetTile cabinet = this.getCabinetEntity(worldIn, pos);

		if (cabinet != null) {
			cabinet.setConnectionBlocked(direction, blocked);
		}
	}

	private void setVerticalJoinDirection(World worldIn, BlockPos pos, EnumFacing direction) {
		CabinetTile cabinet = this.getCabinetEntity(worldIn, pos);

		if (cabinet != null) {
			cabinet.setVerticalJoinDirection(direction);
		}
	}

	private void clearInvalidVerticalJoin(World worldIn, BlockPos pos, IBlockState state) {
		CabinetTile cabinet = this.getCabinetEntity(worldIn, pos);

		if (cabinet == null || cabinet.getVerticalJoinDirection() == null
				|| this.getValidatedVerticalJoinDirection(worldIn, pos, state) != null) {
			return;
		}

		EnumFacing direction = cabinet.getVerticalJoinDirection();
		cabinet.setVerticalJoinDirection(null);

		CabinetTile neighbor = this.getCabinetEntity(worldIn, pos.offset(direction));

		if (neighbor != null && neighbor.getVerticalJoinDirection() == direction.getOpposite()) {
			neighbor.setVerticalJoinDirection(null);
		}
	}

	private void clearOrphanedBlockedConnections(World worldIn, BlockPos pos) {
		TileEntity tileEntity = worldIn.getTileEntity(pos);

		if (!(tileEntity instanceof CabinetTile)) {
			return;
		}

		CabinetTile cabinet = (CabinetTile)tileEntity;
		IBlockState state = worldIn.getBlockState(pos);

		for (EnumFacing direction : EnumFacing.values()) {
			if (cabinet.isConnectionBlocked(direction)
					&& !this.isSameJoinFamily(worldIn, pos, direction, state.getValue(FACING))) {
				cabinet.setConnectionBlocked(direction, false);
			}
		}
	}

	private CabinetTile getCabinetEntity(IBlockAccess worldIn, BlockPos pos) {
		TileEntity tileEntity = worldIn.getTileEntity(pos);
		return tileEntity instanceof CabinetTile ? (CabinetTile)tileEntity : null;
	}

	@Override
	public boolean hasTileEntity(IBlockState state) {
		return true;
	}

	@Override
	public abstract TileEntity createTileEntity(World world, IBlockState state);

	@Override
	public boolean eventReceived(IBlockState state, World worldIn, BlockPos pos, int id, int param) {
		super.eventReceived(state, worldIn, pos, id, param);
		TileEntity tileEntity = worldIn.getTileEntity(pos);
		return tileEntity != null && tileEntity.receiveClientEvent(id, param);
	}

	@Override
	public void breakBlock(World worldIn, BlockPos pos, IBlockState state) {
		if (!worldIn.isRemote) {
			TileEntity tileEntity = worldIn.getTileEntity(pos);

			if (tileEntity instanceof CabinetTile) {
				CabinetTile cabinet = (CabinetTile)tileEntity;
				SurfaceDisplayBlocker.dropItems(worldIn, pos, cabinet);
				InventoryHelper.dropInventoryItems(worldIn, pos, cabinet);
				worldIn.updateComparatorOutputLevel(pos, this);
			}

			SurfaceDisplayBlocker.release(worldIn, pos);
		}

		super.breakBlock(worldIn, pos, state);

		if (!worldIn.isRemote) {
			for (EnumFacing facing : EnumFacing.values()) {
				BlockPos neighborPos = pos.offset(facing);
				IBlockState neighborState = worldIn.getBlockState(neighborPos);

				if (neighborState.getBlock() == this) {
					this.updateCabinetState(worldIn, neighborPos);
				}
			}
		}
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		List<ItemStack> drops = super.getDrops(world, pos, state, fortune);
		CabinetTile cabinet = this.getCabinetEntity(world, pos);
		if (cabinet != null && !drops.isEmpty()) {
			NBTTagCompound saved = cabinet.getUnresolvedItems();
			if (!saved.isEmpty()) {
				drops.get(0).setTagInfo("BlockEntityTag", saved);
			}
		}

		return drops;
	}

	@Override
	public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean willHarvest) {
		CabinetTile cabinet = this.getCabinetEntity(world, pos);
		if (willHarvest && cabinet != null && !cabinet.getUnresolvedItems().isEmpty()) {
			// Preserve the tile until the cabinet drop can carry unavailable stacks.
			return true;
		}

		return super.removedByPlayer(state, world, pos, player, willHarvest);
	}

	@Override
	public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, TileEntity tile, ItemStack tool) {
		super.harvestBlock(world, player, pos, state, tile, tool);
		if (world.getBlockState(pos).getBlock() == this) {
			world.setBlockToAir(pos);
		}
	}

	@Override
	public boolean isOpaqueCube(IBlockState state) {
		return false;
	}

	@Override
	public boolean isSideSolid(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
		return this.isFullCube(state) || side == EnumFacing.UP || side == state.getValue(FACING).getOpposite();
	}

	@Override
	public boolean hasComparatorInputOverride(IBlockState state) {
		return true;
	}

	@Override
	public int getComparatorInputOverride(IBlockState blockState, World worldIn, BlockPos pos) {
		ILockableContainer container = this.getLockableContainer(worldIn, pos);
		return container != null ? Container.calcRedstoneFromInventory(container) : 0;
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		EnumFacing facing = EnumFacing.byHorizontalIndex(meta & 3);
		int typeMeta = (meta >> 2) & 3;
		CabinetType type = typeMeta == 1 ? CabinetType.LEFT : (typeMeta == 2 ? CabinetType.RIGHT : CabinetType.SINGLE);
		return this.getDefaultState().withProperty(FACING, facing).withProperty(OPEN, Boolean.FALSE)
			.withProperty(TYPE, type);
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		int meta = state.getValue(FACING).getHorizontalIndex();
		CabinetType type = state.getValue(TYPE);

		if (type == CabinetType.LEFT) {
			meta |= 4;
		} else if (type == CabinetType.RIGHT) {
			meta |= 8;
		}

		return meta;
	}

	@Override
	public IBlockState getActualState(IBlockState state, IBlockAccess worldIn, BlockPos pos) {
		return state.withProperty(OPEN, Boolean.valueOf(this.isCabinetOpen(worldIn, pos)))
			.withProperty(VERTICAL, this.getVerticalType(worldIn, pos, state));
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, new IProperty[] { FACING, OPEN, TYPE, VERTICAL });
	}

	private boolean isCabinetOpen(IBlockAccess worldIn, BlockPos pos) {
		TileEntity tileEntity = worldIn.getTileEntity(pos);
		return tileEntity instanceof CabinetTile && ((CabinetTile)tileEntity).isVisuallyOpen();
	}

	@Override
	public IBlockState withRotation(IBlockState state, Rotation rot) {
		return state.withProperty(FACING, rot.rotate(state.getValue(FACING)));
	}

	@Override
	public IBlockState withMirror(IBlockState state, Mirror mirrorIn) {
		return state.withRotation(mirrorIn.toRotation(state.getValue(FACING)));
	}
}
