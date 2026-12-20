package zone.moddev.mc.skysfurniturecore.api.block;

import net.minecraft.util.EnumHand;
import zone.moddev.mc.skysfurniturecore.api.geometry.FurnitureBounds;
import zone.moddev.mc.skysfurniturecore.api.vessel.VesselDefinition;

import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Horizontally oriented vessel using its definition's body for rotated collision and item displays.
 */
public abstract class HorizontalVesselBlock extends StorageBarrelBlock {
	/**
	 * Horizontal front direction encoded in vessel metadata.
	 */
	public static final PropertyDirection FACING = BlockHorizontal.FACING;

	/**
	 * Creates a south-facing vessel from its definition.
	 * @param materialIn Minecraft block material
	 * @param name legacy naming argument; registration assigns names separately
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 * @param definition non-null shared furniture definition
	 */
	public HorizontalVesselBlock(Material materialIn, String name, float resistance, float hardness, VesselDefinition definition) {
		super(materialIn, name, resistance, hardness, definition);
		this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.SOUTH));
	}

	@Override
	public boolean supportsBulkStorage() {
		return false;
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY,
			float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		EnumFacing barrelFacing = placer == null ? EnumFacing.SOUTH : placer.getHorizontalFacing();
		return this.getDefaultState().withProperty(FACING, barrelFacing);
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		return this.getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3));
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return state.getValue(FACING).getHorizontalIndex();
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, new IProperty[] { FACING });
	}

	@Override
	public IBlockState withRotation(IBlockState state, Rotation rot) {
		return state.withProperty(FACING, rot.rotate((EnumFacing)state.getValue(FACING)));
	}

	@Override
	public IBlockState withMirror(IBlockState state, Mirror mirrorIn) {
		return state.withRotation(mirrorIn.toRotation((EnumFacing)state.getValue(FACING)));
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
		return this.getBox(state);
	}

	@Override
	public AxisAlignedBB getCollisionBoundingBox(IBlockState blockState, IBlockAccess worldIn, BlockPos pos) {
		return this.getBox(blockState);
	}

	/**
	 * Rotates the configured vessel body to the current facing.
	 * @param state facing state
	 * @return block-local bounds in block units
	 */
	protected AxisAlignedBB getBox(IBlockState state) {
		return FurnitureBounds.rotate(
			this.getVesselDefinition().getBody(), state.getValue(FACING));
	}
}
