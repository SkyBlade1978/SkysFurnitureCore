package zone.moddev.mc.skysfurniturecore.api.storage;

import java.util.function.Predicate;
import java.util.Objects;

import net.minecraft.item.ItemStack;
import net.minecraft.util.math.AxisAlignedBB;

/** Content-owned grid positions and presentation, shared by item storage, hit detection and rendering. */
public final class DisplayGridDefinition {

	private final double[] columns;
	private final double[] rows;
	private final double depth;
	private final double wallItemDepth;
	private final double standingItemDepth;
	private final double scale;
	private final AxisAlignedBB frame;
	private final Predicate<ItemStack> accepts;

	private DisplayGridDefinition(Builder builder) {
		this.columns = builder.columns.clone();
		this.rows = builder.rows.clone();
		this.depth = builder.depth / 16;
		this.wallItemDepth = builder.wallItemDepth / 16;
		this.standingItemDepth = builder.standingItemDepth / 16;
		this.scale = builder.scale;
		this.frame = builder.frame;
		this.accepts = builder.accepts;
	}

	/**
	 * Starts a single centred slot with unit item scale and a full-block frame.
	 * @return a new grid builder
	 */
	public static Builder builder() { return new Builder(); }
	/**
	 * @return number of horizontal positions
	 */
	public int getColumns() { return this.columns.length; }
	/**
	 * @return number of vertical positions
	 */
	public int getRows() { return this.rows.length; }
	/**
	 * @return columns multiplied by rows
	 */
	public int getSlots() { return this.columns.length * this.rows.length; }
	/**
	 * Finds the horizontal coordinate of a stored item.
	 * @param slot valid zero-based row-major slot index
	 * @return X coordinate in local block units
	 */
	public double getX(int slot) { return this.columns[slot % this.columns.length] / 16; }
	/**
	 * Finds the height of a stored item.
	 * @param slot valid zero-based row-major slot index
	 * @return Y coordinate in local block units
	 */
	public double getY(int slot) { return this.rows[slot / this.columns.length] / 16; }
	/**
	 * @return physical frame depth in block units
	 */
	public double getDepth() { return this.depth; }
	/**
	 * @return uniform display scale for items in the grid
	 */
	public double getScale() { return this.scale; }
	/**
	 * @return unrotated frame bounds in local block units
	 */
	public AxisAlignedBB getFrame() { return this.frame; }
	/**
	 * Tests whether a non-empty stack may enter the grid.
	 * @param stack offered stack, which may be null
	 * @return false for null/empty stacks, otherwise the content predicate's result
	 */
	public boolean accepts(ItemStack stack) { return stack != null && stack.getCount() > 0 && this.accepts.test(stack); }
	/**
	 * Selects item placement depth for wall or freestanding installation.
	 * @param standing whether the rack is freestanding
	 * @param reversed whether the freestanding rack faces the opposite depth direction
	 * @return Z coordinate in local block units
	 */
	public double getItemDepth(boolean standing, boolean reversed) {
		return !standing ? this.wallItemDepth : reversed ? 1 - this.standingItemDepth : this.standingItemDepth;
	}

	/** Equal click bands keep a small displayed item accessible through the surrounding frame. */
	public int getSlotAt(double x, double y) {
		int column = Math.min(this.columns.length - 1, Math.max(0, (int)Math.floor(x * this.columns.length)));
		int row = Math.min(this.rows.length - 1, Math.max(0, (int)Math.floor(y * this.rows.length)));
		if (this.columns[0] > this.columns[this.columns.length - 1]) column = this.columns.length - 1 - column;
		if (this.rows[0] > this.rows[this.rows.length - 1]) row = this.rows.length - 1 - row;
		return row * this.columns.length + column;
	}

	/**
	 * Supplies row/column centres, installation depths, item scale and eligibility for a display grid.
	 */
	public static final class Builder {
		private double[] columns = {8};
		private double[] rows = {8};
		private double depth = 16;
		private double wallItemDepth = 8;
		private double standingItemDepth = 8;
		private double scale = 1;
		private AxisAlignedBB frame = new AxisAlignedBB(0, 0, 0, 1, 1, 1);
		private Predicate<ItemStack> accepts = stack -> true;

		private Builder() { }
		/**
		 * Sets horizontal slot centres; the supplied array is copied.
		 * @param columns finite X coordinates inside 0–16 pixels, in the desired column order
		 * @return this builder
		 */
		public Builder columnCentresPixels(double... columns) { this.columns = columns.clone(); return this; }
		/**
		 * Sets vertical slot centres; the supplied array is copied.
		 * @param rows finite Y coordinates inside 0–16 pixels, in the desired row order
		 * @return this builder
		 */
		public Builder rowCentresPixels(double... rows) { this.rows = rows.clone(); return this; }
		/**
		 * Sets physical depth; defaults to 16 pixels.
		 * @param depth finite depth in (0, 16]
		 * @return this builder
		 */
		public Builder frameDepthPixels(double depth) { this.depth = depth; return this; }
		/**
		 * Sets the Z coordinate of wall-mounted displayed items; defaults to 8 pixels.
		 * @param depth model-pixel Z coordinate
		 * @return this builder
		 */
		public Builder wallItemDepthPixels(double depth) { this.wallItemDepth = depth; return this; }
		/**
		 * Sets the Z coordinate of freestanding displayed items; defaults to 8 pixels.
		 * @param depth model-pixel Z coordinate before reverse-facing reflection
		 * @return this builder
		 */
		public Builder standingItemDepthPixels(double depth) { this.standingItemDepth = depth; return this; }
		/**
		 * Sets uniform item scale; defaults to one.
		 * @param scale positive finite factor
		 * @return this builder
		 */
		public Builder itemScale(double scale) { this.scale = scale; return this; }
		/**
		 * Overrides the full-block frame bounds.
		 * @param frame non-null box in local block units
		 * @return this builder
		 */
		public Builder frame(AxisAlignedBB frame) { this.frame = Objects.requireNonNull(frame); return this; }
		/**
		 * Restricts which items the grid stores; by default any non-empty stack is eligible.
		 * @param accepts non-null predicate that must not mutate the stack
		 * @return this builder
		 */
		public Builder accepts(Predicate<ItemStack> accepts) { this.accepts = Objects.requireNonNull(accepts); return this; }

		/**
		 * Validates grid capacity, centre positions, frame depth and scale.
		 * @return the immutable grid definition
		 * @throws IllegalArgumentException if capacity is not 1–216 or geometry/scale is invalid
		 */
		public DisplayGridDefinition build() {
			if (this.columns.length < 1 || this.rows.length < 1 || this.columns.length * this.rows.length > 216
					|| !Double.isFinite(this.depth) || this.depth <= 0 || this.depth > 16
					|| !Double.isFinite(this.scale) || this.scale <= 0) {
				throw new IllegalArgumentException("Display grids need 1-216 slots, positive depth and a finite scale");
			}
			for (double[] positions : new double[][] {this.columns, this.rows}) {
				for (double coordinate : positions) {
					if (!Double.isFinite(coordinate) || coordinate < 0 || coordinate > 16) {
						throw new IllegalArgumentException("Display grid centres must be inside their block");
					}
				}
			}
			return new DisplayGridDefinition(this);
		}
	}
}
