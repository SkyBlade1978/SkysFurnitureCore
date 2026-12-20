package zone.moddev.mc.skysfurniturecore.api.surface;

import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceContentRegistry.Descriptor;

import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.UniversalBucket;

/**
 * Reusable material-item display presets for the supported MMD material mod families, including bucket contents and equipment.
 */
public enum MaterialShelfDisplay {
	/**
	 * Gem display using {@link ShelfLayout#GEM_PLATTER} for its grouping and authored footprint.
	 */
	GEM(ShelfLayout.GEM_PLATTER, 3.2D, 2.6D, 1.45D),

	/**
	 * Ingot display using {@link ShelfLayout#INGOT_MODEL} for its grouping and authored footprint.
	 */
	INGOT(ShelfLayout.INGOT_MODEL),

	/**
	 * Nugget display using {@link ShelfLayout#NUGGET_MODEL} for its grouping and authored footprint.
	 */
	NUGGET(ShelfLayout.NUGGET_MODEL),

	/**
	 * Powder display using {@link ShelfLayout#INGREDIENT_BOWL_MODEL} for its grouping and authored footprint.
	 */
	POWDER(ShelfLayout.INGREDIENT_BOWL_MODEL),

	/**
	 * Tool display using {@link ShelfLayout#TOOL} for its grouping and authored footprint.
	 */
	TOOL(ShelfLayout.TOOL, 12.0D, 6.0D, 1.0D),

	/**
	 * Shears display using {@link ShelfLayout#COMPACT_TOOL} for its grouping and authored footprint.
	 */
	SHEARS(ShelfLayout.COMPACT_TOOL, 9.0D, 6.0D, 1.0D),

	/**
	 * Projectile display using {@link ShelfLayout#ARROW_STACKS} for its grouping and authored footprint.
	 */
	PROJECTILE(ShelfLayout.ARROW_STACKS, 12.0D, 2.0D, 1.0D),

	/**
	 * Part display using {@link ShelfLayout#FOOD_PAIR} for its grouping and authored footprint.
	 */
	PART(ShelfLayout.FOOD_PAIR, 6.8D, 6.8D, 0.85D),

	/**
	 * Helmet presentation reusing the vanilla armour model and its fitted bounds.
	 */
	HELMET(VanillaShelfDisplay.HELMET),

	/**
	 * Chestplate presentation reusing the vanilla armour model and its fitted bounds.
	 */
	CHESTPLATE(VanillaShelfDisplay.CHESTPLATE),

	/**
	 * Leggings presentation reusing the vanilla armour model and its fitted bounds.
	 */
	LEGGINGS(VanillaShelfDisplay.LEGGINGS),

	/**
	 * Boots presentation reusing the vanilla armour model and its fitted bounds.
	 */
	BOOTS(VanillaShelfDisplay.BOOTS),

	/**
	 * Horse armour display using {@link ShelfLayout#HORSE_ARMOUR_MODEL} for its grouping and authored footprint.
	 */
	HORSE_ARMOUR(ShelfLayout.HORSE_ARMOUR_MODEL),

	/**
	 * Shield display using {@link ShelfLayout#CENTRED_FOOD} for its grouping and authored footprint.
	 */
	SHIELD(ShelfLayout.CENTRED_FOOD, 16.0D, 8.0D, 1.4D),

	/**
	 * Door display using {@link ShelfLayout#CENTRED_FOOD} for its grouping and authored footprint.
	 */
	DOOR(ShelfLayout.CENTRED_FOOD, 6.8D, 3.6D, 11.2D),

	/**
	 * Bars display using {@link ShelfLayout#CENTRED_FOOD} for its grouping and authored footprint.
	 */
	BARS(ShelfLayout.CENTRED_FOOD, 11.2D, 3.0D, 8.5D),

	/**
	 * Trapdoor display using {@link ShelfLayout#CENTRED_FOOD} for its grouping and authored footprint.
	 */
	TRAPDOOR(ShelfLayout.CENTRED_FOOD, 7.8D, 7.8D, 2.2D),

	/**
	 * Block display using {@link ShelfLayout#CENTRED_FOOD} for its grouping and authored footprint.
	 */
	BLOCK(ShelfLayout.CENTRED_FOOD, 8.2D, 8.2D, 8.2D),

	/**
	 * Bucket display using {@link ShelfLayout#BUCKET_MODEL} for its grouping and authored footprint.
	 */
	BUCKET(ShelfLayout.BUCKET_MODEL);

	private final Descriptor descriptor;
	private final VanillaShelfDisplay armour;

	MaterialShelfDisplay(ShelfLayout layout, double width, double depth, double height) {
		this(ShelfLayout.model(layout, width, depth, height));
	}

	MaterialShelfDisplay(Descriptor model) {
		this.descriptor = model;
		this.armour = null;
	}

	MaterialShelfDisplay(VanillaShelfDisplay armour) {
		this.descriptor = armour.getShelfModel().withShelfLayout(ShelfLayout.CENTRED_FOOD);
		this.armour = armour;
	}

	/**
	 * @return the preset's authored item bounds and shelf layout
	 */
	public Descriptor getDescriptor() {
		return this.descriptor;
	}

	/**
	 * @return the shared vanilla armour preset, or null for non-armour presentations
	 */
	public VanillaShelfDisplay getArmourDisplay() {
		return this.armour;
	}

	/**
	 * Classifies supported material-mod items by item type and registered suffix, preferring compatible fluid buckets.
	 * @param stack non-empty stack to inspect without mutation
	 * @return a presentation preset, or null when the item is outside the supported families
	 */
	public static MaterialShelfDisplay find(ItemStack stack) {
		if (stack == null || stack.getCount() <= 0) {
			return null;
		}

		if (getBucketContents(stack) != null) {
			return BUCKET;
		}

		ResourceLocation name = stack.getItem().getRegistryName();
		if (!isMaterialResource(name)) {
			return null;
		}

		if (stack.getItem() instanceof ItemArmor) {
			switch (((ItemArmor)stack.getItem()).armorType) {
			case HEAD: return HELMET;
			case CHEST: return CHESTPLATE;
			case LEGS: return LEGGINGS;
			case FEET: return BOOTS;
			default: return null;
			}
		}

		String path = name.getPath();
		if ("human_detector".equals(path)) {
			return BLOCK;
		}

		int separator = path.indexOf('_');
		if (separator < 0) {
			return null;
		}

		switch (path.substring(separator + 1)) {
		case "gem":
		case "ingot": return isGemResource(name) ? GEM : INGOT;
		case "nugget": return NUGGET;
		case "powder":
		case "powder_alt":
		case "powder_dirty":
		case "smallpowder":
		case "smalldust":
		case "smallblend":
		case "blend": return POWDER;
		case "shard":
		case "crystal":
		case "clump":
		case "crushed":
		case "crushed_purified": return NUGGET;
		case "rod":
		case "axe":
		case "sword":
		case "pickaxe":
		case "shovel":
		case "hoe":
		case "scythe":
		case "bow":
		case "crossbow":
		case "fishing_rod":
		case "crackhammer": return TOOL;
		case "shears": return SHEARS;
		case "arrow":
		case "bolt": return PROJECTILE;
		case "shield": return SHIELD;
		case "horse_armor": return HORSE_ARMOUR;
		case "plate":
		case "dense_plate":
		case "casing":
		case "gear": return PART;
		case "door_item":
		case "door": return DOOR;
		case "bars": return BARS;
		case "pressure_plate":
		case "trapdoor": return TRAPDOOR;
		case "ore":
		case "wall":
		case "slab":
		case "stairs":
		case "lever":
		case "button":
		case "anvil":
		case "block": return BLOCK;
		default: return null;
		}
	}

	/**
	 * Reads a Forge universal bucket containing a fluid from a supported material namespace.
	 * @param stack bucket stack, which may be null
	 * @return contained fluid data, or null for unsupported buckets/fluids
	 */
	public static FluidStack getBucketContents(ItemStack stack) {
		if (stack == null || !(stack.getItem() instanceof UniversalBucket)) {
			return null;
		}

		FluidStack fluid = FluidUtil.getFluidContained(stack);
		return fluid != null && isMaterialFluid(fluid.getFluid()) ? fluid : null;
	}

	/**
	 * Checks the namespace of a fluid's associated block.
	 * @param fluid non-null fluid to inspect
	 * @return whether its block belongs to a supported material family
	 */
	public static boolean isMaterialFluid(Fluid fluid) {
		return fluid.getBlock() != null && isMaterialResource(fluid.getBlock().getRegistryName());
	}

	private static boolean isGemResource(ResourceLocation name) {
		return name != null && "basegems".equals(name.getNamespace());
	}

	/**
	 * Tests whether a registered item or block name belongs to a supported material family.
	 * @param name registry name, which may be null
	 * @return whether the namespace is supported by material shelf rendering
	 */
	public static boolean isMaterialResource(ResourceLocation name) {
		return name != null && ("basemetals".equals(name.getNamespace())
			|| "modernmetals".equals(name.getNamespace()) || "baseminerals".equals(name.getNamespace())
			|| isGemResource(name));
	}
}
