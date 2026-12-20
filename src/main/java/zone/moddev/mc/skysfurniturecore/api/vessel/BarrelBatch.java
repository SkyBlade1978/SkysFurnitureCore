package zone.moddev.mc.skysfurniturecore.api.vessel;

import zone.moddev.mc.skysfurniturecore.api.storage.StoredInventoryData;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

final class BarrelBatch {
	static final String TAG = "BarrelBatch";
	static final int INGREDIENT = 0;
	static final int RESULT = 1;

	private final BarrelTile barrel;
	private final StoredInventoryData savedItems = new StoredInventoryData();
	private boolean applying;
	private final ItemStackHandler items = new ItemStackHandler(2) {
		@Override
		public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
			return slot == INGREDIENT && barrel.canAddBatchIngredient(stack)
				? super.insertItem(slot, stack, simulate) : stack;
		}

		@Override
		public ItemStack extractItem(int slot, int amount, boolean simulate) {
			return slot == RESULT || !barrel.isSealed() ? super.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
		}

		@Override
		protected void onContentsChanged(int slot) {
			if (!applying) barrel.markForContentsUpdate();
		}
	};
	private final IItemHandler input = port(INGREDIENT);
	private final IItemHandler output = port(RESULT);
	private ResourceLocation recipeId;
	private int elapsed;
	private boolean conflict;
	private boolean finished;

	BarrelBatch(BarrelTile barrel) { this.barrel = barrel; }

	ItemStackHandler inventory() { return this.items; }
	IItemHandler input() { return this.input; }
	IItemHandler output() { return this.output; }
	boolean hasItems() { return ingredient() != null || result() != null || this.savedItems.hasUnresolvedItems(); }
	boolean ownsSeal() { return this.conflict || this.recipeId != null || this.finished; }
	int elapsed() { return this.elapsed; }

	String status() {
		if (this.conflict) return "conflict";
		if (this.finished) return "finished";
		if (this.recipeId == null) return "";
		BarrelRecipe recipe = this.recipe();
		if (recipe == null) return "missing";
		return this.elapsed >= recipe.ticks ? "blocked" : "ageing";
	}

	int duration() {
		BarrelRecipe recipe = this.recipe();
		return recipe == null || this.finished ? 0 : recipe.ticks;
	}

	void seal(ResourceLocation vessel, FluidStack fluid, boolean legacyMatch) {
		this.open();
		if (vessel == null || this.savedItems.hasUnresolvedItems()) return;
		BarrelAgingRegistry.Selection selected = BarrelAgingRegistry.select(vessel, fluid, this.ingredient());
		this.conflict = selected.conflict || legacyMatch && selected.recipe != null;
		if (!this.conflict && selected.recipe != null) {
			this.recipeId = selected.recipe.id;
		}
	}

	void open() {
		this.recipeId = null;
		this.elapsed = 0;
		this.conflict = false;
		this.finished = false;
	}

	void tick(FluidStack fluid) {
		BarrelRecipe recipe = this.recipe();
		if (this.finished || recipe == null || this.savedItems.hasUnresolvedItems()
				|| !recipe.vessel.equals(this.barrel.getAgingVesselType()) || !recipe.matches(fluid, this.ingredient())) {
			return;
		}
		if (this.elapsed < recipe.ticks) {
			this.elapsed++;
			this.barrel.markDirty();
			if (this.elapsed < recipe.ticks) return;
		}

		int remaining = fluid.amount - recipe.fluidCost();
		FluidStack next = recipe.fluidResult();
		if (remaining > 0 && next != null && !fluid.isFluidEqual(next)) return;
		long amount = (long)remaining + (next == null ? 0 : next.amount);
		if (amount > this.barrel.getCapacity()) return;
		if (next == null && amount > 0) next = fluid.copy();
		if (next != null) next.amount = (int)amount;

		ItemStack result = recipe.itemResult();
		ItemStack existing = this.result();
		if (existing != null && result != null) {
			if (!BarrelRecipe.sameItem(existing, result) || existing.getCount() + result.getCount() > result.getMaxStackSize()) return;
			result.grow(existing.getCount());
		}

		ItemStack ingredient = this.ingredient();
		if (ingredient != null) {
			ingredient = ingredient.copy();
			ingredient.shrink(recipe.itemCost());
		}
		this.finished = true;
		this.applying = true;
		try {
			this.items.setStackInSlot(INGREDIENT, ingredient != null && ingredient.getCount() > 0 ? ingredient : ItemStack.EMPTY);
			if (result != null) this.items.setStackInSlot(RESULT, result);
		} finally {
			this.applying = false;
		}
		this.barrel.setFluid(next);
	}

	void write(NBTTagCompound parent) {
		if (!this.ownsSeal() && !this.hasItems()) {
			parent.removeTag(TAG);
			return;
		}
		NBTTagCompound tag = new NBTTagCompound();
		if (this.recipeId != null) tag.setString("Recipe", this.recipeId.toString());
		tag.setInteger("Elapsed", this.elapsed);
		tag.setBoolean("Conflict", this.conflict);
		tag.setBoolean("Finished", this.finished);
		this.savedItems.write(tag, "Items", 2, this.items::getStackInSlot);
		parent.setTag(TAG, tag);
	}

	void read(NBTTagCompound parent) {
		NBTTagCompound tag = parent.getCompoundTag(TAG);
		this.recipeId = tag.hasKey("Recipe", 8) ? new ResourceLocation(tag.getString("Recipe")) : null;
		this.elapsed = Math.max(0, tag.getInteger("Elapsed"));
		this.conflict = tag.getBoolean("Conflict");
		this.finished = tag.getBoolean("Finished");
		this.applying = true;
		try {
			this.items.setSize(2);
			this.savedItems.read(tag, "Items", 2, this.items::getStackInSlot, (slot, stack) -> this.items.setStackInSlot(slot, stack));
		} finally {
			this.applying = false;
		}
	}

	private BarrelRecipe recipe() { return this.recipeId == null ? null : BarrelAgingRegistry.get(this.recipeId); }
	private ItemStack ingredient() { return optionalItem(INGREDIENT); }
	private ItemStack result() { return optionalItem(RESULT); }

	private ItemStack optionalItem(int slot) {
		ItemStack stack = this.items.getStackInSlot(slot);
		return stack.isEmpty() ? null : stack;
	}

	private IItemHandler port(int slot) {
		return new IItemHandler() {
			@Override public int getSlotLimit(int index) { return items.getSlotLimit(slot); }
			@Override public int getSlots() { return 1; }
			@Override public ItemStack getStackInSlot(int index) { return index == 0 ? items.getStackInSlot(slot) : ItemStack.EMPTY; }
			@Override public ItemStack insertItem(int index, ItemStack stack, boolean simulate) {
				return index == 0 && slot == INGREDIENT ? items.insertItem(slot, stack, simulate) : stack;
			}
			@Override public ItemStack extractItem(int index, int amount, boolean simulate) {
				return index == 0 && slot == RESULT ? items.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
			}
		};
	}
}
