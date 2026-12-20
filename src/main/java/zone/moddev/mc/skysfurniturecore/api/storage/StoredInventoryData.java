package zone.moddev.mc.skysfurniturecore.api.storage;

import java.util.ArrayList;
import java.util.function.BiConsumer;
import java.util.function.IntFunction;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/** Keeps raw stacks when their supplying mod is absent and restores them when it returns. */
public final class StoredInventoryData {

	private final List<NBTTagCompound> unresolved = new ArrayList<>();
	private boolean restoredItems;

	/**
	 * Restores normal and unresolved item lists, retaining raw NBT that cannot be placed safely.
	 * @param data source compound
	 * @param key main inventory list key
	 * @param size number of destination slots
	 * @param slot getter for current destination contents
	 * @param setSlot setter for restored stacks
	 */
	public void read(NBTTagCompound data, String key, int size, IntFunction<ItemStack> slot,
			BiConsumer<Integer, ItemStack> setSlot) {
		this.unresolved.clear();
		this.restoredItems = false;
		this.readList(data.getTagList(key, 10), size, slot, setSlot, false);
		this.readList(data.getTagList(key + "Unresolved", 10), size, slot, setSlot, true);
	}

	private static boolean empty(ItemStack stack) {
		return stack == null || stack.isEmpty();
	}

	private void readList(NBTTagList items, int size, IntFunction<ItemStack> slot,
			BiConsumer<Integer, ItemStack> setSlot, boolean allowOtherSlot) {
		for (int i = 0; i < items.tagCount(); i++) {
			NBTTagCompound saved = items.getCompoundTagAt(i);
			ItemStack stack = new ItemStack(saved);
			int index = saved.getByte("Slot") & 255;
			if (allowOtherSlot && (index >= size || !empty(slot.apply(index)))) {
				for (index = 0; index < size && !empty(slot.apply(index)); index++) { }
			}

			if (!stack.isEmpty() && index < size && empty(slot.apply(index))) {
				setSlot.accept(index, stack);
				this.restoredItems |= allowOtherSlot;
			} else {
				this.unresolved.add(saved.copy());
			}
		}
	}

	/**
	 * Reports recovery of previously unresolved entries during the last read.
	 * @return whether items were recovered
	 */
	public boolean hasRestoredItems() {
		return this.restoredItems;
	}

	/**
	 * Checks whether any raw item entries still require preservation.
	 * @return whether unresolved data remains
	 */
	public boolean hasUnresolvedItems() {
		return !this.unresolved.isEmpty();
	}

	/**
	 * Writes current slots and retained unresolved entries without discarding unavailable items.
	 * @param data destination compound
	 * @param key inventory list key
	 * @param size number of slots
	 * @param slot getter for current contents
	 */
	public void write(NBTTagCompound data, String key, int size, IntFunction<ItemStack> slot) {
		NBTTagList items = new NBTTagList();
		for (int i = 0; i < size; i++) {
			ItemStack stack = slot.apply(i);
			if (!empty(stack)) {
				NBTTagCompound saved = stack.writeToNBT(new NBTTagCompound());
				saved.setByte("Slot", (byte)i);
				items.appendTag(saved);
			}
		}

		data.setTag(key, items);
		this.writeUnresolved(data, key);
	}

	/**
	 * Writes preserved raw entries under the inventory key plus Unresolved, removing that tag when empty.
	 * @param data destination compound
	 * @param key inventory's main list key
	 */
	public void writeUnresolved(NBTTagCompound data, String key) {
		if (this.unresolved.isEmpty()) {
			data.removeTag(key + "Unresolved");
			return;
		}

		NBTTagList raw = new NBTTagList();
		for (NBTTagCompound item : this.unresolved) {
			raw.appendTag(item.copy());
		}

		data.setTag(key + "Unresolved", raw);
	}
}
