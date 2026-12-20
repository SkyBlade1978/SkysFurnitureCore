package zone.moddev.mc.skysfurniturecore.api.lighting;

import net.minecraft.util.EnumHand;
import java.util.List;

import com.google.common.collect.Lists;

import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfacePlacementPolicy;

import net.minecraft.block.BlockFalling;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Base for a small light that falls when unsupported; the content definition supplies geometry and linked forms.
 */
public abstract class FallingLampBlock extends BlockFalling {

	/**
	 * Creates a glass-sounding falling light and opts it into furniture surface placement.
	 * @param materialIn Minecraft material used for the block
	 * @param name legacy naming argument; registry and translation names are assigned separately by the content mod
	 * @param resistance stored blast-resistance value
	 * @param hardness stored mining-hardness value
	 */
	public FallingLampBlock(Material materialIn, String name, float resistance, float hardness) {
		super(materialIn);
		SurfacePlacementPolicy.register(this);
		this.setSoundType(SoundType.GLASS);
		this.blockResistance = resistance;
		this.blockHardness = hardness;

		this.setDefaultState(this.blockState.getBaseState().withProperty(HorizontalFurnitureBlock.FACING, EnumFacing.NORTH));
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		return this.getDefaultState().withProperty(HorizontalFurnitureBlock.FACING, EnumFacing.byHorizontalIndex(meta));
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return state.getValue(HorizontalFurnitureBlock.FACING).getHorizontalIndex();
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, new IProperty[]{HorizontalFurnitureBlock.FACING});
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		return this.getDefaultState().withProperty(HorizontalFurnitureBlock.FACING, placer.getHorizontalFacing());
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
	public boolean isFullCube(IBlockState state) {
		return false;
	}

	@Override
	public boolean isOpaqueCube(IBlockState state) {
		return false;
	}

	@Override
	public float getAmbientOcclusionLightValue(IBlockState state) {
		return 1.0F;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public BlockRenderLayer getRenderLayer() {
		return BlockRenderLayer.CUTOUT;
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		return Lists.newArrayList(new ItemStack(this.getLightDefinition().get(LightDefinition.Link.ITEM), 1));
	}

	/**
	 * @return this lamp variant's geometry, brightness and block relationships
	 */
	protected abstract LightDefinition getLightDefinition();

	/**
	 * @return variant persistence and drop policy; defaults to plain block appearance
	 */
	protected LightAppearance getLightAppearance() {
		return LightAppearance.PLAIN;
	}
}
