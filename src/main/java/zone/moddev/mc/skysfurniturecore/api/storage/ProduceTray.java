package zone.moddev.mc.skysfurniturecore.api.storage;

import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceContentRegistry;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.ItemHandlerHelper;

/** The same portable data is used for a floor tray and a tray installed in a rack. */
public final class ProduceTray {

	/**
	 * NBT key for the tray's wood suffix.
	 */
	public static final String WOOD_TAG = "Wood";
	/**
	 * NBT key for the tray's homogeneous item contents.
	 */
	public static final String CONTENTS_TAG = "Produce";
	/**
	 * Wood suffix used when no tray wood is supplied.
	 */
	public static final String DEFAULT_WOOD = "oak";

	private final String wood;
	private ItemStack contents;
	private NBTTagCompound unresolved;

	/**
	 * Creates an empty tray with a wood suffix.
	 * @param wood non-null suffix; empty selects the default
	 */
	public ProduceTray(String wood) {
		this.wood = wood.isEmpty() ? DEFAULT_WOOD : wood;
	}

	/**
	 * Gets the tray's saved wood suffix.
	 * @return wood suffix
	 */
	public String getWood() {
		return this.wood;
	}

	/** Treat the returned stack as read-only. */
	public ItemStack getContents() {
		return this.contents;
	}

	/**
	 * Gets capacity from the item's registered produce-tray shelf layout.
	 * @param stack proposed produce
	 * @return item capacity, or zero when the descriptor does not allow trays
	 */
	public static int capacity(ItemStack stack) {
		SurfaceContentRegistry.Descriptor descriptor = SurfaceContentRegistry.describe(stack);
		return descriptor.acceptsProduceTray() ? descriptor.getShelfLayout().getCapacity() : 0;
	}

	/**
	 * Accepts one matching item without shrinking the offered stack. Unresolved saved contents prevent insertion.
	 * @param stack offered item
	 * @param simulate whether to test without storing
	 * @return whether one item fits
	 */
	public boolean offer(ItemStack stack, boolean simulate) {
		int capacity = capacity(stack);
		if (capacity == 0 || this.unresolved != null || this.contents != null
				&& (this.contents.getCount() >= capacity || !ItemHandlerHelper.canItemStacksStack(this.contents, stack))) {
			return false;
		}

		if (!simulate) {
			if (this.contents == null) {
				this.contents = ItemHandlerHelper.copyStackWithSize(stack, 1);
			} else {
				this.contents.grow(1);
			}
		}
		return true;
	}

	/**
	 * Checks whether the tray contains items or preserved unresolved item data.
	 * @return whether it must retain contents when moved
	 */
	public boolean isPacked() {
		return this.contents != null || this.unresolved != null;
	}

	/**
	 * Copies one item from the tray.
	 * @return exact one-item copy, or null
	 */
	public ItemStack peekOne() {
		return this.contents == null ? null : ItemHandlerHelper.copyStackWithSize(this.contents, 1);
	}

	/**
	 * Removes one stored item; callers return it and synchronize the owning furniture.
	 */
	public void removeOne() {
		if (this.contents == null) return;
		this.contents.shrink(1);
		if (this.contents.isEmpty()) {
			this.contents = null;
		}
	}

	/**
	 * Serializes wood and contents, preserving unresolved item NBT.
	 * @return independent saved-data compound
	 */
	public NBTTagCompound write() {
		NBTTagCompound tag = new NBTTagCompound();
		tag.setString(WOOD_TAG, this.wood);
		if (this.contents != null) {
			tag.setTag(CONTENTS_TAG, this.contents.writeToNBT(new NBTTagCompound()));
		} else if (this.unresolved != null) {
			tag.setTag(CONTENTS_TAG, this.unresolved.copy());
		}
		return tag;
	}

	/**
	 * Restores a tray, retaining raw item data when the item is unavailable.
	 * @param tag saved tray data
	 * @return restored tray
	 */
	public static ProduceTray read(NBTTagCompound tag) {
		ProduceTray tray = new ProduceTray(tag.getString(WOOD_TAG));
		if (tag.hasKey(CONTENTS_TAG, 10)) {
			NBTTagCompound raw = tag.getCompoundTag(CONTENTS_TAG);
			tray.contents = new ItemStack(raw);
			if (tray.contents == null || tray.contents.getItem() == null || tray.contents.getCount() <= 0) {
				tray.contents = null;
				tray.unresolved = raw.copy();
			}
		}
		return tray;
	}
}
