package zone.moddev.mc.skysfurniturecore.api.lighting;

import java.util.List;
import javax.annotation.Nullable;

import com.google.common.collect.Lists;

import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Wall-supported holder with separate outline and click-target geometry for each facing.
 */
public abstract class WallLightMountBlock extends LightMountBlock {
	// Small physical holder bounds, matching the intended wall sconce footprint.

	// Slightly larger click target so right-clicks still land on the sconce reliably.

	/**
	 * Creates the wall form of an empty holder with content-owned appearance state.
	 * @param materialIn Minecraft material used for the block
	 * @param name legacy naming argument; registry and translation names are assigned separately by the content mod
	 * @param resistance stored blast-resistance value
	 * @param hardness stored mining-hardness value
	 */
	public WallLightMountBlock(Material materialIn, String name, float resistance, float hardness) {
		super(materialIn, name, resistance, hardness);
		this.setDefaultState(this.getLightAppearance().initial(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH)));
	}

	@Override
	public boolean isFullCube(IBlockState bs) {
		return false;
	}

	@Override
	public boolean isOpaqueCube(IBlockState bs) {
		return false;
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		return Lists.newArrayList(this.getLightAppearance().drop(this.getLightDefinition().get(LightDefinition.Link.HOLDER_ITEM), world, pos));
	}

	@Override
	public void neighborChanged(IBlockState state, World world, BlockPos pos, Block blockIn, BlockPos fromPos) {
		EnumFacing facing = state.getValue(FACING);
		BlockPos behind = pos.offset(facing.getOpposite());
		if (!world.getBlockState(behind).isSideSolid(world, behind, facing)) {
			if (!world.isRemote) {
				this.dropBlockAsItem(world, pos, state, 0);
			}
			world.setBlockToAir(pos);
		}
	}

	/**
	 * Gets the definition's outline rotated to the current horizontal facing.
	 * @param state current facing state
	 * @return block-local outline in block units
	 */
	protected AxisAlignedBB getShape(IBlockState state) {
		return this.getLightDefinition().getGeometry().get(state.getValue(HorizontalFurnitureBlock.FACING)).outline;
	}

	/**
	 * Gets the definition's click-target box rotated to this state's facing.
	 * @param state current block state
	 * @return block-local box in block units
	 */
	protected AxisAlignedBB getPickShape(IBlockState state) {
		return this.getLightDefinition().getGeometry().get(state.getValue(HorizontalFurnitureBlock.FACING)).clickTarget;
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		return this.getLightDefinition().getGeometry().get(state.getValue(HorizontalFurnitureBlock.FACING)).outline;
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB filter, List<AxisAlignedBB> boxes, Entity entity, boolean isActualState) {
		for (AxisAlignedBB box : this.getLightDefinition().getGeometry().get(state.getValue(HorizontalFurnitureBlock.FACING)).collision) {
			addCollisionBoxToList(pos, filter, boxes, box);
		}
	}

	@Override
	public AxisAlignedBB getSelectedBoundingBox(IBlockState state, World worldIn, BlockPos pos) {
		return getShape(state).offset(pos);
	}

	@Nullable
	@Override
	public RayTraceResult collisionRayTrace(IBlockState state, World worldIn, BlockPos pos, Vec3d start, Vec3d end) {
		return this.rayTrace(pos, start, end, getPickShape(state));
	}

	@Override
	protected Block getActiveVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.LIT);
	}

	@Override
	protected Block getInactiveVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.UNLIT);
	}

}
