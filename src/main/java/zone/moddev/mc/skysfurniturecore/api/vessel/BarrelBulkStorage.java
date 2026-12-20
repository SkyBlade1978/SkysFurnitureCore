package zone.moddev.mc.skysfurniturecore.api.vessel;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

/** A single kind of solid stored in bulk, with normal-sized stacks at the interaction boundaries. */
public final class BarrelBulkStorage {

	private static final Map<Item, Integer> REGISTERED_ITEMS = new IdentityHashMap<>();
	private static final Map<Item, Integer> GRANULAR_COLOURS = new IdentityHashMap<>();
	private static boolean frozen;
	private static final String CONTENTS_TAG = "BulkContents";
	private static final int GRAIN_CAPACITY = 512;
	private static final int INGREDIENT_CAPACITY = 256;
	private static final int PRODUCE_CAPACITY = 128;

	private final BarrelTile barrel;
	private final IItemHandler input = new HopperPort(true);
	private final IItemHandler output = new HopperPort(false);
	private ItemStack contents;
	private int count;
	private int revision;

	BarrelBulkStorage(BarrelTile barrel) {
		this.barrel = barrel;
	}

	/**
	 * Looks up a registered dry-goods capacity, then the built-in vanilla item rules.
	 * @param stack candidate item, including variant
	 * @return number of items the barrel can hold, or zero when unsupported
	 */
	public static int capacityFor(ItemStack stack) {
		if (stack == null || stack.getCount() <= 0) {
			return 0;
		}

		Item item = stack.getItem();
		Integer registered = REGISTERED_ITEMS.get(item);
		if (registered != null) {
			return registered;
		}
		if (item == Items.WHEAT || item == Items.WHEAT_SEEDS || item == Items.PUMPKIN_SEEDS
				|| item == Items.MELON_SEEDS || item == Items.BEETROOT_SEEDS) {
			return GRAIN_CAPACITY;
		}

		if (item == Items.SUGAR || item == Items.NETHER_WART
				|| (item == Items.DYE && stack.getMetadata() == EnumDyeColor.BROWN.getDyeDamage())) {
			return INGREDIENT_CAPACITY;
		}

		if (item == Items.CARROT || item == Items.POTATO || item == Items.BEETROOT
				|| item == Item.getItemFromBlock(Blocks.RED_MUSHROOM) || item == Item.getItemFromBlock(Blocks.BROWN_MUSHROOM)
				|| (item == Items.FISH && stack.getMetadata() >= 0 && stack.getMetadata() <= 3)) {
			return PRODUCE_CAPACITY;
		}

		return 0;
	}

	/** Adds an optional mod's dry goods during init; item identity and NBT must still match when depositing. */
	public static void registerItem(Item item, int capacity) {
		if (frozen || item == null || capacity < 1 || capacity > 4096 || REGISTERED_ITEMS.containsKey(item)) {
			throw new IllegalStateException("Invalid or late bulk barrel item registration");
		}

		REGISTERED_ITEMS.put(item, capacity);
	}

	/** Registers fine seeds or grain as a continuous fill instead of separate large pieces. Colour is opaque RGB. */
	public static void registerGranularItem(Item item, int capacity, int colour) {
		if (colour < 0 || colour > 0xFFFFFF) {
			throw new IllegalArgumentException("Invalid granular fill colour");
		}

		registerItem(item, capacity);
		GRANULAR_COLOURS.put(item, colour);
	}

	/** Null retains the item's ordinary pile or loose-material display. This hint does not change stored data. */
	public static Integer getGranularColour(ItemStack stack) {
		return stack == null ? null : GRANULAR_COLOURS.get(stack.getItem());
	}

	/**
	 * Closes dry-goods item registration after addon contributions.
	 */
	public static void freeze() {
		frozen = true;
	}

	/**
	 * Gets the total stored quantity, independent of the one-item display sample.
	 * @return stored item count
	 */
	public int getCount() {
		return this.count;
	}

	/**
	 * Gets the capacity for the current dry-goods type.
	 * @return maximum quantity, or zero when empty
	 */
	public int getCapacity() {
		return capacityFor(this.contents);
	}

	/** Changes when a batch starts or empties so an old screen cannot withdraw from a new batch. */
	public int getRevision() {
		return this.revision;
	}

	/**
	 * Copies the stored one-item sample, including its variant and NBT. Use getCount for the bulk quantity.
	 * @return sample copy, or null when empty
	 */
	public ItemStack getStack() {
		return this.contents == null ? null : this.contents.copy();
	}

	/**
	 * Accepts matching dry goods when the vessel supports bulk storage and contains no fluid or batch items. Does not shrink the caller's stack.
	 * @param stack offered items
	 * @param simulate whether to calculate acceptance without changing storage
	 * @return number accepted; callers remove that amount from the source stack
	 */
	public int deposit(ItemStack stack, boolean simulate) {
		int capacity = capacityFor(stack);
		if (capacity == 0 || !this.barrel.isBulkBarrel() || !simulate && this.barrel.getWorld().isRemote
				|| this.barrel.getFluidAmount() > 0 || this.barrel.hasBatchItems()
				|| (this.contents != null && !ItemHandlerHelper.canItemStacksStack(this.contents, stack))) {
			return 0;
		}

		int amount = Math.min(stack.getCount(), capacity - this.count);
		if (!simulate && amount > 0) {
			if (this.contents == null) {
				this.contents = ItemHandlerHelper.copyStackWithSize(stack, 1);
				this.revision++;
			}

			this.count += amount;
			this.barrel.markForContentsUpdate();
		}

		return amount;
	}

	/**
	 * Retrieves at most the requested amount of stored dry goods. Real withdrawals require the server world.
	 * @param amount maximum quantity to retrieve
	 * @param simulate whether to leave storage unchanged
	 * @return exact item stack, or null when nothing can be withdrawn
	 */
	public ItemStack withdraw(int amount, boolean simulate) {
		ItemStack stack = this.barrel.isBulkBarrel() && (simulate || !this.barrel.getWorld().isRemote)
			? this.peek(amount) : null;
		if (stack != null && !simulate) {
			this.remove(stack.getCount());
			this.barrel.markForContentsUpdate();
		}

		return stack;
	}

	private ItemStack peek(int amount) {
		return this.contents == null || amount <= 0 ? null : ItemHandlerHelper.copyStackWithSize(this.contents,
			Math.min(Math.min(amount, this.contents.getMaxStackSize()), this.count));
	}

	private void remove(int amount) {
		this.count -= amount;
		if (this.count == 0) {
			this.contents = null;
			this.revision++;
		}
	}

	/** Called by the owning block before Forge discards the tile on break. */
	public ItemStack takeDropStack() {
		ItemStack drop = this.peek(Integer.MAX_VALUE);
		if (drop != null) {
			this.remove(drop.getCount());
		}

		return drop;
	}

	IItemHandler getPort(EnumFacing side) {
		return side == EnumFacing.UP ? this.input : side == EnumFacing.DOWN ? this.output : null;
	}

	void readFromNBT(NBTTagCompound tag) {
		NBTTagCompound bulk = tag.getCompoundTag(CONTENTS_TAG);
		ItemStack stored = new ItemStack(bulk.getCompoundTag("Stack"));
		this.count = Math.max(0, Math.min(capacityFor(stored), bulk.getInteger("Amount")));
		this.contents = this.count == 0 ? null : ItemHandlerHelper.copyStackWithSize(stored, 1);
		this.revision++;
	}

	void writeToNBT(NBTTagCompound tag) {
		if (this.contents == null) {
			tag.removeTag(CONTENTS_TAG);
			return;
		}

		NBTTagCompound bulk = new NBTTagCompound();
		bulk.setTag("Stack", this.contents.writeToNBT(new NBTTagCompound()));
		bulk.setInteger("Amount", this.count);
		tag.setTag(CONTENTS_TAG, bulk);
	}

	private final class HopperPort implements IItemHandler {
		private final boolean inputPort;

		HopperPort(boolean inputPort) {
			this.inputPort = inputPort;
		}

		@Override
		public int getSlotLimit(int slot) {
			return 64;
		}

		@Override
		public int getSlots() {
			return 1;
		}

		@Override
		public ItemStack getStackInSlot(int slot) {
			if (slot != 0 || !barrel.isBulkBarrel()) return ItemStack.EMPTY;
			ItemStack sample = peek(Integer.MAX_VALUE);
			return sample == null ? ItemStack.EMPTY : sample;
		}

		@Override
		public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
			if (slot != 0 || !this.inputPort || stack == null) {
				return stack;
			}

			int accepted = deposit(stack, simulate);
			return accepted == 0 ? stack : ItemHandlerHelper.copyStackWithSize(stack, stack.getCount() - accepted);
		}

		@Override
		public ItemStack extractItem(int slot, int amount, boolean simulate) {
			if (slot != 0 || this.inputPort) return ItemStack.EMPTY;
			ItemStack removed = withdraw(amount, simulate);
			return removed == null ? ItemStack.EMPTY : removed;
		}
	}
}
