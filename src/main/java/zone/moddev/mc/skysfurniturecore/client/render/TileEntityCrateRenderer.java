package zone.moddev.mc.skysfurniturecore.client.render;

import zone.moddev.mc.skysfurniturecore.api.block.CrateBlock;
import zone.moddev.mc.skysfurniturecore.api.storage.CrateTile;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Client renderer for crate surface contents and fitted labels.
 */
@SideOnly(Side.CLIENT)
public final class TileEntityCrateRenderer extends TileEntitySpecialRenderer<CrateTile> {
	@Override
	public void render(CrateTile tile, double x, double y, double z, float ticks, int destroyStage, float alpha) {
		IBlockState state = tile.getWorld().getBlockState(tile.getPos());
		if (state.getBlock() instanceof CrateBlock && tile.getCrateLabel().getSign() != null) {
			EnumFacing face = state.getValue(CrateBlock.FACING);
			Vec3d anchor = ((CrateBlock)state.getBlock()).labelAnchor(face);
			FurnitureLabelRenderer.render(tile.getCrateLabel(), x + anchor.x, y + anchor.y, z + anchor.z,
				-face.getOpposite().getHorizontalAngle(), ((CrateBlock)state.getBlock()).getLabelScale());
		}
	}
}
