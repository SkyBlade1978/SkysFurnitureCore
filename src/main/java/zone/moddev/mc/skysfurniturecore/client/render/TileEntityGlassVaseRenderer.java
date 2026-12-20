package zone.moddev.mc.skysfurniturecore.client.render;

import zone.moddev.mc.skysfurniturecore.api.block.FlowerContainerBlock;
import zone.moddev.mc.skysfurniturecore.api.block.FlowerContainerTile;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;

/**
 * Client tile renderer for the exact plant held in a placed flower vessel.
 */
public class TileEntityGlassVaseRenderer extends TileEntitySpecialRenderer<FlowerContainerTile> {
	@Override
	public void render(FlowerContainerTile te, double x, double y, double z, float partialTicks,
			int destroyStage, float alpha) {
		if (te.getPlant() != null) {
			if (te.getBlockType() instanceof FlowerContainerBlock) {
				GlassVaseRenderer.renderPlant(te.getPlant(), x + 0.5, y, z + 0.5, 0,
					((FlowerContainerBlock)te.getBlockType()).getFlowerContainerDefinition());
			}
		}
	}
}
