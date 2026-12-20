package zone.moddev.mc.skysfurniturecore.api.lighting;

import java.util.List;
import java.util.Random;

import com.google.common.collect.Lists;

import zone.moddev.mc.skysfurniturecore.api.block.LampBlock;
import zone.moddev.mc.skysfurniturecore.api.block.LampBlock.Mount;
import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfacePlacementPolicy;
import zone.moddev.mc.skysfurniturecore.client.particle.LightEffectRegistry;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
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

/** A shaped, supported light whose content defines its mounts, interactions and linked states. */
public abstract class SupportedLightBlock extends HorizontalFurnitureBlock {

	/**
	 * Creates a supported standalone light and opts its block item into furniture surface placement.
	 * @param material Minecraft material used for the block
	 * @param resistance stored blast-resistance value
	 * @param hardness stored mining-hardness value
	 */
	protected SupportedLightBlock(Material material, float resistance, float hardness) {
		super(material);
		SurfacePlacementPolicy.register(this);
		this.blockResistance = resistance;
		this.blockHardness = hardness;
		this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
	}

	/**
	 * @return the content-owned support, geometry, brightness and interaction definition used by this block
	 */
	protected abstract LightDefinition getLightDefinition();

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, FACING);
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		return this.getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta));
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return state.getValue(FACING).getHorizontalIndex();
	}

	private boolean hasFloorPlacement() {
		// Linked wall forms retain the floor item's placement fallback when addressed directly.
		return this.getLightDefinition().getMount() == Mount.FLOOR
				|| this.getLightDefinition().getMount() == Mount.WALL && this.getLightDefinition().get(LightDefinition.Link.WALL) != null;
	}

	private Block wallVariant() {
		Block alternate = this.getLightDefinition().get(LightDefinition.Link.WALL);
		return alternate != null ? alternate : this.getLightDefinition().getMount() == Mount.WALL ? this : null;
	}

	@Override
	public boolean canPlaceBlockAt(World world, BlockPos pos) {
		Mount mount = this.getLightDefinition().getMount();

		if (mount == Mount.FREE || this.hasFloorPlacement() && LampBlock.hasMountSupport(world, pos, EnumFacing.UP)
				|| mount == Mount.CEILING && LampBlock.hasMountSupport(world, pos, EnumFacing.DOWN)) {
			return true;
		}

		if (this.wallVariant() != null) {
			for (EnumFacing side : EnumFacing.HORIZONTALS) {
				if (world.isSideSolid(pos.offset(side.getOpposite()), side, true)) {
					return true;
				}
			}
		}

		return false;
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		Block wall = this.wallVariant();

		if (wall != null && side.getAxis().isHorizontal() && world.isSideSolid(pos.offset(side.getOpposite()), side, true)) {
			return wall.getDefaultState().withProperty(FACING, side);
		}

		Mount mount = this.getLightDefinition().getMount();

		if (mount == Mount.FREE || this.hasFloorPlacement() && LampBlock.hasMountSupport(world, pos, EnumFacing.UP)
				|| mount == Mount.CEILING && LampBlock.hasMountSupport(world, pos, EnumFacing.DOWN)) {
			return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing());
		}

		return null;
	}

	private boolean hasSupport(World world, BlockPos pos, IBlockState state) {
		switch (this.getLightDefinition().getMount()) {
			case FLOOR :
				return LampBlock.hasMountSupport(world, pos, EnumFacing.UP);
			case CEILING :
				return LampBlock.hasMountSupport(world, pos, EnumFacing.DOWN);
			case WALL :
				return LampBlock.hasMountSupport(world, pos, state.getValue(FACING));
			default :
				return true;
		}
	}

	@Override
	public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
		super.onBlockAdded(world, pos, state);

		if (!world.isRemote && this.getLightDefinition().getPoweredTarget() != null) {
			this.neighborChanged(state, world, pos, this, pos);
		}
	}

	@Override
	public void neighborChanged(IBlockState state, World world, BlockPos pos, Block changed, BlockPos fromPos) {
		if (!this.hasSupport(world, pos, state)) {
			if (!world.isRemote) {
				this.dropBlockAsItem(world, pos, state, 0);
			}

			world.setBlockToAir(pos);
			return;
		}

		if (this.getLightDefinition().getPoweredTarget() != null && world.isBlockPowered(pos) && !world.isUpdateScheduled(pos, this)) {
			world.scheduleUpdate(pos, this, this.tickRate(world));
		}
	}

	@Override
	public int tickRate(World world) {
		return this.getLightDefinition().getPoweredTarget() == null ? super.tickRate(world) : this.getLightDefinition().getPowerDelayTicks();
	}

	@Override
	public void updateTick(World world, BlockPos pos, IBlockState state, Random random) {
		if (world.isBlockPowered(pos)) {
			this.changeVariant(world, pos, state, this.getLightDefinition().getPoweredTarget());
		}
	}

	private void changeVariant(World world, BlockPos pos, IBlockState state, LightDefinition.Link target) {
		Block variant = target == null ? null : this.getLightDefinition().get(target);

		if (variant != null) {
			world.setBlockState(pos, variant.getDefaultState().withProperty(FACING, state.getValue(FACING)), 3);
		}
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hitX, float hitY,
			float hitZ) {
		ItemStack held = player.getHeldItem(hand);
		LightDefinition.Use rule = this.getLightDefinition().getUse(held);

		if (rule == null) {
			return this.getLightDefinition().ignores(held);
		}

		if (!world.isRemote) {
			this.changeVariant(world, pos, state, rule.getTarget());

			if (!player.capabilities.isCreativeMode && rule.getToolDamage() > 0) {
				held.damageItem(rule.getToolDamage(), player);
			}
		}

		return true;
	}

	@Override
	public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) {
		return this.getLightDefinition().getBrightness();
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		return this.getLightDefinition().getGeometry().get(state.getValue(FACING)).outline;
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB filter, List<AxisAlignedBB> boxes, Entity entity, boolean isActualState) {
		for (AxisAlignedBB box : this.getLightDefinition().getGeometry().get(state.getValue(FACING)).collision) {
			addCollisionBoxToList(pos, filter, boxes, box);
		}
	}

	@Override
	public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
		return this.rayTrace(pos, start, end, this.getLightDefinition().getGeometry().get(state.getValue(FACING)).clickTarget);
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
	@SideOnly(Side.CLIENT)
	public BlockRenderLayer getRenderLayer() {
		return BlockRenderLayer.CUTOUT;
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		Block item = this.getLightDefinition().get(LightDefinition.Link.ITEM);
		return Lists.newArrayList(new ItemStack(item == null ? this : item));
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random random) {
		LightEffectRegistry.tick(this.getLightDefinition(), state, world, pos, random);
	}
}
