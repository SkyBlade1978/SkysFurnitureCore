package zone.moddev.mc.skysfurniturecore.api.lighting;

import java.util.List;
import java.util.Random;
import javax.annotation.Nullable;

import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;
import zone.moddev.mc.skysfurniturecore.client.particle.LightEffectRegistry;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

import net.minecraft.item.ItemStack;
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
 * Wall-supported removable source mount with guarded filled-item interactions.
 */
public abstract class WallSealedLightMountBlock extends WallRemovableLightMountBlock {

	/**
	 * Creates the wall form of a sealed-source holder.
	 * @param materialIn Minecraft material used for the block
	 * @param name legacy naming argument; registry and translation names are assigned separately by the content mod
	 * @param resistance stored blast-resistance value
	 * @param hardness stored mining-hardness value
	 */
	public WallSealedLightMountBlock(Material materialIn, String name, float resistance, float hardness) {
		super(materialIn, name, resistance, hardness);
	}

	/**
	 * Gets the definition's outline rotated to the current horizontal facing.
	 * @param state current facing state
	 * @return block-local outline in block units
	 */
	protected AxisAlignedBB getShape(IBlockState state) {
		return this.getLightDefinition().getGeometry().get(state.getValue(HorizontalFurnitureBlock.FACING)).outline;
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
		return this.rayTrace(pos, start, end, getShape(state));
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random random) {
		LightEffectRegistry.tick(this.getLightDefinition(), state, world, pos, random);
	}

	@Override
	public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, EnumFacing side, float hitX,
			float hitY, float hitZ) {
		ItemStack heldItem = playerIn.getHeldItem(hand);
		if (this.tryUseItem(worldIn, pos, state, playerIn, heldItem)) {
			return true;
		}

		if (tryTakeLightOut(worldIn, pos, state, playerIn, hand, heldItem)) {
			return true;
		}

		if (!heldItem.isEmpty() && isBlockedInteractionItem(heldItem)) {
			return true;
		}

		return false;
	}

	private boolean isBlockedInteractionItem(ItemStack heldItem) {
		return this.getLightDefinition().ignores(heldItem) || isBlockedFilledMountItem(heldItem);
	}

	@Override
	protected Block getContentBlock() {
		return this.getLightDefinition().get(LightDefinition.Link.CONTENT);
	}

	@Override
	protected Block getEmptyVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.EMPTY);
	}

	@Override
	protected Block getWallVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.WALL);
	}

}
