package zone.moddev.mc.skysfurniturecore.client.render;

import zone.moddev.mc.skysfurniturecore.api.block.ToolRackBlock;
import zone.moddev.mc.skysfurniturecore.api.storage.ToolRackTile;

import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;

/**
 * Client renderer fitting stored tools and shields into definition-owned wall-rack slots.
 */
public final class TileEntityToolRackRenderer extends TileEntitySpecialRenderer<ToolRackTile> {

	private final ShieldPlateRenderer shieldPlate = new ShieldPlateRenderer();

	@Override
	public void render(ToolRackTile rack, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
		IBlockState state = rack.getWorld().getBlockState(rack.getPos());
		if (!(state.getBlock() instanceof ToolRackBlock)) {
			return;
		}

		EnumFacing front = state.getValue(BlockHorizontal.FACING);
		GlStateManager.pushMatrix();
		try {
			GlStateManager.translate(x + 0.5D, y, z + 0.5D);
			GlStateManager.rotate(180 - front.getHorizontalAngle(), 0, 1, 0);
			GlStateManager.translate(-0.5D, 0, -0.5D);

			for (int slot = 0; slot < rack.getSlotCount(); slot++) {
				ItemStack tool = rack.getTool(slot);
				if (tool != null) {
					AxisAlignedBB bounds = ((ToolRackBlock)state.getBlock()).getToolBounds(slot, tool);
					if (tool.getItem() == Items.SHIELD) {
						this.renderShield(tool, bounds);
					} else {
						SurfaceDisplayRenderHelper.renderRackTool(tool, bounds);
					}
				}
			}
		} finally {
			GlStateManager.popMatrix();
		}
	}

	private void renderShield(ItemStack shield, AxisAlignedBB bounds) {
		double scale = (bounds.maxX - bounds.minX) * 16 / 12;
		GlStateManager.pushMatrix();
		try {
			// Vanilla's plate has its back one model pixel behind the origin.
			GlStateManager.translate((bounds.minX + bounds.maxX) / 2, (bounds.minY + bounds.maxY) / 2,
				bounds.maxZ + scale / 16);
			GlStateManager.rotate(180.0F, 0, 0, 1);
			GlStateManager.scale(scale, scale, scale);
			GlStateManager.color(1, 1, 1, 1);
			this.shieldPlate.render(shield);
		} finally {
			GlStateManager.popMatrix();
		}
	}
}
