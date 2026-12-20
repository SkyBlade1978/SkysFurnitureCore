package zone.moddev.mc.skysfurniturecore.api.block;

import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSettingInteraction;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** A simple, single-board display host. Child mods supply the block model. */
public class SurfaceBlock extends Block {

	private final AxisAlignedBB bounds;

	/**
	 * Creates a minimal block with a fixed outline and surface storage.
	 * @param material Minecraft block material
	 * @param bounds fixed block-local outline in block units
	 */
	public SurfaceBlock(Material material, AxisAlignedBB bounds) {
		super(material);
		this.bounds = bounds;
	}

	@Override public boolean isOpaqueCube(IBlockState state) { return false; }
	@Override public boolean isFullCube(IBlockState state) { return false; }
	@Override public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return this.bounds; }
	@Override public boolean hasTileEntity(IBlockState state) { return true; }
	@Override public TileEntity createTileEntity(World world, IBlockState state) { return new SurfaceTile(); }

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
			EnumFacing side, float x, float y, float z) {
		ItemStack held = player.getHeldItem(hand);
		TileEntity tile = world.getTileEntity(pos);
		if (player.isSneaking() || !(tile instanceof SurfaceTile) || side != EnumFacing.UP) {
			return false;
		}
		return SurfaceSettingInteraction.handle((SurfaceTile)tile, player, hand, held, x, z, null, true)
			!= SurfaceSettingInteraction.Result.NOT_HANDLED;
	}

	@Override
	public void breakBlock(World world, BlockPos pos, IBlockState state) {
		TileEntity tile = world.getTileEntity(pos);
		if (!world.isRemote && tile instanceof SurfaceTile) {
			((SurfaceTile)tile).dropContents();
		}
		super.breakBlock(world, pos, state);
	}
}
