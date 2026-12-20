package zone.moddev.mc.skysfurniturecore.api.block;

import java.util.ArrayList;
import java.util.List;

import zone.moddev.mc.skysfurniturecore.api.storage.DrawerDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.JoinedStorageTile;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageTile;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.Mirror;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Named storage with optional double-width access and independently derived vertical joins.
 * Sneak-placed units stay horizontally separate while retaining vertical connections.
 */
public abstract class JoinedStorageBlock extends StorageBlock {

	/**
	 * Derived horizontal storage join role.
	 */
	public static final PropertyEnum<Pair> PAIR = PropertyEnum.create("pair", Pair.class);
	/**
	 * Derived presence of a matching unit above.
	 */
	public static final PropertyBool ABOVE = PropertyBool.create("above");
	/**
	 * Derived presence of a matching unit below.
	 */
	public static final PropertyBool BELOW = PropertyBool.create("below");

	/**
	 * Creates an unpaired storage unit with no vertical neighbors.
	 * @param material Minecraft block material
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 */
	protected JoinedStorageBlock(Material material, float resistance, float hardness) {
		super(material, resistance, hardness);
		this.setDefaultState(this.getDefaultState().withProperty(PAIR, Pair.SINGLE)
			.withProperty(ABOVE, false).withProperty(BELOW, false));
	}

	@Override
	protected BlockStateContainer createBlockState() {
		List<IProperty<?>> properties = new ArrayList<>(super.createBlockState().getProperties());
		properties.add(PAIR);
		properties.add(ABOVE);
		properties.add(BELOW);
		return new BlockStateContainer(this, properties.toArray(new IProperty<?>[0]));
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		Pair pair = meta >> 2 == 1 ? Pair.LEFT : meta >> 2 == 2 ? Pair.RIGHT : Pair.SINGLE;
		return super.getStateFromMeta(meta).withProperty(PAIR, pair);
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return super.getMetaFromState(state) | state.getValue(PAIR).ordinal() << 2;
	}

	@Override
	public IBlockState withMirror(IBlockState state, Mirror mirror) {
		return mirror == Mirror.NONE ? state : state.withProperty(FACING, mirror.mirror(state.getValue(FACING)))
			.withProperty(PAIR, state.getValue(PAIR).opposite());
	}

	@Override
	public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
		if (!world.isRemote && state.getValue(PAIR) == Pair.SINGLE) {
			EnumFacing front = state.getValue(FACING);

			if (!this.tryPair(world, pos, state, front.rotateY(), Pair.RIGHT)) {
				this.tryPair(world, pos, state, front.rotateYCCW(), Pair.LEFT);
			}
		}
	}

	@Override
	public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
		super.onBlockPlacedBy(world, pos, state, placer, stack);
		if (world.isRemote || placer == null || !placer.isSneaking()) return;

		IBlockState placed = world.getBlockState(pos);
		BlockPos partner = this.getPartner(world, pos, placed);
		TileEntity tile = world.getTileEntity(pos);
		if (!(tile instanceof JoinedStorageTile)) return;

		((JoinedStorageTile)tile).setHorizontalJoinBlocked(true);
		// onBlockAdded runs before the placer is available, so undo any provisional pair.
		world.setBlockState(pos, placed.withProperty(PAIR, Pair.SINGLE), 3);
		if (partner != null) {
			world.setBlockState(partner, world.getBlockState(partner).withProperty(PAIR, Pair.SINGLE), 3);
		}
	}

	private static boolean isHorizontalJoinBlocked(IBlockAccess world, BlockPos pos) {
		TileEntity tile = world.getTileEntity(pos);
		return tile instanceof JoinedStorageTile && ((JoinedStorageTile)tile).isHorizontalJoinBlocked();
	}

	private boolean tryPair(World world, BlockPos pos, IBlockState state, EnumFacing direction, Pair side) {
		BlockPos next = pos.offset(direction);
		if (!world.isBlockLoaded(next)) {
			return false;
		}

		IBlockState neighbor = world.getBlockState(next);
		if (!matches(state, neighbor) || neighbor.getValue(PAIR) != Pair.SINGLE
				|| isHorizontalJoinBlocked(world, pos) || isHorizontalJoinBlocked(world, next)) {
			return false;
		}

		// Each block owns its own items. Only the shape and GUI depend on the pair.
		world.setBlockState(next, neighbor.withProperty(PAIR, side.opposite()), 2);
		world.setBlockState(pos, state.withProperty(PAIR, side), 2);
		return true;
	}

	@Override
	public void neighborChanged(IBlockState state, World world, BlockPos pos, Block changed, BlockPos fromPos) {
		BlockPos next = partnerPosition(pos, state);
		if (!world.isRemote && next != null && world.isBlockLoaded(next)
				&& this.getPartner(world, pos, state) == null) {
			world.setBlockState(pos, state.withProperty(PAIR, Pair.SINGLE), 2);
		}
	}

	private static boolean matches(IBlockState state, IBlockState other) {
		return other.getBlock() == state.getBlock() && other.getValue(FACING) == state.getValue(FACING);
	}

	private static BlockPos partnerPosition(BlockPos pos, IBlockState state) {
		EnumFacing front = state.getValue(FACING);

		switch (state.getValue(PAIR)) {
		case LEFT:
			return pos.offset(front.rotateYCCW());
		case RIGHT:
			return pos.offset(front.rotateY());
		default:
			return null;
		}
	}

	private BlockPos getPartner(IBlockAccess world, BlockPos pos, IBlockState state) {
		BlockPos next = partnerPosition(pos, state);
		if (next == null || world instanceof World && !((World)world).isBlockLoaded(next)) {
			return null;
		}

		IBlockState neighbor = world.getBlockState(next);
		return matches(state, neighbor) && neighbor.getValue(PAIR) == state.getValue(PAIR).opposite()
			&& !isHorizontalJoinBlocked(world, pos) && !isHorizontalJoinBlocked(world, next) ? next : null;
	}

	@Override
	public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
		return super.getActualState(state, world, pos)
			.withProperty(PAIR, this.getPartner(world, pos, state) == null ? Pair.SINGLE : state.getValue(PAIR))
			.withProperty(ABOVE, matches(state, world.getBlockState(pos.up())))
			.withProperty(BELOW, matches(state, world.getBlockState(pos.down())));
	}

	@Override
	protected IInventory getDrawerInventory(World world, BlockPos pos, IBlockState state,
			StorageTile tile, DrawerDefinition drawer) {
		BlockPos next = this.getPartner(world, pos, state);
		JoinedStorageTile partner = next != null && world.getTileEntity(next) instanceof JoinedStorageTile
			? (JoinedStorageTile)world.getTileEntity(next) : null;
		if (partner == null || !(tile instanceof JoinedStorageTile)) {
			return super.getDrawerInventory(world, pos, state, tile, drawer);
		}

		JoinedStorageTile unit = (JoinedStorageTile)tile;
		return state.getValue(PAIR) == Pair.LEFT ? unit.getWideDrawer(drawer.getKey(), partner)
			: partner.getWideDrawer(drawer.getKey(), unit);
	}

	@Override
	protected AxisAlignedBB[] getFrameBoxes(IBlockState state) {
		return new AxisAlignedBB[] {this.getStorageDefinition().getInteriorBounds()};
	}

	@Override
	protected AxisAlignedBB getDrawerBox(DrawerDefinition drawer, IBlockState state) {
		if (!state.getValue(drawer.getOpenProperty())) return null;
		AxisAlignedBB body = drawer.getBody(this.getStorageDefinition());
		Pair pair = state.getValue(PAIR);
		return new AxisAlignedBB(pair == Pair.RIGHT ? 0 : body.minX, body.minY,
			body.maxZ - drawer.getTravel(this.getStorageDefinition()), pair == Pair.LEFT ? 1 : body.maxX,
			body.maxY, body.maxZ);
	}

	@Override
	public boolean isFullCube(IBlockState state) {
		return this.getStorageDefinition().getInteriorBounds().equals(FULL_BLOCK_AABB);
	}

	@Override
	public boolean isSideSolid(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
		return this.isFullCube(state) || side == state.getValue(FACING).getOpposite();
	}

	/**
	 * Horizontal role in a maximum two-unit storage join.
	 */
	public enum Pair implements IStringSerializable {
		/**
		 * Unit without a horizontal partner.
		 */
		SINGLE,

		/**
		 * Left member of the storage pair.
		 */
		LEFT,

		/**
		 * Right member of the storage pair.
		 */
		RIGHT;

		Pair opposite() { return this == LEFT ? RIGHT : this == RIGHT ? LEFT : SINGLE; }

		@Override
		public String getName() { return this == LEFT ? "left" : this == RIGHT ? "right" : "single"; }
	}
}
