package zone.moddev.mc.skysfurniturecore.api.surface;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;

/**
 * Saved loose-surface arrangement with one centre position and two guest positions. Mutations change this object only; the host handles inventory consumption, dirty state and client synchronisation.
 */
public class SurfaceSetting {

	private static final String ITEMS_TAG = "SurfaceItems";
	private static final String AXIS_TAG = "SurfaceAxis";
	private static final double GUEST_A_POSITION = 0.25D;
	private static final double CENTER_POSITION = 0.5D;
	private static final double GUEST_B_POSITION = 0.75D;
	// Ray traces use doubles; block-use packets round their local hit positions to floats.
	private static final double HIT_EPSILON = 0.000001D;

	/**
	 * Stable saved positions within a loose arrangement; these indices are written to SurfaceSlot NBT.
	 */
	public static enum Slot {
		/**
		 * First outside position along the arrangement axis, saved as slot zero.
		 */
		GUEST_A(0),

		/**
		 * Central position, saved as slot one; also receives legacy single-item data.
		 */
		CENTER(1),

		/**
		 * Second outside position along the arrangement axis, saved as slot two.
		 */
		GUEST_B(2);

		private final int index;

		private Slot(int index) {
			this.index = index;
		}

		/**
		 * @return stable zero-based index used by saved slot data
		 */
		public int getIndex() {
			return this.index;
		}

		/**
		 * Decodes a saved slot index.
		 * @param index saved integer index
		 * @return the matching position, or CENTER for an unknown index
		 */
		public static Slot byIndex(int index) {
			for (Slot slot : values()) {
				if (slot.index == index) {
					return slot;
				}
			}

			return CENTER;
		}
	}

	/**
	 * Loose-surface grouping rules; specialised modular shelf quantities are configured separately through ShelfLayout.
	 */
	public static enum Category {
		/**
		 * Bottle that may occupy the centre beside drinkware, or share the surface as a pair of bottles.
		 */
		BOTTLE,

		/**
		 * Central decorative or light item that can share the arrangement with guest drinkware.
		 */
		CENTREPIECE,

		/**
		 * Guest-position drink container that can accompany a bottle, centrepiece or meal.
		 */
		DRINKWARE,

		/**
		 * Food or dish that may share the surface with one bottle or drinkware item.
		 */
		MEAL,

		/**
		 * General object that occupies the entire loose arrangement on its own.
		 */
		SINGLETON,

		/**
		 * Flower container supporting a two-vase arrangement with independent saved contents.
		 */
		VASE
	}

	private final ItemStack[] items = new ItemStack[Slot.values().length];
	private final EnumFacing[] facings = new EnumFacing[Slot.values().length];
	private EnumFacing.Axis axis;

	/**
	 * Creates an empty arrangement with north-facing items and no chosen placement axis.
	 */
	public SurfaceSetting() {
		this.clear();
	}

	/**
	 * @return whether at least one saved position contains an item
	 */
	public boolean hasAnyItem() {
		return this.getItemCount() > 0;
	}

	/**
	 * @return occupied position count, not the sum of stack sizes
	 */
	public int getItemCount() {
		int count = 0;

		for (ItemStack itemStack : this.items) {
			if (!isEmpty(itemStack)) {
				count++;
			}
		}

		return count;
	}

	/**
	 * Reads the live saved stack for inspection or rendering; callers must not mutate it directly.
	 * @param slot position to read, which may be null
	 * @return the stored stack, or null for an empty/invalid position
	 */
	public ItemStack getItem(Slot slot) {
		return slot == null ? null : this.items[slot.getIndex()];
	}

	/**
	 * Resolves a position's horizontal item orientation.
	 * @param slot position to inspect, which may be null
	 * @return saved facing, defaulting to north for a missing/vertical value
	 */
	public EnumFacing getFacing(Slot slot) {
		if (slot == null) {
			return EnumFacing.NORTH;
		}

		EnumFacing facing = this.facings[slot.getIndex()];
		return horizontalOrNorth(facing);
	}

	/**
	 * @return X or Z arrangement axis, or null when empty or occupied only by a singleton
	 */
	public EnumFacing.Axis getAxis() {
		return this.axis;
	}

	/**
	 * Provides a live stack for callers using the older one-item surface interface.
	 * @return the first occupied stack in centre, guest A, guest B order, or null when empty
	 */
	public ItemStack getCompatibilityItem() {
		if (!isEmpty(this.getItem(Slot.CENTER))) {
			return this.getItem(Slot.CENTER);
		}
		if (!isEmpty(this.getItem(Slot.GUEST_A))) {
			return this.getItem(Slot.GUEST_A);
		}

		return this.getItem(Slot.GUEST_B);
	}

	/**
	 * @return facing of the first occupied compatibility position, or north when empty
	 */
	public EnumFacing getCompatibilityFacing() {
		for (Slot slot : new Slot[]{Slot.CENTER, Slot.GUEST_A, Slot.GUEST_B}) {
			if (!isEmpty(this.getItem(slot))) {
				return this.getFacing(slot);
			}
		}

		return EnumFacing.NORTH;
	}

	/**
	 * Clears the arrangement and stores a one-item copy at the centre. Does not drop or return previous contents.
	 * @param itemStack replacement stack, or null/empty to clear the surface
	 * @param facing horizontal item facing; unsupported values fall back to north
	 */
	public void setSingleItem(ItemStack itemStack, EnumFacing facing) {
		this.clear();

		if (!isEmpty(itemStack)) {
			this.put(Slot.CENTER, copySingle(itemStack), facing);
		}
	}

	/**
	 * Removes the first occupied position in centre, guest A, guest B order.
	 * @return the removed saved stack, or null when empty
	 */
	public ItemStack removeCompatibilityItem() {
		for (Slot slot : new Slot[]{Slot.CENTER, Slot.GUEST_A, Slot.GUEST_B}) {
			if (!isEmpty(this.getItem(slot))) {
				return this.remove(slot);
			}
		}

		return null;
	}

	/**
	 * Removes one position without touching other displayed items; clears the axis when the last item is removed.
	 * @param slot position to remove, which may be null
	 * @return the removed saved stack, or null when absent
	 */
	public ItemStack remove(Slot slot) {
		if (slot == null) {
			return null;
		}

		int index = slot.getIndex();
		ItemStack itemStack = this.items[index];
		this.items[index] = null;
		this.facings[index] = EnumFacing.NORTH;

		if (!this.hasAnyItem()) {
			this.axis = null;
		}

		return itemStack;
	}

	/**
	 * Replaces a position with a one-item copy without reapplying grouping rules.
	 * @param slot position to replace; null is ignored
	 * @param itemStack replacement stack, or null/empty to clear that position
	 */
	public void replace(Slot slot, ItemStack itemStack) {
		if (slot == null) {
			return;
		}

		this.items[slot.getIndex()] = copySingle(itemStack);
	}

	/**
	 * Simulates placement on an independent arrangement copy without changing this setting or the offered stack.
	 * @param itemStack stack offered for placement
	 * @param facing intended horizontal item facing
	 * @param hitX local block X hit coordinate
	 * @param hitZ local block Z hit coordinate
	 * @param forcedAxis X/Z constraint, or null to choose an axis from the click
	 * @return whether a one-item insertion would be accepted by the grouping rules
	 */
	public boolean canInsert(ItemStack itemStack, EnumFacing facing, float hitX, float hitZ, EnumFacing.Axis forcedAxis) {
		SurfaceSetting copy = this.copy();
		return copy.insert(itemStack, facing, hitX, hitZ, forcedAxis);
	}

	/**
	 * Copies one offered item into a valid position, moving existing display positions when the grouping requires it. The caller consumes the held item after success.
	 * @param itemStack stack to copy without decrementing it
	 * @param facing intended horizontal item facing
	 * @param hitX local X hit coordinate in block units
	 * @param hitZ local Z hit coordinate in block units
	 * @param forcedAxis X/Z constraint, or null for automatic choice
	 * @return whether an item was added; no held inventory stack is decremented
	 */
	public boolean insert(ItemStack itemStack, EnumFacing facing, float hitX, float hitZ, EnumFacing.Axis forcedAxis) {
		if (isEmpty(itemStack)) {
			return false;
		}

		Category incoming = classify(itemStack);

		if (!this.hasAnyItem()) {
			this.axis = incoming == Category.SINGLETON ? null : chooseAxis(hitX, hitZ, facing, forcedAxis);

			if (incoming == Category.BOTTLE || incoming == Category.CENTREPIECE || incoming == Category.MEAL || incoming == Category.SINGLETON || incoming == Category.VASE) {
				this.put(Slot.CENTER, copySingle(itemStack), facing);
			} else {
				this.put(this.preferredGuest(hitX, hitZ, this.axis), copySingle(itemStack), facing);
			}

			return true;
		}

		if (this.hasCategory(Category.SINGLETON) || incoming == Category.SINGLETON) {
			return false;
		}

		if (this.axis == null) {
			this.axis = chooseAxis(hitX, hitZ, facing, forcedAxis);
		} else if (forcedAxis != null) {
			this.axis = forcedAxis;
		}

		Slot preferred = this.preferredGuest(hitX, hitZ, this.axis);

		if (incoming == Category.VASE || this.hasCategory(Category.VASE)) {
			return incoming == Category.VASE && this.insertVase(itemStack, facing, preferred);
		}

		if (incoming == Category.MEAL) {
			return this.insertMeal(itemStack, facing, preferred);
		}
		if (this.hasCategory(Category.MEAL)) {
			return this.insertBesideMeal(itemStack, facing);
		}
		if (incoming == Category.CENTREPIECE) {
			return this.insertCentrepiece(itemStack, facing);
		}
		if (incoming == Category.BOTTLE) {
			return this.insertBottle(itemStack, facing, preferred);
		}
		if (incoming == Category.DRINKWARE) {
			return this.insertDrinkware(itemStack, facing, preferred);
		}

		return false;
	}

	/**
	 * Finds an occupied footprint beneath a click, preferring the closest centre when footprints overlap.
	 * @param hitX local block X coordinate
	 * @param hitZ local block Z coordinate
	 * @return the targeted position, or null when no displayed footprint contains the click
	 */
	public Slot findTarget(float hitX, float hitZ) {
		Slot closest = null;
		double closestDistance = Double.MAX_VALUE;

		for (Slot slot : Slot.values()) {
			ItemStack itemStack = this.getItem(slot);

			if (isEmpty(itemStack)) {
				continue;
			}

			AxisAlignedBB bounds = this.getItemBounds(slot, itemStack);

			if (hitX >= bounds.minX - HIT_EPSILON && hitX <= bounds.maxX + HIT_EPSILON && hitZ >= bounds.minZ - HIT_EPSILON && hitZ <= bounds.maxZ + HIT_EPSILON) {
				double dx = hitX - (bounds.minX + bounds.maxX) / 2.0D;
				double dz = hitZ - (bounds.minZ + bounds.maxZ) / 2.0D;
				double distance = dx * dx + dz * dz;

				if (distance < closestDistance) {
					closest = slot;
					closestDistance = distance;
				}
			}
		}

		return closest;
	}

	/**
	 * Resolves one position along the arrangement's chosen axis.
	 * @param slot centre or guest position
	 * @return local block X coordinate of its placement point
	 */
	public double getX(Slot slot) {
		return this.axis == EnumFacing.Axis.X ? getSlotPosition(slot) : CENTER_POSITION;
	}

	/**
	 * Resolves one position along the arrangement's chosen axis.
	 * @param slot centre or guest position
	 * @return local block Z coordinate of its placement point
	 */
	public double getZ(Slot slot) {
		return this.axis == EnumFacing.Axis.Z ? getSlotPosition(slot) : CENTER_POSITION;
	}

	/**
	 * Finds the displayed item's oriented bounds at its saved position.
	 * @param slot occupied position
	 * @return bounds in local block X/Z coordinates with Y relative to the surface plane
	 */
	public AxisAlignedBB getItemBounds(Slot slot) {
		return this.getItemBounds(slot, this.getItem(slot));
	}

	/**
	 * @return the union of occupied item bounds, or null when the arrangement is empty
	 */
	public AxisAlignedBB getCombinedBounds() {
		AxisAlignedBB combined = null;

		for (Slot slot : Slot.values()) {
			if (isEmpty(this.getItem(slot))) {
				continue;
			}

			AxisAlignedBB bounds = this.getItemBounds(slot);
			combined = combined == null ? bounds : union(combined, bounds);
		}

		return combined;
	}

	/**
	 * Removes all stored references and resets facing/axis; the caller is responsible for returning or dropping any contents first.
	 */
	public void clear() {
		for (int i = 0; i < this.items.length; i++) {
			this.items[i] = null;
			this.facings[i] = EnumFacing.NORTH;
		}

		this.axis = null;
	}

	/**
	 * Replaces the arrangement from SurfaceItems/SurfaceAxis data, accepting legacy DisplayedItem/DisplayedFacing when no slot list exists.
	 * @param compound saved host data to read without modifying it
	 */
	public void readFromNBT(NBTTagCompound compound) {
		this.clear();

		if (compound.hasKey(ITEMS_TAG, 9)) {
			NBTTagList list = compound.getTagList(ITEMS_TAG, 10);

			for (int i = 0; i < list.tagCount(); i++) {
				NBTTagCompound itemTag = list.getCompoundTagAt(i);
				Slot slot = Slot.byIndex(itemTag.getByte("SurfaceSlot") & 255);
				ItemStack itemStack = new ItemStack(itemTag);

				if (!isEmpty(itemStack) && isEmpty(this.getItem(slot))) {
					EnumFacing facing = EnumFacing.byHorizontalIndex(itemTag.getByte("Facing") & 3);
					this.put(slot, itemStack, facing);
				}
			}

			if (compound.hasKey(AXIS_TAG, 1)) {
				this.axis = compound.getByte(AXIS_TAG) == 0 ? EnumFacing.Axis.X : EnumFacing.Axis.Z;
			}
		} else if (compound.hasKey("DisplayedItem", 10)) {
			ItemStack legacyItem = new ItemStack(compound.getCompoundTag("DisplayedItem"));
			EnumFacing facing = compound.hasKey("DisplayedFacing", 3) ? EnumFacing.byHorizontalIndex(compound.getInteger("DisplayedFacing") & 3) : EnumFacing.NORTH;

			if (!isEmpty(legacyItem)) {
				this.put(Slot.CENTER, legacyItem, facing);
			}
		}
	}

	/**
	 * Writes exact stacks, slot indices and facing, removing obsolete single-item tags and empty arrangement tags.
	 * @param compound destination host data to update
	 */
	public void writeToNBT(NBTTagCompound compound) {
		NBTTagList list = new NBTTagList();

		for (Slot slot : Slot.values()) {
			ItemStack itemStack = this.getItem(slot);

			if (isEmpty(itemStack)) {
				continue;
			}

			NBTTagCompound itemTag = new NBTTagCompound();
			itemStack.writeToNBT(itemTag);
			itemTag.setByte("SurfaceSlot", (byte) slot.getIndex());
			itemTag.setByte("Facing", (byte) this.getFacing(slot).getHorizontalIndex());
			list.appendTag(itemTag);
		}

		if (list.tagCount() > 0) {
			compound.setTag(ITEMS_TAG, list);

			if (this.axis != null) {
				compound.setByte(AXIS_TAG, (byte) (this.axis == EnumFacing.Axis.X ? 0 : 1));
			} else {
				compound.removeTag(AXIS_TAG);
			}
		} else {
			compound.removeTag(ITEMS_TAG);
			compound.removeTag(AXIS_TAG);
		}

		compound.removeTag("DisplayedItem");
		compound.removeTag("DisplayedFacing");
	}

	/**
	 * Resolves loose-surface grouping through the common item-descriptor registry.
	 * @param itemStack stack to inspect
	 * @return its descriptor's category, using the generic singleton fallback when unsupported
	 */
	public static Category classify(ItemStack itemStack) {
		return SurfaceContentRegistry.describe(itemStack).getCategory();
	}

	/**
	 * Tests whether an item uses a grouped loose-surface category rather than the generic singleton category.
	 * @param itemStack stack to inspect
	 * @return whether it is bottle, centrepiece, drinkware, meal or vase content
	 */
	public static boolean isSettingItem(ItemStack itemStack) {
		Category category = classify(itemStack);
		return category == Category.BOTTLE || category == Category.CENTREPIECE || category == Category.DRINKWARE || category == Category.MEAL || category == Category.VASE;
	}

	/**
	 * @return whether the arrangement contains a central decorative/light category item
	 */
	public boolean hasCentrepiece() {
		return this.hasCategory(Category.CENTREPIECE);
	}

	private boolean insertMeal(ItemStack itemStack, EnumFacing facing, Slot preferred) {
		if (this.hasCategory(Category.MEAL) || this.getItemCount() != 1) {
			return false;
		}

		Slot existingSlot = this.firstOccupiedSlot();
		Category existingCategory = classify(this.getItem(existingSlot));

		if (existingCategory != Category.BOTTLE && existingCategory != Category.DRINKWARE) {
			return false;
		}

		if (existingSlot == Slot.CENTER) {
			this.move(existingSlot, oppositeGuest(preferred));
			existingSlot = oppositeGuest(preferred);
		}

		this.put(oppositeGuest(existingSlot), copySingle(itemStack), facing);
		return true;
	}

	private boolean insertBesideMeal(ItemStack itemStack, EnumFacing facing) {
		if (this.getItemCount() != 1) {
			return false;
		}

		Category incoming = classify(itemStack);

		if (incoming != Category.BOTTLE && incoming != Category.DRINKWARE) {
			return false;
		}

		Slot mealSlot = this.findCategorySlot(Category.MEAL);

		if (mealSlot == Slot.CENTER) {
			mealSlot = Slot.GUEST_A;
			this.move(Slot.CENTER, mealSlot);
		}

		this.put(oppositeGuest(mealSlot), copySingle(itemStack), facing);
		return true;
	}

	private boolean insertVase(ItemStack itemStack, EnumFacing facing, Slot preferred) {
		if (this.getItemCount() != 1 || !this.hasCategory(Category.VASE)) {
			return false;
		}

		Slot existing = this.firstOccupiedSlot();
		if (existing == Slot.CENTER) {
			this.move(Slot.CENTER, oppositeGuest(preferred));
			existing = oppositeGuest(preferred);
		}

		this.put(oppositeGuest(existing), copySingle(itemStack), facing);
		return true;
	}

	private boolean insertBottle(ItemStack itemStack, EnumFacing facing, Slot preferred) {
		if (this.hasCategory(Category.CENTREPIECE)) {
			return false;
		}

		int bottleCount = this.countCategory(Category.BOTTLE);
		int drinkwareCount = this.countCategory(Category.DRINKWARE);

		if (bottleCount == 0 && drinkwareCount <= 2) {
			if (!isEmpty(this.getItem(Slot.CENTER)) && drinkwareCount == 1 && this.getItemCount() == 1) {
				this.move(Slot.CENTER, preferred);
			}

			if (isEmpty(this.getItem(Slot.CENTER))) {
				this.put(Slot.CENTER, copySingle(itemStack), facing);
				return true;
			}
		}

		if (bottleCount != 1 || drinkwareCount != 0 || this.getItemCount() != 1) {
			return false;
		}

		Slot oldBottleSlot = this.findCategorySlot(Category.BOTTLE);

		if (oldBottleSlot == Slot.CENTER) {
			this.move(Slot.CENTER, oppositeGuest(preferred));
			this.put(preferred, copySingle(itemStack), facing);
			return true;
		}

		Slot target = oppositeGuest(oldBottleSlot);

		if (isEmpty(this.getItem(target))) {
			this.put(target, copySingle(itemStack), facing);
			return true;
		}

		return false;
	}

	private boolean insertDrinkware(ItemStack itemStack, EnumFacing facing, Slot preferred) {
		int bottleCount = this.countCategory(Category.BOTTLE);
		int centrepieceCount = this.countCategory(Category.CENTREPIECE);
		int drinkwareCount = this.countCategory(Category.DRINKWARE);

		if (bottleCount + centrepieceCount > 1 || drinkwareCount >= 2) {
			return false;
		}

		if (bottleCount + centrepieceCount == 1) {
			Slot centerSlot = bottleCount == 1 ? this.findCategorySlot(Category.BOTTLE) : this.findCategorySlot(Category.CENTREPIECE);

			if (centerSlot != Slot.CENTER && this.getItemCount() == 1) {
				this.move(centerSlot, Slot.CENTER);
			}
		}

		if (bottleCount + centrepieceCount == 0 && drinkwareCount == 1 && this.getItemCount() == 1 && !isEmpty(this.getItem(Slot.CENTER))) {
			this.move(Slot.CENTER, oppositeGuest(preferred));
		}

		Slot target = preferred;

		if (!isEmpty(this.getItem(target))) {
			target = oppositeGuest(target);
		}

		if (!isEmpty(this.getItem(target))) {
			return false;
		}

		this.put(target, copySingle(itemStack), facing);
		return true;
	}

	private boolean insertCentrepiece(ItemStack itemStack, EnumFacing facing) {
		if (this.hasCategory(Category.BOTTLE) || this.hasCategory(Category.CENTREPIECE) || this.hasCategory(Category.MEAL) || this.countCategory(Category.DRINKWARE) > 2
				|| !isEmpty(this.getItem(Slot.CENTER))) {
			return false;
		}

		this.put(Slot.CENTER, copySingle(itemStack), facing);
		return true;
	}

	private AxisAlignedBB getItemBounds(Slot slot, ItemStack itemStack) {
		SurfaceContentRegistry.Descriptor descriptor = SurfaceContentRegistry.describe(itemStack);
		return descriptor.getBounds(this.getFacing(slot)).offset(this.getX(slot), 0.0D, this.getZ(slot));
	}

	private void put(Slot slot, ItemStack itemStack, EnumFacing facing) {
		this.items[slot.getIndex()] = itemStack;
		this.facings[slot.getIndex()] = horizontalOrNorth(facing);
	}

	private void move(Slot from, Slot to) {
		this.items[to.getIndex()] = this.items[from.getIndex()];
		this.facings[to.getIndex()] = this.facings[from.getIndex()];
		this.items[from.getIndex()] = null;
		this.facings[from.getIndex()] = EnumFacing.NORTH;
	}

	private boolean hasCategory(Category category) {
		return this.countCategory(category) > 0;
	}

	private int countCategory(Category category) {
		int count = 0;

		for (Slot slot : Slot.values()) {
			if (!isEmpty(this.getItem(slot)) && classify(this.getItem(slot)) == category) {
				count++;
			}
		}

		return count;
	}

	private Slot findCategorySlot(Category category) {
		for (Slot slot : Slot.values()) {
			if (!isEmpty(this.getItem(slot)) && classify(this.getItem(slot)) == category) {
				return slot;
			}
		}

		return null;
	}

	private Slot firstOccupiedSlot() {
		for (Slot slot : Slot.values()) {
			if (!isEmpty(this.getItem(slot))) {
				return slot;
			}
		}

		return null;
	}

	private Slot preferredGuest(float hitX, float hitZ, EnumFacing.Axis selectedAxis) {
		float coordinate = selectedAxis == EnumFacing.Axis.X ? hitX : hitZ;
		return coordinate < 0.5F ? Slot.GUEST_A : Slot.GUEST_B;
	}

	private SurfaceSetting copy() {
		SurfaceSetting copy = new SurfaceSetting();
		copy.axis = this.axis;

		for (Slot slot : Slot.values()) {
			if (!isEmpty(this.getItem(slot))) {
				copy.put(slot, this.getItem(slot).copy(), this.getFacing(slot));
			}
		}

		return copy;
	}

	private static EnumFacing.Axis chooseAxis(float hitX, float hitZ, EnumFacing facing, EnumFacing.Axis forcedAxis) {
		if (forcedAxis != null) {
			return forcedAxis;
		}

		float xDistance = Math.abs(hitX - 0.5F);
		float zDistance = Math.abs(hitZ - 0.5F);

		if (Math.max(xDistance, zDistance) > 0.10F) {
			return xDistance >= zDistance ? EnumFacing.Axis.X : EnumFacing.Axis.Z;
		}

		return facing != null && facing.getAxis().isHorizontal() ? facing.getAxis() : EnumFacing.Axis.X;
	}

	private static Slot oppositeGuest(Slot slot) {
		return slot == Slot.GUEST_A ? Slot.GUEST_B : Slot.GUEST_A;
	}

	private static double getSlotPosition(Slot slot) {
		switch (slot) {
			case GUEST_A :
				return GUEST_A_POSITION;
			case GUEST_B :
				return GUEST_B_POSITION;
			default :
				return CENTER_POSITION;
		}
	}

	private static ItemStack copySingle(ItemStack itemStack) {
		if (isEmpty(itemStack)) {
			return null;
		}

		ItemStack copy = itemStack.copy();
		copy.setCount(1);
		return copy;
	}

	private static EnumFacing horizontalOrNorth(EnumFacing facing) {
		return facing != null && facing.getAxis().isHorizontal() ? facing : EnumFacing.NORTH;
	}

	private static boolean isEmpty(ItemStack itemStack) {
		return itemStack == null || itemStack.getCount() <= 0;
	}

	private static AxisAlignedBB union(AxisAlignedBB first, AxisAlignedBB second) {
		return new AxisAlignedBB(Math.min(first.minX, second.minX), Math.min(first.minY, second.minY), Math.min(first.minZ, second.minZ), Math.max(first.maxX, second.maxX),
				Math.max(first.maxY, second.maxY), Math.max(first.maxZ, second.maxZ));
	}
}
