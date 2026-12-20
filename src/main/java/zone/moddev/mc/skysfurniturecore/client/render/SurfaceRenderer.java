package zone.moddev.mc.skysfurniturecore.client.render;

import javax.vecmath.Matrix4f;

import org.apache.commons.lang3.tuple.Pair;
import org.lwjgl.opengl.GL11;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderItem;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting;

/** Shared client renderer, including vanilla item and block fallbacks. */
@SideOnly(Side.CLIENT)
public final class SurfaceRenderer {

	/**
	 * Default scale for generic block-item displays.
	 */
	public static final float BLOCK_ITEM_SCALE = 0.55F;
	/**
	 * Default scale for generic non-block item displays laid flat.
	 */
	public static final float FLAT_ITEM_SCALE = 0.5F;

	private SurfaceRenderer() { }

	/**
	 * Dispatches a displayed item to its registered client renderer or the generic fallback.
	 * @param stack displayed item
	 * @param context placement context
	 */
	public static void render(ItemStack stack, SurfaceRenderContext context) {
		if (stack == null || stack.getCount() <= 0) return;
		SurfaceRenderRegistry.Renderer renderer = getRenderer(stack);
		if (renderer == null) {
			renderDefault(stack, context);
		} else {
			renderer.render(stack, context);
		}
	}

	/**
	 * Resolves addon renderers before the shared bottle and known-item presentations.
	 * @param stack displayed item, or null
	 * @return specialised renderer, or null for the generic item/block fallback
	 */
	public static SurfaceRenderRegistry.Renderer getRenderer(ItemStack stack) {
		if (stack == null || stack.getCount() <= 0) return null;
		SurfaceRenderRegistry.Renderer registered = SurfaceRenderRegistry.get(stack);
		if (registered != null) return registered;
		if (SurfaceSetting.classify(stack) == SurfaceSetting.Category.BOTTLE) return SurfaceBottleRenderer.INSTANCE;
		return TileEntityShelvingUnitRenderer.surfaceRendererFor(stack);
	}

	/**
	 * Renders a block model above the physical surface or a non-block item flat on it.
	 * @param stack nonempty displayed item
	 * @param context placement context
	 */
	public static void renderDefault(ItemStack stack, SurfaceRenderContext context) {
		RenderItem renderItem = Minecraft.getMinecraft().getRenderItem();
		boolean blockItem = stack.getItem() instanceof ItemBlock;
		double itemY = blockItem
			? context.blockSurfaceY + blockItemLift(fixedPerspective(renderItem.getItemModelWithOverrides(stack, null, null)).getRight())
			: context.itemY;
		GlStateManager.pushMatrix();
		GlStateManager.translate(context.x + context.itemX, context.y + itemY, context.z + context.itemZ);
		GlStateManager.rotate(context.yaw, 0.0F, 1.0F, 0.0F);
		if (blockItem) {
			GlStateManager.scale(BLOCK_ITEM_SCALE, BLOCK_ITEM_SCALE, BLOCK_ITEM_SCALE);
		} else {
			GlStateManager.rotate(90.0F, 1.0F, 0.0F, 0.0F);
			GlStateManager.scale(FLAT_ITEM_SCALE, FLAT_ITEM_SCALE, FLAT_ITEM_SCALE);
		}
		renderItem.renderItem(stack, ItemCameraTransforms.TransformType.FIXED);
		GlStateManager.popMatrix();
	}

	/**
	 * Computes lift from the fixed model transform and generic block scale.
	 * @param fixedTransform fixed-perspective transform, or null
	 * @return lift above the surface in block units
	 */
	public static double blockItemLift(Matrix4f fixedTransform) {
		if (fixedTransform == null) return BLOCK_ITEM_SCALE * 0.5D;

		// RenderItem centres the unit block before applying its item perspective.
		// Use the transformed vertical extent to put its base on the surface.
		double halfHeight = (Math.abs(fixedTransform.m10) + Math.abs(fixedTransform.m11)
			+ Math.abs(fixedTransform.m12)) * 0.5D;
		return BLOCK_ITEM_SCALE * (halfHeight - fixedTransform.m13);
	}

	/**
	 * Resolves a model's FIXED perspective, including perspective-aware model overrides.
	 * @param model baked item model
	 * @return model and transform pair
	 */
	public static Pair<? extends IBakedModel, Matrix4f> fixedPerspective(IBakedModel model) {
		ItemCameraTransforms.TransformType fixed = ItemCameraTransforms.TransformType.FIXED;
		return model.handlePerspective(fixed);
	}

	/**
	 * Draws a baked item with temporary blending when its enchantment glint requires it.
	 * @param renderer client item renderer
	 * @param stack exact displayed item
	 * @param model baked model
	 */
	public static void renderBakedItem(RenderItem renderer, ItemStack stack, IBakedModel model) {
		// RenderItem's glint sets the blend function but relies on the caller to enable blending.
		boolean enableBlend = stack.hasEffect() && !GL11.glIsEnabled(GL11.GL_BLEND);
		if (enableBlend) {
			GlStateManager.enableBlend();
		}

		try {
			renderer.renderItem(stack, model);
		} finally {
			if (enableBlend) {
				GlStateManager.disableBlend();
			}
		}
	}
}
