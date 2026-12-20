package zone.moddev.mc.skysfurniturecore.client.render;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Client-only registrations for addon-provided surface item visuals. */
public final class SurfaceRenderRegistry {

	/**
	 * Client-only renderer for an item displayed on furniture; common placement descriptors are registered separately.
	 */
	public interface Renderer {
		/**
		 * Draws the displayed stack in the surface context supplied by its host.
		 * @param stack displayed stack; must not be changed by rendering
		 * @param context placement transform and render information supplied by Core
		 */
		void render(ItemStack stack, SurfaceRenderContext context);
	}

	private static final Map<Item, Renderer> RENDERERS = new IdentityHashMap<>();
	private static boolean frozen;

	private SurfaceRenderRegistry() { }

	/**
	 * Registers one custom client renderer for an item before renderer registration is frozen.
	 * @param item non-null displayed item
	 * @param renderer non-null renderer; register from client setup only
	 * @throws IllegalStateException for null, duplicate or late registrations
	 */
	public static synchronized void register(Item item, Renderer renderer) {
		if (frozen || item == null || renderer == null || RENDERERS.containsKey(item)) {
			throw new IllegalStateException("Invalid or duplicate surface renderer registration");
		}
		RENDERERS.put(item, renderer);
	}

	/**
	 * Closes client renderer registration after addon setup.
	 */
	public static synchronized void freeze() { frozen = true; }

	/**
	 * Looks up the custom renderer for a displayed item.
	 * @param stack stack to inspect, which may be null or empty
	 * @return the registered renderer, or null so the caller can use its generic rendering fallback
	 */
	public static synchronized Renderer get(ItemStack stack) {
		return stack == null || stack.getCount() <= 0 ? null : RENDERERS.get(stack.getItem());
	}
}
