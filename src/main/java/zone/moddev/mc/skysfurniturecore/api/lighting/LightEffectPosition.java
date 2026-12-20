package zone.moddev.mc.skysfurniturecore.api.lighting;

import java.util.Objects;

import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;

/** A model-space effect origin, rotated once for each horizontal block facing. */
public final class LightEffectPosition {

	private final Vec3d[] offsets = new Vec3d[4];

	private LightEffectPosition(Builder builder) {
		AxisAlignedBB point = new AxisAlignedBB(builder.x / 16, builder.height / 16, builder.z / 16, builder.x / 16, builder.height / 16, builder.z / 16);

		for (EnumFacing facing : EnumFacing.HORIZONTALS) {
			int rotation = facing.getHorizontalIndex() - builder.modelFacing.getHorizontalIndex() + EnumFacing.NORTH.getHorizontalIndex();
			AxisAlignedBB rotated = HorizontalFurnitureBlock.rotateNorthBounds(point, EnumFacing.byHorizontalIndex(rotation));
			this.offsets[facing.getHorizontalIndex()] = new Vec3d(rotated.minX, rotated.minY, rotated.minZ);
		}
	}

	/** @return a position builder starting at the block centre (8, 8, 8 pixels), facing north */
	public static Builder builder() {
		return new Builder();
	}

	/**
	 * Returns a precomputed position rotated from the model's orientation to the requested block facing.
	 *
	 * @param facing horizontal block facing
	 * @return position relative to the block's minimum corner, in block units rather than pixels
	 * @throws IllegalArgumentException if facing is vertical
	 */
	public Vec3d getOffset(EnumFacing facing) {
		if (!facing.getAxis().isHorizontal())
			throw new IllegalArgumentException("Effect facing must be horizontal");
		return this.offsets[facing.getHorizontalIndex()];
	}

	/** Defines an effect position in model pixels, where sixteen pixels equal one block. */
	public static final class Builder {
		private double x = 8, height = 8, z = 8;
		private EnumFacing modelFacing = EnumFacing.NORTH;

		/**
		 * Sets the X coordinate before rotation; defaults to 8.
		 *
		 * @param value finite pixel coordinate; values outside the block are allowed
		 * @return this builder
		 * @throws IllegalArgumentException if value is NaN or infinite
		 */
		public Builder xPixels(double value) {
			this.x = finite(value);
			return this;
		}

		/**
		 * Sets the height above the block's bottom face; defaults to 8.
		 *
		 * @param value finite height in pixels; values outside the block are allowed
		 * @return this builder
		 * @throws IllegalArgumentException if value is NaN or infinite
		 */
		public Builder heightPixels(double value) {
			this.height = finite(value);
			return this;
		}

		/**
		 * Sets the Z coordinate before rotation; defaults to 8.
		 *
		 * @param value finite pixel coordinate; values outside the block are allowed
		 * @return this builder
		 * @throws IllegalArgumentException if value is NaN or infinite
		 */
		public Builder zPixels(double value) {
			this.z = finite(value);
			return this;
		}

		/**
		 * Declares the orientation in which the supplied coordinates were authored; defaults to north.
		 *
		 * @param facing horizontal model orientation
		 * @return this builder
		 * @throws IllegalArgumentException if facing is vertical
		 * @throws NullPointerException if facing is null
		 */
		public Builder modelFacing(EnumFacing facing) {
			if (!Objects.requireNonNull(facing).getAxis().isHorizontal())
				throw new IllegalArgumentException("Model facing must be horizontal");
			this.modelFacing = facing;
			return this;
		}

		/** @return an effect position with all four horizontal rotations precomputed */
		public LightEffectPosition build() {
			return new LightEffectPosition(this);
		}

		private static double finite(double value) {
			if (!Double.isFinite(value))
				throw new IllegalArgumentException("Effect coordinates must be finite");
			return value;
		}
	}
}
