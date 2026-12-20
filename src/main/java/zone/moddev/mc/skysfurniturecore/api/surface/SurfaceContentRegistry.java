package zone.moddev.mc.skysfurniturecore.api.surface;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting.Category;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;

/** Common-side description of an item displayed on furniture. */
public final class SurfaceContentRegistry {

	/**
	 * Common-side lookup of item shape and placement policy; it must not reference client renderer classes.
	 */
	public interface Provider {
		/**
		 * Describes one stack, including any metadata/NBT distinctions needed by the addon.
		 * @param stack non-empty stack to inspect without modifying it
		 * @return a descriptor, or null to let another fallback provider handle the item
		 */
		Descriptor describe(ItemStack stack);
	}

	/**
	 * Immutable shape, placement category and opt-in layouts for one displayed item variant; descriptor-copy methods leave the original unchanged.
	 */
	public static final class Descriptor {
		private final Category category;
		private final double width;
		private final double height;
		private final AxisAlignedBB bounds;
		private final ShelfLayout shelfLayout;
		private final boolean produceTray;
		private final boolean fittedShelfModel;
		private final double shelfHeightScale;

		/**
		 * Defines a square footprint centred on the placement point, with its bottom at the surface.
		 * @param category surface placement/quantity policy
		 * @param width footprint width and depth in block units, greater than zero and at most one
		 * @param height top height in block units, greater than zero and at most one
		 * @throws IllegalArgumentException for a null category or dimensions outside the supported range
		 */
		public Descriptor(Category category, double width, double height) {
			if (category == null || width <= 0.0D || width > 1.0D || height <= 0.0D || height > 1.0D) {
				throw new IllegalArgumentException("Invalid surface descriptor");
			}
			this.category = category;
			this.width = width;
			this.height = height;
			this.shelfLayout = ShelfLayout.NONE;
			this.produceTray = false;
			this.fittedShelfModel = false;
			this.shelfHeightScale = 1.0D;
			this.bounds = new AxisAlignedBB(-width / 2.0D, 0.0D, -width / 2.0D, width / 2.0D, height, width / 2.0D);
		}

		/** Bounds are relative to the item centre on the surface, facing north. */
		public Descriptor(Category category, AxisAlignedBB bounds) {
			this(category, bounds, ShelfLayout.NONE, false);
		}

		private Descriptor(Category category, AxisAlignedBB bounds, ShelfLayout shelfLayout, boolean produceTray) {
			this(category, bounds, shelfLayout, produceTray, false);
		}

		private Descriptor(Category category, AxisAlignedBB bounds, ShelfLayout shelfLayout, boolean produceTray, boolean fittedShelfModel) {
			this(category, bounds, shelfLayout, produceTray, fittedShelfModel, 1.0D);
		}

		private Descriptor(Category category, AxisAlignedBB bounds, ShelfLayout shelfLayout, boolean produceTray, boolean fittedShelfModel, double shelfHeightScale) {
			if (category == null || bounds == null || bounds.minY < 0.0D || bounds.maxY > 1.0D || bounds.minX < -0.5D || bounds.maxX > 0.5D || bounds.minZ < -0.5D
					|| bounds.maxZ > 0.5D || bounds.maxX <= bounds.minX || bounds.maxY <= bounds.minY || bounds.maxZ <= bounds.minZ) {
				throw new IllegalArgumentException("Invalid surface bounds");
			}
			this.category = category;
			this.bounds = bounds;
			this.width = Math.max(bounds.maxX - bounds.minX, bounds.maxZ - bounds.minZ);
			this.height = bounds.maxY;
			this.shelfLayout = Objects.requireNonNull(shelfLayout);
			this.produceTray = produceTray;
			this.fittedShelfModel = fittedShelfModel;
			this.shelfHeightScale = shelfHeightScale;
		}

		/** Opts into a modular shelving layout while retaining the original surface category and bounds. */
		public Descriptor withShelfLayout(ShelfLayout layout) {
			return new Descriptor(this.category, this.bounds, layout, this.produceTray, this.fittedShelfModel, this.shelfHeightScale);
		}

		/** Allows this item and metadata variant to use its shelf layout in produce trays. */
		public Descriptor withProduceTray() {
			return new Descriptor(this.category, this.bounds, this.shelfLayout, true, this.fittedShelfModel, this.shelfHeightScale);
		}

		/** Uses the supplied model's full scale when a shelf has room for it. */
		public Descriptor withFittedShelfModel() {
			return new Descriptor(this.category, this.bounds, this.shelfLayout, this.produceTray, true, this.shelfHeightScale);
		}

		/** Applies the same vertical scale to the shelf model and its selection bounds. */
		public Descriptor withShelfHeightScale(double scale) {
			if (!Double.isFinite(scale) || scale <= 0)
				throw new IllegalArgumentException("Invalid shelf height scale");
			return new Descriptor(this.category, this.bounds, this.shelfLayout, this.produceTray, this.fittedShelfModel, scale);
		}

		/**
		 * @return vertical scale used by shelf layouts and their selection bounds; defaults to one
		 */
		public double getShelfHeightScale() {
			return this.shelfHeightScale;
		}

		/**
		 * @return whether the descriptor's authored model should use full fitted shelf scale when space allows
		 */
		public boolean hasFittedShelfModel() {
			return this.fittedShelfModel;
		}

		/**
		 * @return true only when produce-tray opt-in and a non-NONE shelf layout are both present
		 */
		public boolean acceptsProduceTray() {
			return this.produceTray && this.shelfLayout != ShelfLayout.NONE;
		}

		/**
		 * @return the optional modular-shelf arrangement, or NONE for ordinary loose placement
		 */
		public ShelfLayout getShelfLayout() {
			return this.shelfLayout;
		}

		/**
		 * @return the loose-surface placement and quantity category
		 */
		public Category getCategory() {
			return this.category;
		}

		/**
		 * @return the larger horizontal span of the authored bounds, in block units
		 */
		public double getWidth() {
			return this.width;
		}

		/**
		 * @return top Y coordinate above the placement plane in block units
		 */
		public double getHeight() {
			return this.height;
		}

		/**
		 * Rotates item-local bounds about the display centre.
		 * @param facing display orientation; north uses the authored bounds
		 * @return bounds relative to the placement point, with Y measured above the surface, in block units
		 */
		public AxisAlignedBB getBounds(EnumFacing facing) {
			switch (facing) {
				case EAST :
					return new AxisAlignedBB(bounds.minZ, bounds.minY, -bounds.maxX, bounds.maxZ, bounds.maxY, -bounds.minX);
				case SOUTH :
					return new AxisAlignedBB(-bounds.maxX, bounds.minY, -bounds.maxZ, -bounds.minX, bounds.maxY, -bounds.minZ);
				case WEST :
					return new AxisAlignedBB(-bounds.maxZ, bounds.minY, bounds.minX, -bounds.minZ, bounds.maxY, bounds.maxX);
				default :
					return this.bounds;
			}
		}
	}

	private static final Descriptor DEFAULT = new Descriptor(Category.SINGLETON, 0.5D, 0.75D);
	private static final Map<Item, Provider> PROVIDERS = new IdentityHashMap<>();
	private static final List<Provider> FALLBACKS = new ArrayList<>();
	private static boolean frozen;

	private SurfaceContentRegistry() {
	}

	/** Register during pre-init or init; the table freezes at post-init. */
	public static synchronized void register(Item item, Provider provider) {
		if (frozen || item == null || provider == null || PROVIDERS.containsKey(item)) {
			throw new IllegalStateException("Invalid or duplicate surface provider registration");
		}
		PROVIDERS.put(item, provider);
	}

	/**
	 * Closes provider registration after init-time addon contributions; subsequent registrations fail.
	 */
	public static synchronized void freeze() {
		frozen = true;
	}

	/** Adds a family of items that shares a descriptor. Exact item registrations take precedence. */
	public static synchronized void registerFallback(Provider provider) {
		if (frozen || provider == null) {
			throw new IllegalStateException("Invalid or late surface family registration");
		}
		FALLBACKS.add(provider);
	}

	/**
	 * Resolves exact-item providers first, then fallback providers in order; null results let resolution continue.
	 * @param stack stack to inspect without mutation; null/empty stacks also use the default descriptor
	 * @return the first supplied descriptor, otherwise a singleton with width 0.5 and height 0.75 block units
	 */
	public static synchronized Descriptor describe(ItemStack stack) {
		if (stack == null || stack.getCount() <= 0)
			return DEFAULT;
		Provider provider = PROVIDERS.get(stack.getItem());
		Descriptor result = provider == null ? null : provider.describe(stack);
		if (result != null) {
			return result;
		}

		for (Provider fallback : FALLBACKS) {
			result = fallback.describe(stack);
			if (result != null) {
				return result;
			}
		}
		return DEFAULT;
	}
}
