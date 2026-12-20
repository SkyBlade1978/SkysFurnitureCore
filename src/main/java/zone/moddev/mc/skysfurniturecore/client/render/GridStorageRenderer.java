package zone.moddev.mc.skysfurniturecore.client.render;

import zone.moddev.mc.skysfurniturecore.api.block.GridStorageBlock;
import zone.moddev.mc.skysfurniturecore.api.storage.GridStorageTile;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageCellDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageLayoutDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.StoragePanel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** One draw batch for the shared panel geometry; each texture repeats at its natural block scale. */
@SideOnly(Side.CLIENT)
public final class GridStorageRenderer extends TileEntitySpecialRenderer<GridStorageTile> {
	private static final int[] FORWARD = {0, 1, 2, 3};
	private static final int[] REVERSE = {0, 3, 2, 1};

	@Override
	public void render(GridStorageTile tile, double x, double y, double z, float ticks, int destroyStage, float alpha) {
		if (tile.getWorld() == null || !(tile.getBlockType() instanceof GridStorageBlock)) return;
		StorageLayoutDefinition layout = tile.getLayout();
		EnumFacing facing = tile.getWorld().getBlockState(tile.getPos()).getValue(GridStorageBlock.FACING);
		this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
		int light = tile.getWorld().getCombinedLight(tile.getPos().up(), 0);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 65535, light >> 16);
		GlStateManager.pushMatrix();
		try {
			GlStateManager.translate(x + 0.5, y, z + 0.5);
			float angle = facing == EnumFacing.NORTH ? 180 : facing == EnumFacing.EAST ? 90 : facing == EnumFacing.WEST ? -90 : 0;
			GlStateManager.rotate(angle, 0, 1, 0);
			GlStateManager.translate(-0.5, 0, -0.5);
			GlStateManager.disableLighting();
			GlStateManager.disableCull();
			GlStateManager.color(1, 1, 1, 1);
			BufferBuilder buffer = Tessellator.getInstance().getBuffer();
			buffer.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR_NORMAL);
			for (StoragePanel panel : layout.getFramePanels()) this.panel(buffer, layout, panel);
			for (StorageCellDefinition cell : layout.getCells()) {
				for (StoragePanel panel : layout.getCellPanels(cell.getKey(), tile.isDrawerOpen(cell.getKey()))) this.panel(buffer, layout, panel);
			}
			Tessellator.getInstance().draw();
		} finally {
			GlStateManager.enableCull();
			GlStateManager.enableLighting();
			GlStateManager.color(1, 1, 1, 1);
			GlStateManager.popMatrix();
		}
	}

	private void panel(BufferBuilder buffer, StorageLayoutDefinition layout, StoragePanel panel) {
		TextureAtlasSprite texture = Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(layout.getAppearance().getSprite(panel.texture).toString());
		AxisAlignedBB box = panel.box;
		for (EnumFacing face : EnumFacing.values()) {
			boolean horizontal = face.getAxis() == EnumFacing.Axis.Y;
			boolean acrossZ = face.getAxis() == EnumFacing.Axis.X;
			double u0 = acrossZ ? box.minZ : box.minX, u1 = acrossZ ? box.maxZ : box.maxX;
			double v0 = horizontal ? box.minZ : box.minY, v1 = horizontal ? box.maxZ : box.maxY;
			for (double u = u0; u < u1 - 0.000001; u += 1) {
				for (double v = v0; v < v1 - 0.000001; v += 1) {
					double endU = Math.min(u + 1, u1), endV = Math.min(v + 1, v1);
					boolean reverse = face == EnumFacing.DOWN || face == EnumFacing.SOUTH || face == EnumFacing.EAST;
					int[] corners = reverse ? REVERSE : FORWARD;
					for (int corner : corners) {
						double a = corner >= 2 ? endU : u;
						double b = corner == 1 || corner == 2 ? endV : v;
						double px = acrossZ ? face == EnumFacing.EAST ? box.maxX : box.minX : a;
						double py = horizontal ? face == EnumFacing.UP ? box.maxY : box.minY : b;
						double pz = horizontal ? b : acrossZ ? a : face == EnumFacing.SOUTH ? box.maxZ : box.minZ;
						int turn = panel.getQuarterTurn();
						float nx = turn == 0 ? face.getXOffset() : turn * face.getZOffset();
						float nz = turn == 0 ? face.getZOffset() : -turn * face.getXOffset();
						float shade = face == EnumFacing.UP ? 1 : face == EnumFacing.DOWN ? 0.55F : acrossZ ? 0.8F : 0.9F;
						buffer.pos(panel.transformX(px, pz), py, panel.transformZ(px, pz))
							.tex(texture.getInterpolatedU((a - u) * 16), texture.getInterpolatedV((b - v) * 16))
							.color(shade, shade, shade, 1).normal(nx, face.getYOffset(), nz).endVertex();
					}
				}
			}
		}
	}
}
