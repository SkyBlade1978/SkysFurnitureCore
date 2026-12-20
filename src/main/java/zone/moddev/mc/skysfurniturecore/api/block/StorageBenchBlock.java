package zone.moddev.mc.skysfurniturecore.api.block;

import java.util.Collections;
import java.util.List;

import zone.moddev.mc.skysfurniturecore.api.item.ItemBlockStorageBench;
import zone.moddev.mc.skysfurniturecore.api.seating.BenchType;
import zone.moddev.mc.skysfurniturecore.api.seating.ChairBlock;
import zone.moddev.mc.skysfurniturecore.api.seating.FurnitureSeat;
import zone.moddev.mc.skysfurniturecore.api.seating.SeatDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.ContainerDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageBenchTile;
import zone.moddev.mc.skysfurniturecore.api.upholstery.PaddedBenchColourHelper;
import zone.moddev.mc.skysfurniturecore.api.upholstery.PaddedBenchColourProperty;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.property.ExtendedBlockState;
import net.minecraftforge.common.property.IUnlistedProperty;

/**
 * Seating over a storage inventory, optionally paired with one neighboring bench.
 */
public abstract class StorageBenchBlock extends ChairBlock {
	/**
	 * Metadata flag for the upholstered bench variant.
	 */
	public static final PropertyBool PADDED = PropertyBool.create("padded");
	/**
	 * Derived single/left/right role used by the storage-bench model.
	 */
	public static final PropertyEnum<BenchType> TYPE = PropertyEnum.create("type", BenchType.class, type -> type != BenchType.MIDDLE);

	/**
	 * Creates an unpadded, unpaired storage bench.
	 * @param material Minecraft block material
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 */
	public StorageBenchBlock(Material material, float resistance, float hardness) {
		super(material, resistance, hardness);
		this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.SOUTH)
			.withProperty(PADDED, false).withProperty(TYPE, BenchType.SINGLE));
	}

	/**
	 * Defines storage capacity, title and horizontal pairing policy.
	 * @return container definition
	 */
	public abstract ContainerDefinition getContainerDefinition();
	/**
	 * Defines seating height, entity creation and bench geometry.
	 * @return seat definition
	 */
	public abstract SeatDefinition getSeatDefinition();

	@Override
	protected BlockStateContainer createBlockState() {
		return new ExtendedBlockState(this, new IProperty<?>[] { FACING, PADDED, TYPE },
			new IUnlistedProperty<?>[] { PaddedBenchColourProperty.COLOUR });
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY,
			float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		ItemStack stack = placer.getHeldItem(hand);
		EnumFacing front = placer == null ? EnumFacing.SOUTH : placer.getHorizontalFacing().getOpposite();
		return this.getDefaultState().withProperty(FACING, front).withProperty(PADDED, ItemBlockStorageBench.isPadded(stack));
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		return this.getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)).withProperty(PADDED, (meta & 4) != 0);
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return state.getValue(FACING).getHorizontalIndex() | (state.getValue(PADDED) ? 4 : 0);
	}

	@Override
	public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
		StorageBenchTile bench = getBench(world, pos);
		StorageBenchTile partner = getPartner(world, pos, state, bench);
		return state.withProperty(TYPE, partner == null ? BenchType.SINGLE : bench.getPair());
	}

	@Override
	public IBlockState getExtendedState(IBlockState state, IBlockAccess world, BlockPos pos) {
		return state.getValue(PADDED) ? PaddedBenchColourHelper.withRenderColour(state, world, pos) : state;
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
			EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
		if (player.isSneaking()) {
			return false;
		}

		if (side == state.getValue(FACING) && hitY >= this.getContainerDefinition().getAccessBounds().minY && hitY < this.getContainerDefinition().getAccessBounds().maxY) {
			if (!world.isRemote) {
				StorageBenchTile bench = getBench(world, pos);
				if (bench != null) {
					player.displayGUIChest(bench.getAccessibleInventory());
				}
			}
			return true;
		}

		if (side == EnumFacing.UP || side.getAxis().isHorizontal() && hitY >= this.getContainerDefinition().getAccessBounds().maxY) {
			if (!world.isRemote && !player.isRiding()) {
				this.sit(world, pos, state, player);
			}
			return true;
		}

		return false;
	}

	private void sit(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
		for (FurnitureSeat seat : world.getEntitiesWithinAABB(FurnitureSeat.class, new AxisAlignedBB(pos))) {
			if (!seat.isAt(pos)) {
				continue;
			}
			if (!seat.isBeingRidden()) {
				player.startRiding(seat);
			}
			return;
		}

		double seatHeight = this.getSeatDefinition().getHeight(state.getValue(PADDED));
		FurnitureSeat seat = this.createSeat(world, pos, seatHeight);
		if (world.spawnEntity(seat)) {
			if (!player.startRiding(seat)) {
				seat.setDead();
			}
			world.updateComparatorOutputLevel(pos, this);
		}
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		AxisAlignedBB bounds = this.getSeatDefinition().getOutline(state.getValue(PADDED));
		BenchType type = this.getActualState(state, world, pos).getValue(TYPE);

		if (type == BenchType.SINGLE) {
			return bounds;
		}

		EnumFacing joined = connection(state.getValue(FACING), type);
		return bounds.union(bounds.offset(joined.getXOffset() * bounds.minX, 0, joined.getZOffset() * bounds.minZ));
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB filter,
			List<AxisAlignedBB> collisions, Entity entity, boolean isActualState) {
		if (!(entity instanceof FurnitureSeat)) {
			addCollisionBoxToList(pos, filter, collisions, this.getBoundingBox(state, world, pos));
		}
	}

	@Override
	public boolean hasTileEntity(IBlockState state) {
		return true;
	}

	@Override
	public abstract TileEntity createTileEntity(World world, IBlockState state);

	@Override
	public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
		if (world.isRemote) {
			return;
		}

		StorageBenchTile bench = getBench(world, pos);
		if (bench == null) {
			return;
		}

		if (state.getValue(PADDED) && ItemBlockStorageBench.isPadded(stack)) {
			bench.setColour(ItemBlockStorageBench.getColour(stack));
		}

		if (isAvailable(world, pos, state, bench) && !this.tryPair(world, pos, state, bench, BenchType.RIGHT)) {
			this.tryPair(world, pos, state, bench, BenchType.LEFT);
		}
	}

	private boolean tryPair(World world, BlockPos pos, IBlockState state, StorageBenchTile bench, BenchType type) {
		if (!this.getContainerDefinition().pairsHorizontally()) return false;
		BlockPos next = pos.offset(connection(state.getValue(FACING), type));
		if (!world.isBlockLoaded(next)) {
			return false;
		}

		IBlockState otherState = world.getBlockState(next);
		StorageBenchTile other = getBench(world, next);
		if (!matches(state, otherState, bench, other) || !isAvailable(world, next, otherState, other)) {
			return false;
		}

		bench.setPair(type);
		other.setPair(opposite(type));
		return true;
	}

	private static boolean isAvailable(World world, BlockPos pos, IBlockState state, StorageBenchTile bench) {
		BenchType type = bench.getPair();
		return type == BenchType.SINGLE || world.isBlockLoaded(pos.offset(connection(state.getValue(FACING), type)))
			&& getPartner(world, pos, state, bench) == null;
	}

	@Override
	public void neighborChanged(IBlockState state, World world, BlockPos pos, Block changed, BlockPos fromPos) {
		if (world.isRemote) {
			return;
		}

		StorageBenchTile bench = getBench(world, pos);
		if (bench != null && bench.getPair() != BenchType.SINGLE && isAvailable(world, pos, state, bench)) {
			bench.setPair(BenchType.SINGLE);
		}
	}

	/**
	 * Resolves a matching loaded partner with the complementary pair role.
	 * @param world containing block access
	 * @param pos current bench position
	 * @param state current bench state
	 * @param bench current bench tile
	 * @return matching partner, or null
	 */
	public static StorageBenchTile getPartner(IBlockAccess world, BlockPos pos, IBlockState state, StorageBenchTile bench) {
		if (!(state.getBlock() instanceof StorageBenchBlock) || !((StorageBenchBlock)state.getBlock()).getContainerDefinition().pairsHorizontally()
			|| bench == null || bench.getPair() == BenchType.SINGLE) {
			return null;
		}

		BlockPos next = pos.offset(connection(state.getValue(FACING), bench.getPair()));
		if (world instanceof World && !((World)world).isBlockLoaded(next)) {
			return null;
		}

		IBlockState otherState = world.getBlockState(next);
		StorageBenchTile other = getBench(world, next);
		return matches(state, otherState, bench, other) && other.getPair() == opposite(bench.getPair()) ? other : null;
	}

	private static boolean matches(IBlockState state, IBlockState otherState, StorageBenchTile bench, StorageBenchTile other) {
		return other != null && state.getBlock() == otherState.getBlock() && state.getValue(FACING) == otherState.getValue(FACING)
			&& state.getValue(PADDED).equals(otherState.getValue(PADDED)) && (!state.getValue(PADDED) || bench.getColour() == other.getColour());
	}

	private static EnumFacing connection(EnumFacing front, BenchType type) {
		return type == BenchType.LEFT ? front.rotateYCCW() : front.rotateY();
	}

	private static BenchType opposite(BenchType type) {
		return type == BenchType.LEFT ? BenchType.RIGHT : BenchType.LEFT;
	}

	@Override
	public ItemStack getPickBlock(IBlockState state, RayTraceResult hit, World world, BlockPos pos, EntityPlayer player) {
		return state.getValue(PADDED) ? ItemBlockStorageBench.paddedStack(this, PaddedBenchColourHelper.getColour(world, pos))
			: new ItemStack(this);
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		ItemStack drop = state.getValue(PADDED) ? ItemBlockStorageBench.paddedStack(this, PaddedBenchColourHelper.getColour(world, pos))
			: new ItemStack(this);
		StorageBenchTile bench = getBench(world, pos);
		if (bench != null) {
			NBTTagCompound raw = bench.getUnresolvedItems();
			if (!raw.isEmpty()) {
				drop.setTagInfo("BlockEntityTag", raw);
			}
		}
		return Collections.singletonList(drop);
	}

	@Override
	public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean willHarvest) {
		if (!world.isRemote && willHarvest) {
			this.onBlockHarvested(world, pos, state, player);
			return true;
		}
		return super.removedByPlayer(state, world, pos, player, willHarvest);
	}

	@Override
	public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, TileEntity tile, ItemStack tool) {
		try {
			super.harvestBlock(world, player, pos, state, tile, tool);
		} finally {
			if (world.getBlockState(pos).getBlock() == this) {
				world.setBlockToAir(pos);
			}
		}
	}

	@Override
	public void breakBlock(World world, BlockPos pos, IBlockState state) {
		StorageBenchTile bench = getBench(world, pos);
		if (!world.isRemote && bench != null) {
			StorageBenchTile partner = getPartner(world, pos, state, bench);
			if (partner != null) {
				partner.setPair(BenchType.SINGLE);
			}

			if (world.getGameRules().getBoolean("doTileDrops")) {
				InventoryHelper.dropInventoryItems(world, pos, bench.getInventory());
			}
		}
		super.breakBlock(world, pos, state);
	}

	private static StorageBenchTile getBench(IBlockAccess world, BlockPos pos) {
		TileEntity tile = world instanceof ChunkCache ? ((ChunkCache)world).getTileEntity(pos, Chunk.EnumCreateEntityType.CHECK)
			: world.getTileEntity(pos);
		return tile instanceof StorageBenchTile ? (StorageBenchTile)tile : null;
	}
}
