package zone.moddev.mc.skysfurniturecore.api.vessel;

import java.util.Objects;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidStack;

/** One sealed batch. Inputs and outputs are snapshots of the registering mod's stacks. */
public final class BarrelRecipe {

	/**
	 * Default vessel category for ordinary barrel batch recipes.
	 */
	public static final ResourceLocation BARREL = new ResourceLocation("skysfurniturecore", "barrel");

	/**
	 * Stable registry identity of this recipe, also used to resume saved processing.
	 */
	public final ResourceLocation id;
	/**
	 * Vessel category allowed to execute this recipe.
	 */
	public final ResourceLocation vessel;
	/**
	 * Required sealed processing time in world ticks.
	 */
	public final int ticks;
	private final FluidStack liquid;
	private final ItemStack ingredient;
	private final FluidStack fluidResult;
	private final ItemStack itemResult;

	/**
	 * Creates a batch recipe, copying all fluid and item inputs and outputs. At least one result is required.
	 * @param id unique non-null recipe identity
	 * @param vessel non-null vessel category
	 * @param liquid required positive fluid input
	 * @param ingredient optional item input
	 * @param ticks positive sealed processing duration
	 * @param fluidResult optional positive fluid output
	 * @param itemResult optional item output
	 * @throws IllegalArgumentException if duration, inputs or results are invalid
	 */
	public BarrelRecipe(ResourceLocation id, ResourceLocation vessel, FluidStack liquid, ItemStack ingredient,
			int ticks, FluidStack fluidResult, ItemStack itemResult) {
		this.id = Objects.requireNonNull(id);
		this.vessel = Objects.requireNonNull(vessel);
		if (ticks <= 0 || liquid == null || liquid.getFluid() == null || liquid.amount <= 0
				|| fluidResult == null && itemResult == null
				|| fluidResult != null && (fluidResult.getFluid() == null || fluidResult.amount <= 0)
				|| !valid(ingredient) || !valid(itemResult)) {
			throw new IllegalArgumentException("Invalid barrel recipe " + id);
		}
		this.ticks = ticks;
		this.liquid = liquid.copy();
		this.ingredient = copy(ingredient);
		this.fluidResult = fluidResult == null ? null : fluidResult.copy();
		this.itemResult = copy(itemResult);
	}

	boolean matches(FluidStack fluid, ItemStack solid) {
		return this.matchesFluid(fluid)
			&& (this.ingredient == null ? solid == null : this.acceptsIngredient(fluid, solid) && solid.getCount() >= this.ingredient.getCount());
	}

	boolean acceptsIngredient(FluidStack fluid, ItemStack solid) {
		return this.matchesFluid(fluid) && sameItem(this.ingredient, solid);
	}

	private boolean matchesFluid(FluidStack fluid) {
		return fluid != null && fluid.amount >= this.liquid.amount && fluid.getFluid() == this.liquid.getFluid()
			&& (this.liquid.tag == null || this.liquid.tag.equals(fluid.tag));
	}

	int fluidCost() { return this.liquid.amount; }
	int itemCost() { return this.ingredient == null ? 0 : this.ingredient.getCount(); }
	FluidStack fluidResult() { return this.fluidResult == null ? null : this.fluidResult.copy(); }
	ItemStack itemResult() { return copy(this.itemResult); }

	static boolean sameItem(ItemStack left, ItemStack right) {
		return left != null && right != null && ItemStack.areItemsEqual(left, right) && ItemStack.areItemStackTagsEqual(left, right);
	}

	private static boolean valid(ItemStack stack) {
		return stack == null || (stack.getCount() > 0 && stack.getCount() <= stack.getMaxStackSize());
	}

	private static ItemStack copy(ItemStack stack) {
		return stack == null ? null : stack.copy();
	}
}
