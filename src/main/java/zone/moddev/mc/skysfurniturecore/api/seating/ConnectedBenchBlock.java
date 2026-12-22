package zone.moddev.mc.skysfurniturecore.api.seating;

import net.minecraft.util.EnumHand;
import java.util.List;

import net.minecraft.block.material.Material;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;

/**
 * Bench seating with derived single/left/right connection roles and definition-driven joined geometry.
 */
public abstract class ConnectedBenchBlock extends ChairBlock {

	/**
	 * Join role stored in the upper two metadata bits; the lower two retain the facing.
	 */
	public static final PropertyEnum<BenchType> TYPE = PropertyEnum.<BenchType>create("type", BenchType.class);

	/**
	 * Creates a definition-driven connected bench.
	 * @param material Minecraft material
	 * @param resistance stored blast resistance
	 * @param hardness mining hardness
	 */
	public ConnectedBenchBlock(Material material, float resistance, float hardness) {
		super(material, resistance, hardness);
	}

	@Override
	protected AxisAlignedBB getSeatOutline(IBlockState state) {
		SeatFrameDefinition frame = this.getSeatDefinition().getFrame();
		return frame == null ? super.getSeatOutline(state) : frame.getOutline(state.getValue(TYPE), state.getValue(FACING));
	}

	@Override
	protected List<AxisAlignedBB> getSeatCollisions(IBlockState state) {
		SeatFrameDefinition frame = this.getSeatDefinition().getFrame();
		return frame == null ? super.getSeatCollisions(state) : frame.getCollisions(state.getValue(TYPE), state.getValue(FACING));
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY,
			float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		IBlockState stateForPlacement =  super.getStateForPlacement(world, pos, facing, hitX, hitY, hitZ, meta, placer, hand)
				.withProperty(FACING, placer.getHorizontalFacing())
				.withProperty(TYPE, BenchType.SINGLE);

		if (!placer.isSneaking()) {
			EnumFacing benchAxis = getBenchToJoinTo(placer.getHorizontalFacing(), world, pos);

			if (benchAxis != null) {
				IBlockState blockStateToJoinTo = world.getBlockState(pos.offset(benchAxis));

				if (blockStateToJoinTo.getBlock().getTranslationKey().equals(stateForPlacement.getBlock().getTranslationKey())) {
					EnumFacing benchFacing = getBenchToJoinToFacing(benchAxis, world, pos);

					boolean defaultFacing = true;

					if (getBenchType(blockStateToJoinTo) == BenchType.SINGLE) {

						if (benchFacing == EnumFacing.NORTH && benchAxis == EnumFacing.EAST) {
							benchFacing = Swivel.Rotate(benchAxis, Rotation.TwoSeventy);
							defaultFacing = false;
						}

						if (benchFacing == EnumFacing.EAST && benchAxis == EnumFacing.SOUTH) {
							benchFacing = Swivel.Rotate(benchAxis, Rotation.TwoSeventy);
							defaultFacing = false;
						}

						if (benchFacing == EnumFacing.SOUTH && benchAxis == EnumFacing.WEST) {
							benchFacing = Swivel.Rotate(benchAxis, Rotation.TwoSeventy);
							defaultFacing = false;
						}

						if (benchFacing == EnumFacing.WEST && benchAxis == EnumFacing.NORTH) {
							benchFacing = Swivel.Rotate(benchAxis, Rotation.TwoSeventy);
							defaultFacing = false;
						}

						if (defaultFacing)
							benchFacing = Swivel.Rotate(benchAxis, Rotation.Ninty);

					}

					stateForPlacement = traceBench2(benchAxis, world, pos, stateForPlacement, benchFacing);
				}
			}
		}

		return stateForPlacement;
	}

	/** A matching property name alone does not make a neighbouring block a seat. */
	protected boolean isCompatibleBench(IBlockState state) {
		return state != null && state.getBlock() instanceof ConnectedBenchBlock && state.getPropertyKeys().contains(TYPE);
	}

	private BenchType getBenchType(IBlockState state) {
		return isCompatibleBench(state) ? state.getValue(TYPE) : null;
	}

	private EnumFacing getBenchDirection(IBlockState state) {
		return isCompatibleBench(state) ? state.getValue(FACING) : null;
	}

	private int getOffset(EnumFacing direction, World world, BlockPos pos) {
		BenchType currentlyInspectedBenchType;
		IBlockState currentlyInspectedBenchState;
		String currentlyInspectedBlockName;

		int offset = 0;

		currentlyInspectedBenchState = world.getBlockState(pos.offset(direction));
		currentlyInspectedBenchType = getBenchType(currentlyInspectedBenchState);

		if (isBenchPiece(currentlyInspectedBenchType)) {
			EnumFacing blockFacing = Swivel.Rotate(getBenchDirection(currentlyInspectedBenchState), Rotation.Ninty ) ;
			String blockName = currentlyInspectedBenchState.getBlock().getTranslationKey();
			currentlyInspectedBlockName = blockName;

			while (isBenchPieceOnAxis(currentlyInspectedBenchType, direction, blockFacing, blockName, currentlyInspectedBlockName)) {
				offset++;

				currentlyInspectedBenchState = world.getBlockState(pos.offset(direction, offset + 1));
				currentlyInspectedBenchType = getBenchType(currentlyInspectedBenchState);
				currentlyInspectedBlockName = currentlyInspectedBenchState.getBlock().getTranslationKey();

				if (isBenchPiece(currentlyInspectedBenchType))
					blockFacing = Swivel.Rotate(getBenchDirection(currentlyInspectedBenchState), Rotation.Ninty ) ;
			}
		}
		return offset;
	}

	private IBlockState traceBench2(EnumFacing direction, World world, BlockPos pos, IBlockState blockState, EnumFacing benchFacing) {
		boolean invertLeftRight = false;

		if (benchFacing == EnumFacing.NORTH && direction == EnumFacing.EAST)
			invertLeftRight = true;

		if (benchFacing == EnumFacing.EAST && direction == EnumFacing.SOUTH)
			invertLeftRight = true;

		if (benchFacing == EnumFacing.SOUTH && direction == EnumFacing.WEST)
			invertLeftRight = true;

		if (benchFacing == EnumFacing.WEST && direction == EnumFacing.NORTH)
			invertLeftRight = true;

		BenchType left = BenchType.LEFT;
		BenchType right = BenchType.RIGHT;

		if (invertLeftRight) {
			left = BenchType.RIGHT;
			right = BenchType.LEFT;
		}

		IBlockState blockStateAtCurrentPos = blockState;

		BlockPos workingBlockPos = pos;

		int positiveOffset = getOffset(direction.getOpposite(), world, pos);
		int negativeOffset = getOffset(direction, world, pos);

		int workingPositiveOffset = positiveOffset;
		int workingNegativeOffset = negativeOffset;

		if (positiveOffset == 0 && negativeOffset == 0)
			return blockStateAtCurrentPos
					.withProperty(FACING, benchFacing)
					.withProperty(TYPE, BenchType.SINGLE);

		while (workingNegativeOffset > 0) {
			workingBlockPos = pos.offset(direction, workingNegativeOffset);

			if (workingNegativeOffset == negativeOffset)
				world.setBlockState(workingBlockPos, world.getBlockState(workingBlockPos)
						.withProperty(FACING, benchFacing)
						.withProperty(TYPE, left));
			else
				world.setBlockState(workingBlockPos, world.getBlockState(workingBlockPos)
						.withProperty(FACING, benchFacing)
						.withProperty(TYPE, BenchType.MIDDLE));

			workingNegativeOffset--;
		}

		if (negativeOffset > 0 && positiveOffset == 0)
			return blockStateAtCurrentPos
					.withProperty(FACING, benchFacing)
					.withProperty(TYPE, right);

		while (workingPositiveOffset > 0) {
			workingBlockPos = pos.offset(direction.getOpposite(), workingPositiveOffset);

			if (workingPositiveOffset == positiveOffset)
				world.setBlockState(workingBlockPos, world.getBlockState(workingBlockPos)
						.withProperty(FACING, benchFacing)
						.withProperty(TYPE, right));
			else
				world.setBlockState(workingBlockPos, world.getBlockState(workingBlockPos)
						.withProperty(FACING, benchFacing)
						.withProperty(TYPE, BenchType.MIDDLE));

			workingPositiveOffset--;
		}

		if (positiveOffset > 0 && negativeOffset == 0)
			return blockStateAtCurrentPos
					.withProperty(FACING, benchFacing)
					.withProperty(TYPE, left);

		return blockStateAtCurrentPos
				.withProperty(FACING, benchFacing)
				.withProperty(TYPE, BenchType.MIDDLE);
	}

	private boolean isBenchPiece(BenchType benchType) {
		return benchType == BenchType.SINGLE || benchType == BenchType.MIDDLE
				|| benchType == BenchType.LEFT || benchType == BenchType.RIGHT;
	}

	private boolean isBenchPieceOnAxis(BenchType benchType, EnumFacing benchAxis, EnumFacing blockAxis, String blockName, String currentBlockName) {
		if (!blockName.equals(currentBlockName))
			return false;

		if (benchType == BenchType.SINGLE)
			return true;

		if(benchType == BenchType.MIDDLE || benchType == BenchType.LEFT || benchType == BenchType.RIGHT) {
			if (benchAxis == blockAxis || benchAxis == blockAxis.getOpposite())
				return true;
		}

		return false;
	}

	private boolean isBenchEnd(EnumFacing facing, World world, BlockPos pos) {
		BenchType benchType = getBenchType(world.getBlockState(pos.offset(facing)));

		if (benchType == BenchType.LEFT || benchType == BenchType.RIGHT)
			return true;

		return false;
	}

	private boolean isBenchSingle(EnumFacing facing, World world, BlockPos pos) {
		BenchType benchType = getBenchType(world.getBlockState(pos.offset(facing)));

		if (benchType == BenchType.SINGLE)
			return true;

		return false;
	}

	private EnumFacing getBenchToJoinToFacing(EnumFacing benchDirection, World world, BlockPos pos) {
		return getBenchDirection(world.getBlockState(pos.offset(benchDirection)));
	}

	private EnumFacing getBenchToJoinTo(EnumFacing playerFacing, World world, BlockPos pos) {
		// When several benches are nearby, try the player's chosen direction
		// first so the new segment joins the intended run.
		if (isBenchEnd(playerFacing, world, pos) || isBenchSingle(playerFacing, world, pos)) {
			if (isBenchSingle(playerFacing, world, pos))
				return playerFacing;

			EnumFacing targetFace = getBenchDirection(world.getBlockState(pos.offset(playerFacing)));

			if (targetFace == null)
				return null;

			targetFace = Swivel.Rotate(targetFace, Rotation.Ninty);

			if (isBenchEnd(playerFacing, world, pos) && (targetFace == playerFacing || targetFace == playerFacing.getOpposite()))
				return playerFacing;
		}

		for (EnumFacing face : EnumFacing.HORIZONTALS) {
			if (isBenchSingle(face, world, pos))
				return face;

			if (isBenchEnd(face, world, pos)) {
				EnumFacing targetFace = getBenchDirection(world.getBlockState(pos.offset(face)));

				if (targetFace == null)
					return null;

				targetFace = Swivel.Rotate(targetFace, Rotation.Ninty);

				if ((targetFace == face || targetFace == face.getOpposite()))
					return face;
			}
		}

		return null;
	}

	@Override
	public IBlockState getStateFromMeta(int meta)
	{
		BenchType benchType = BenchType.SINGLE;

		if ( meta > 3 && meta < 8) {
			benchType = BenchType.MIDDLE;
			meta -= 4;
		}

		if (meta > 7 && meta < 12) {
			benchType = BenchType.LEFT;
			meta -= 8;
		}

		if (meta > 11) {
			benchType = BenchType.RIGHT;
			meta -= 12;
		}

		return this.getDefaultState()
				.withProperty(TYPE, benchType)
				.withProperty(FACING, EnumFacing.byHorizontalIndex(meta));
	}

	@Override
	public int getMetaFromState(IBlockState state)
	{
		int i = state.getValue(FACING).getHorizontalIndex();

		if (state.getValue(TYPE) == BenchType.MIDDLE)
			i += 4;

		if (state.getValue(TYPE) == BenchType.LEFT)
			i += 8;

		if (state.getValue(TYPE) == BenchType.RIGHT)
			i += 12;

		return i;
	}

	@Override
	public void neighborChanged(IBlockState state, World world, BlockPos pos, Block neighbor, BlockPos fromPos) {
		super.neighborChanged(state, world, pos, neighbor, fromPos);
		this.refreshConnections(world, pos);
	}

	/**
	 * Repairs an existing run after a neighbor changes or its saved tiles finish loading. Single benches remain unjoined, including sneak-placed sections.
	 * @param world server world containing the bench
	 * @param pos loaded bench position; unloaded neighbors are left alone
	 */
	public void refreshConnections(World world, BlockPos pos) {
		if (world.isRemote || !world.isBlockLoaded(pos)) return;

		IBlockState state = world.getBlockState(pos);
		if (state.getBlock() != this || state.getValue(TYPE) == BenchType.SINGLE) return;

		EnumFacing facing = state.getValue(FACING);
		BlockPos left = pos.offset(facing.rotateYCCW());
		BlockPos right = pos.offset(facing.rotateY());
		if (!world.isBlockLoaded(left) || !world.isBlockLoaded(right)) return;

		boolean joinsLeft = this.isJoinedNeighbor(world.getBlockState(left), facing);
		boolean joinsRight = this.isJoinedNeighbor(world.getBlockState(right), facing);
		BenchType type = joinsLeft ? (joinsRight ? BenchType.MIDDLE : BenchType.RIGHT)
			: (joinsRight ? BenchType.LEFT : BenchType.SINGLE);

		if (type != state.getValue(TYPE)) {
			world.setBlockState(pos, state.withProperty(TYPE, type), 3);
		}
	}

	private boolean isJoinedNeighbor(IBlockState state, EnumFacing facing) {
		return state.getBlock() == this && state.getValue(FACING) == facing && state.getValue(TYPE) != BenchType.SINGLE;
	}

	@Override
	protected BlockStateContainer createBlockState()
	{
		return new BlockStateContainer(this, new IProperty[] { FACING, TYPE });
	}

}
