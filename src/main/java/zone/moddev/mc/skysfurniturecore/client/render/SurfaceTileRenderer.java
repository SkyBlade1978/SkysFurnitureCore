package zone.moddev.mc.skysfurniturecore.client.render;

import zone.moddev.mc.skysfurniturecore.api.block.SurfaceTile;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;

/**
 * Client renderer binding for the minimal standalone surface-host tile.
 */
public final class SurfaceTileRenderer extends TileEntitySpecialRenderer<SurfaceTile> {
	@Override
	public void render(SurfaceTile tile, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
		SurfaceSetting surface = tile.getSurfaceSetting();
		double height = tile.getSurfaceHeight();
		for (SurfaceSetting.Slot slot : SurfaceSetting.Slot.values()) {
			SurfaceRenderer.render(surface.getItem(slot), new SurfaceRenderContext(x, y, z, surface.getX(slot),
				height + 0.04D, surface.getZ(slot), height, surface.getFacing(slot).getOpposite().getHorizontalAngle(), tile.getPos(), partialTicks));
		}
	}
}
