package zone.moddev.mc.skysfurniturecore.client.render;

import zone.moddev.mc.skysfurniturecore.api.block.TableTile;
import zone.moddev.mc.skysfurniturecore.api.storage.WallShelfTile;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting.Slot;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSettingHost;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Client tile renderer for common surface hosts.
 * @param <T> tile type implementing the surface host contract
 */
@SideOnly(Side.CLIENT)
public final class SurfaceFurnitureRenderer<T extends TileEntity & SurfaceSettingHost>
		extends TileEntitySpecialRenderer<T> {
	private final double surfaceY;

	/**
	 * Creates a renderer using each host's own surface height.
	 */
	public SurfaceFurnitureRenderer() { this(Double.NaN); }

	/**
	 * Creates a renderer with an optional surface-height override.
	 * @param surfaceY block-local height in block units, or NaN to use the host
	 */
	public SurfaceFurnitureRenderer(double surfaceY) { this.surfaceY = surfaceY; }

	@Override
	public void render(T tile, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
		SurfaceSetting setting = tile.getSurfaceSetting();
		double height = Double.isNaN(this.surfaceY) ? tile.getSurfaceHeight() : this.surfaceY;
		if (tile instanceof TableTile) {
			ItemStack plant = ((TableTile)tile).getEmbeddedFlowerPotPlant();
			SurfaceDisplayRenderHelper.renderPottedPlant(plant, x, y, z, 0.5D, 0.5D, height);
		}
		if (tile instanceof WallShelfTile) {
			ShelfArrangementRenderer.render((WallShelfTile)tile, x, y, z);
		}
		for (Slot slot : Slot.values()) {
			ItemStack stack = setting.getItem(slot);
			if (stack == null) continue;
			float yaw = setting.getFacing(slot).getOpposite().getHorizontalAngle();
			SurfaceDisplayRenderHelper.renderSurfaceItem(stack,
				new SurfaceRenderContext(x, y, z, setting.getX(slot) + tile.getSurfaceOffsetX(), height + 0.04D,
					setting.getZ(slot) + tile.getSurfaceOffsetZ(), height, yaw, tile.getPos(), partialTicks));
		}
	}
}
