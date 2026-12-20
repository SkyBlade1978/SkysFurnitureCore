package zone.moddev.mc.skysfurniturecore.client.render;

import org.lwjgl.opengl.GL11;

import zone.moddev.mc.skysfurniturecore.api.surface.FlowerContainerDefinition;
import zone.moddev.mc.skysfurniturecore.api.surface.VasePlantHelper;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Client surface renderer using a vessel definition for glass geometry, stem shape and flower placement.
 */
@SideOnly(Side.CLIENT)
public final class GlassVaseRenderer implements SurfaceRenderRegistry.Renderer {

	private final FlowerContainerDefinition definition;

	private GlassVaseRenderer(FlowerContainerDefinition definition) { this.definition = definition; }

	/**
	 * Registers a definition-driven renderer for a flower-container item.
	 * @param item registered vessel item; null is ignored
	 * @param definition shared vessel and plant geometry
	 */
	public static void register(Item item, FlowerContainerDefinition definition) {

		if (item != null) {
			SurfaceRenderRegistry.register(item, new GlassVaseRenderer(definition));
		}
	}

	@Override
	public void render(ItemStack stack, SurfaceRenderContext context) {
		GlStateManager.pushMatrix();

		try {
			GlStateManager.translate(context.x + context.itemX, context.y + context.blockSurfaceY, context.z + context.itemZ);
			GlStateManager.rotate(context.yaw, 0, 1, 0);
			GlStateManager.scale(this.definition.getDisplayScale(), this.definition.getDisplayScale(), this.definition.getDisplayScale());

			// Draw the plant first because the glass writes to the depth buffer.
			renderPlant(VasePlantHelper.getPlant(stack), 0, 0, 0, 0, this.definition);

			GlStateManager.pushMatrix();
			try {
				GlStateManager.translate(0, 0.5D, 0);
				Minecraft.getMinecraft().getRenderItem().renderItem(stack, ItemCameraTransforms.TransformType.NONE);
			} finally {
				GlStateManager.popMatrix();
			}
		} finally {
			GlStateManager.popMatrix();
		}
	}

	/**
	 * Draws definition-owned stems and the plant model at a positioned vessel origin.
	 * @param plant plant item
	 * @param x render-space X in block units
	 * @param y render-space Y in block units
	 * @param z render-space Z in block units
	 * @param yaw vessel rotation in degrees
	 * @param definition stem and flower placement configuration
	 */
	public static void renderPlant(ItemStack plant, double x, double y, double z, float yaw, FlowerContainerDefinition definition) {
		if (plant == null || plant.getCount() <= 0) {
			return;
		}

		boolean lightingEnabled = GL11.glIsEnabled(GL11.GL_LIGHTING);
		GlStateManager.pushMatrix();

		try {
			GlStateManager.translate(x, y, z);
			GlStateManager.rotate(yaw, 0, 1, 0);
			GlStateManager.disableTexture2D();

			// These coloured cuboids have no normals for Minecraft's item lighting.
			GlStateManager.disableLighting();
			for (AxisAlignedBB stem : definition.getStems()) {
				stem(stem.minX, stem.minY, stem.minZ, stem.maxX, stem.maxY, stem.maxZ, definition.getStemColour());
			}

			if (lightingEnabled) {
				GlStateManager.enableLighting();
			}

			GlStateManager.enableTexture2D();
			GlStateManager.translate(0, definition.getFlowerHeight(), 0);
			GlStateManager.scale(definition.getPlantScale(), definition.getPlantScale(), definition.getPlantScale());
			Minecraft.getMinecraft().getRenderItem().renderItem(plant, ItemCameraTransforms.TransformType.FIXED);
		} finally {
			if (lightingEnabled) {
				GlStateManager.enableLighting();
			} else {
				GlStateManager.disableLighting();
			}

			GlStateManager.enableTexture2D();
			GlStateManager.popMatrix();
		}
	}

	private static void stem(double x0, double y0, double z0, double x1, double y1, double z1, int colour) {
		double[][] vertices = {
			{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0},
			{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}
		};
		int[][] faces = {
			{0, 3, 2, 1}, {4, 5, 6, 7}, {0, 4, 7, 3},
			{1, 2, 6, 5}, {0, 1, 5, 4}, {3, 7, 6, 2}
		};

		BufferBuilder buffer = Tessellator.getInstance().getBuffer();
		buffer.begin(7, DefaultVertexFormats.POSITION_COLOR);

		for (int[] face : faces) {
			for (int index : face) {
				double[] vertex = vertices[index];
				buffer.pos(vertex[0], vertex[1], vertex[2]).color(((colour >> 16) & 255) / 255F, ((colour >> 8) & 255) / 255F, (colour & 255) / 255F, 1.0F).endVertex();
			}
		}

		Tessellator.getInstance().draw();
	}
}
