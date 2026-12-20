package zone.moddev.mc.skysfurniturecore.api.block;

import java.util.Objects;
import java.util.Random;

import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** A reusable lit/unlit lamp. A child supplies the shape, art and optional effects. */
public class LampBlock extends HorizontalFurnitureBlock {

	/**
	 * Saved lit/unlit state controlling light emission and client effects.
	 */
	public static final PropertyBool LIT = PropertyBool.create("lit");
	private final int brightness;
	private final AxisAlignedBB shape;
	private Mount mount = Mount.FREE;

	/**
	 * Support direction policy for a generic lamp.
	 */
	public enum Mount {
		/**
		 * Lamp requires no supporting face.
		 */
		FREE,

		/**
		 * Lamp requires support from below.
		 */
		FLOOR,

		/**
		 * Lamp requires horizontal wall support.
		 */
		WALL,

		/**
		 * Lamp requires support from above.
		 */
		CEILING
	}

	/**
	 * Creates an unlit lamp with a canonical outline and a fixed lit brightness.
	 * @param material Minecraft block material
	 * @param brightness lit light level from 0 to 15
	 * @param shape non-null north-oriented outline in block units
	 * @throws IllegalArgumentException if brightness is outside 0 to 15
	 */
	public LampBlock(Material material, int brightness, AxisAlignedBB shape) {
		super(material);
		if (brightness < 0 || brightness > 15) throw new IllegalArgumentException("Light level must be 0 to 15");
		this.brightness = brightness;
		this.shape = Objects.requireNonNull(shape);
		this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(LIT, false));
	}

	/** Configure the support required by this block before registering it. */
	public LampBlock withMount(Mount mount) {
		this.mount = Objects.requireNonNull(mount);
		return this;
	}

	/** The supporting face points from the support block toward the lamp. */
	public static boolean hasMountSupport(World world, BlockPos lamp, EnumFacing supportingFace) {
		BlockPos support = lamp.offset(supportingFace.getOpposite());
		IBlockState state = world.getBlockState(support);
		return state.isSideSolid(world, support, supportingFace) || supportingFace == EnumFacing.UP
			&& state.getBlock().canPlaceTorchOnTop(state, world, support);
	}

	@Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, LIT); }
	@Override public boolean isOpaqueCube(IBlockState state) { return false; }
	@Override public boolean isFullCube(IBlockState state) { return false; }

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		return rotateNorthBounds(this.shape, state.getValue(FACING));
	}

	@Override
	public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) {
		return state.getValue(LIT) ? this.brightness : 0;
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return state.getValue(FACING).getHorizontalIndex() | (state.getValue(LIT) ? 4 : 0);
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		return this.getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)).withProperty(LIT, (meta & 4) != 0);
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float x, float y,
			float z, int meta, EntityLivingBase placer, EnumHand hand) {
		EnumFacing facing = this.mount == Mount.WALL && side.getAxis().isHorizontal()
			? side : placer.getHorizontalFacing().getOpposite();
		return this.getDefaultState().withProperty(FACING, facing);
	}

	@Override
	public boolean canPlaceBlockOnSide(World world, BlockPos pos, EnumFacing side) {
		switch (this.mount) {
			case FLOOR: return hasMountSupport(world, pos, EnumFacing.UP);
			case CEILING: return hasMountSupport(world, pos, EnumFacing.DOWN);
			case WALL: return side.getAxis().isHorizontal() && hasMountSupport(world, pos, side);
			default: return super.canPlaceBlockOnSide(world, pos, side);
		}
	}

	@Override
	public void neighborChanged(IBlockState state, World world, BlockPos pos, Block changed, BlockPos fromPos) {
		if (this.mount == Mount.FREE || world.isRemote) return;
		EnumFacing supportingFace = this.mount == Mount.FLOOR ? EnumFacing.UP
			: this.mount == Mount.CEILING ? EnumFacing.DOWN : state.getValue(FACING);
		if (!hasMountSupport(world, pos, supportingFace)) {
			this.dropBlockAsItem(world, pos, state, 0);
			world.setBlockToAir(pos);
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random random) {
		if (state.getValue(LIT)) this.displayLitEffects(state, world, pos, random);
	}

	/**
	 * Client-only hook for particles or sounds while the lamp is lit. The default adds no effects.
	 * @param state current lamp state
	 * @param world client world
	 * @param pos lamp position
	 * @param random client display random source
	 */
	@SideOnly(Side.CLIENT)
	protected void displayLitEffects(IBlockState state, World world, BlockPos pos, Random random) { }

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
			EnumFacing side, float x, float y, float z) {
		ItemStack held = player.getHeldItem(hand);
		if (player.isSneaking() || !held.isEmpty()) return false;
		if (!world.isRemote) world.setBlockState(pos, state.withProperty(LIT, !state.getValue(LIT)), 3);
		return true;
	}
}
