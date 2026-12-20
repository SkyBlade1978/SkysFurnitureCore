package zone.moddev.mc.skysfurniturecore.api.storage;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;

/** A fitted sign retains its exact item data and a single editable line. */
public final class FurnitureLabel {

	/**
	 * Maximum accepted label length in characters.
	 */
	public static final int MAX_LENGTH = 18;
	/**
	 * Unscaled label-board geometry centered horizontally at its anchor, in block units.
	 */
	public static final AxisAlignedBB BOARD = new AxisAlignedBB(-5.5D / 16, 0, -0.5D / 16,
		5.5D / 16, 1.75D / 16, 0.25D / 16);

	private ItemStack sign;
	private String text = "";
	private int revision;

	/**
	 * Recognizes a nonempty vanilla sign item stack.
	 * @param stack candidate item
	 * @return whether it can supply a furniture label
	 */
	public static boolean isSign(ItemStack stack) {
		return stack != null && stack.getCount() > 0 && stack.getItem() == Items.SIGN;
	}

	/**
	 * Builds the board's hit box at a horizontal face.
	 * @param anchor board's lower center in block-local units
	 * @param face outward horizontal face
	 * @param scale board scale multiplier
	 * @return oriented block-local hit box
	 */
	public static AxisAlignedBB bounds(Vec3d anchor, EnumFacing face, double scale) {
		double width = BOARD.maxX * scale;
		double top = anchor.y + BOARD.maxY * scale;
		double front = -BOARD.minZ * scale;
		double back = -BOARD.maxZ * scale;
		int x = face.getXOffset();
		int z = face.getZOffset();
		return x == 0
			? new AxisAlignedBB(anchor.x - width, anchor.y, anchor.z + z * back,
				anchor.x + width, top, anchor.z + z * front)
			: new AxisAlignedBB(anchor.x + x * back, anchor.y, anchor.z - width,
				anchor.x + x * front, top, anchor.z + width);
	}

	/** Treat the fitted sign as read-only. */
	public ItemStack getSign() {
		return this.sign;
	}

	/**
	 * Gets the filtered single-line label text.
	 * @return saved text, or an empty string without a sign
	 */
	public String getText() {
		return this.text;
	}

	/**
	 * Gets the in-memory change counter used to reject stale label edits.
	 * @return current revision
	 */
	public int getRevision() {
		return this.revision;
	}

	/**
	 * Copies one sign, filters unsupported characters and limits text length. Callers handle consumption and tile synchronization.
	 * @param sign sign item, or null to clear the label
	 * @param text non-null input text
	 */
	public void set(ItemStack sign, String text) {
		this.sign = isSign(sign) ? sign.copy() : null;
		if (this.sign != null) {
			this.sign.setCount(1);
		}

		String line = ChatAllowedCharacters.filterAllowedCharacters(text);
		this.text = this.sign == null ? "" : line.substring(0, Math.min(line.length(), MAX_LENGTH));
		this.revision++;
	}

	/**
	 * Clears the label and returns its stored sign.
	 * @return exact removed sign, or null
	 */
	public ItemStack remove() {
		ItemStack removed = this.sign;
		this.set(null, "");
		return removed;
	}

	/**
	 * Restores the label's sign and text through normal filtering.
	 * @param compound saved owner data
	 */
	public void readFromNBT(NBTTagCompound compound) {
		this.set(new ItemStack(compound.getCompoundTag("LabelSign")), compound.getString("LabelText"));
	}

	/**
	 * Writes the label's sign and text, removing both keys when empty.
	 * @param compound destination owner data
	 */
	public void writeToNBT(NBTTagCompound compound) {
		if (this.sign != null) {
			compound.setTag("LabelSign", this.sign.writeToNBT(new NBTTagCompound()));
			compound.setString("LabelText", this.text);
		} else {
			compound.removeTag("LabelSign");
			compound.removeTag("LabelText");
		}
	}
}
