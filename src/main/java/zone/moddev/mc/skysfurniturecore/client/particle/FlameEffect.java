package zone.moddev.mc.skysfurniturecore.client.particle;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;

import zone.moddev.mc.skysfurniturecore.api.lighting.LightDefinition;
import zone.moddev.mc.skysfurniturecore.api.lighting.LightEffectPosition;
import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Reusable flame and optional smoke effects; the child supplies the positions and visual settings. */
@SideOnly(Side.CLIENT)
public final class FlameEffect implements LightEffectRegistry.Effect {

	private final LightEffectPosition[] positions;
	private final float scale;
	private final int smokeChance;
	private final double smokeRise;

	private FlameEffect(Builder builder) {
		this.positions = builder.positions.toArray(new LightEffectPosition[0]);
		this.scale = builder.scale;
		this.smokeChance = builder.smokeChance;
		this.smokeRise = builder.smokeRise / 16;
	}

	/**
	 * Starts a unit-scale flame effect without smoke or positions.
	 * @return a builder requiring at least one flame position
	 */
	public static Builder builder() {
		return new Builder();
	}

	@Override
	public void tick(LightDefinition definition, IBlockState state, World world, BlockPos pos, Random random) {
		for (LightEffectPosition position : this.positions) {
			Vec3d offset = position.getOffset(state.getValue(HorizontalFurnitureBlock.FACING));
			double x = pos.getX() + offset.x;
			double y = pos.getY() + offset.y;
			double z = pos.getZ() + offset.z;

			if (this.smokeChance > 0 && random.nextInt(this.smokeChance) == 0) {
				world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, x, y + this.smokeRise, z, 0, 0, 0);
			}

			FlameParticle.spawn(world, x, y, z, this.scale);
		}
	}

	/**
	 * Collects flame origins and optional smoke parameters for client block-display ticks.
	 */
	public static final class Builder {
		private final List<LightEffectPosition> positions = new ArrayList<>();
		private float scale = 1;
		private int smokeChance;
		private double smokeRise;

		/**
		 * Adds one authored effect origin; multiple positions emit independently.
		 * @param position non-null model-space position with cached facing rotations
		 * @return this builder
		 */
		public Builder position(LightEffectPosition position) {
			this.positions.add(Objects.requireNonNull(position));
			return this;
		}

		/**
		 * Sets flame size relative to Core's standard flame; defaults to one.
		 * @param scale positive finite scale factor
		 * @return this builder
		 */
		public Builder flameScale(float scale) {
			if (!Float.isFinite(scale) || scale <= 0) throw new IllegalArgumentException("Flame scale must be positive and finite");
			this.scale = scale;
			return this;
		}

		/** Emit smoke once in this many display ticks, independently at each position. */
		public Builder smokeChance(int chance) {
			if (chance < 1) throw new IllegalArgumentException("Smoke chance must be positive");
			this.smokeChance = chance;
			return this;
		}

		/**
		 * Offsets smoke above each flame's origin; defaults to zero.
		 * @param rise finite non-negative vertical offset in pixels
		 * @return this builder
		 */
		public Builder smokeRisePixels(double rise) {
			if (!Double.isFinite(rise) || rise < 0) throw new IllegalArgumentException("Smoke rise must be non-negative and finite");
			this.smokeRise = rise;
			return this;
		}

		/**
		 * Copies the flame positions and visual parameters.
		 * @return the client flame callback
		 * @throws IllegalStateException if no position was supplied
		 */
		public FlameEffect build() {
			if (this.positions.isEmpty()) throw new IllegalStateException("Supply at least one flame position");
			return new FlameEffect(this);
		}
	}
}
