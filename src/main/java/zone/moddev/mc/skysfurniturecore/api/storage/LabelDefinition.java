package zone.moddev.mc.skysfurniturecore.api.storage;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.Vec3d;

/** A label's attachment point and scale, shared by rendering and targeting. */
public final class LabelDefinition {
	private final double height, distance, flankDistance, scale;
	private LabelDefinition(Builder builder) {
		this.height = builder.height / 16;
		this.distance = builder.distance / 16;
		this.flankDistance = Double.isNaN(builder.flankDistance) ? this.distance : builder.flankDistance / 16;
		this.scale = builder.scale;
	}
	/**
	 * Starts a centred front label at height 8 pixels and radius 8 pixels, with unit scale.
	 * @return a new label builder
	 */
	public static Builder builder() { return new Builder(); }
	/**
	 * @return label drawing scale, independent of its anchor position
	 */
	public double getScale() { return this.scale; }
	/**
	 * Finds the label anchor for a chosen face of a rotated container.
	 * @param labelFace direction from the container centre towards the label
	 * @param containerFacing container's forward direction, or null to use the normal radius
	 * @return anchor relative to the block minimum corner in block units
	 */
	public Vec3d anchor(EnumFacing labelFace, EnumFacing containerFacing) {
		double radius = containerFacing != null && containerFacing.getAxis() != labelFace.getAxis() ? this.flankDistance : this.distance;
		return new Vec3d(0.5 + labelFace.getXOffset() * radius, this.height, 0.5 + labelFace.getZOffset() * radius);
	}
	/**
	 * Positions a label by its height and distance from the container centre, in model pixels.
	 */
	public static final class Builder {
		private double height = 8, distance = 8, flankDistance = Double.NaN, scale = 1;
		/**
		 * Sets label height above the block bottom; defaults to 8 pixels.
		 * @param height finite height in pixels
		 * @return this builder
		 */
		public Builder heightPixels(double height) { this.height = finite(height); return this; }
		/**
		 * Sets the anchor's front/back radius from the block centre; defaults to 8 pixels.
		 * @param distance finite radius in pixels
		 * @return this builder
		 */
		public Builder distanceFromCentrePixels(double distance) { this.distance = finite(distance); return this; }
		/**
		 * Sets the side-face radius; otherwise it uses the front/back radius.
		 * @param distance finite side radius in pixels
		 * @return this builder
		 */
		public Builder flankDistancePixels(double distance) { this.flankDistance = finite(distance); return this; }
		/**
		 * Sets label drawing scale; defaults to one.
		 * @param scale positive finite scale factor
		 * @return this builder
		 */
		public Builder scale(double scale) { if (finite(scale) <= 0) throw new IllegalArgumentException("Positive label scale required"); this.scale = scale; return this; }
		/**
		 * Resolves the optional side radius and converts pixel positions to block units.
		 * @return the label definition
		 */
		public LabelDefinition build() { return new LabelDefinition(this); }
		private static double finite(double value) { if (!Double.isFinite(value)) throw new IllegalArgumentException("Finite label dimensions required"); return value; }
	}
}
