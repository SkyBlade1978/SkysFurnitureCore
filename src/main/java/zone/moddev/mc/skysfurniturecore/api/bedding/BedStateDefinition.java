package zone.moddev.mc.skysfurniturecore.api.bedding;

import java.util.Objects;

import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;
import zone.moddev.mc.skysfurniturecore.api.upholstery.UpholsteryColourProperty;

import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IStringSerializable;
import net.minecraftforge.common.property.ExtendedBlockState;
import net.minecraftforge.common.property.IUnlistedProperty;

/** The compact bed codec uses facing in bits 0-1, part above it, optional side in bit 3. */
public final class BedStateDefinition {

	private final PropertyEnum<?> parts;
	private final PropertyEnum<?> sides;
	private final int fixedSide;
	private final int partMask;

	private BedStateDefinition(Builder builder) {
		this.parts = Objects.requireNonNull(builder.parts, "Supply the saved part property");
		this.sides = builder.sides;
		this.fixedSide = builder.fixedSide;
		int count = this.parts.getValueClass().getEnumConstants().length;
		if (count > 4 || this.sides != null && (this.sides.getValueClass().getEnumConstants().length > 2
				|| this.fixedSide < 0 && count > 2)) {
			throw new IllegalArgumentException("Bed properties must fit the existing four metadata bits");
		}
		this.partMask = count <= 2 ? 1 : 3;
	}

	/**
	 * Starts a bed metadata codec; provide the part property and optional side encoding.
	 * @return a new codec builder
	 */
	public static Builder builder() {
		return new Builder();
	}

	/**
	 * Creates listed facing/part/optional-side properties with an unlisted upholstery colour.
	 * @param block block that owns this state container
	 * @return the extended state container for this codec
	 */
	public BlockStateContainer createBlockState(Block block) {
		IProperty<?>[] properties = this.sides == null
			? new IProperty<?>[] {HorizontalFurnitureBlock.FACING, this.parts}
			: new IProperty<?>[] {HorizontalFurnitureBlock.FACING, this.parts, this.sides};
		return new ExtendedBlockState(block, properties, new IUnlistedProperty<?>[] {UpholsteryColourProperty.COLOUR});
	}

	/**
	 * Creates a south-facing state with the first part and configured default side.
	 * @param base state from the owning block's container
	 * @return the initial listed state
	 */
	public IBlockState defaultState(IBlockState base) {
		return this.decode(base, EnumFacing.SOUTH.getHorizontalIndex());
	}

	/**
	 * Decodes facing, part and optional side from the four saved metadata bits. Out-of-range part ordinals resolve to the first part.
	 * @param base state containing this codec's properties
	 * @param metadata saved metadata integer
	 * @return the decoded state
	 */
	public IBlockState decode(IBlockState base, int metadata) {
		IBlockState state = withOrdinal(base.withProperty(HorizontalFurnitureBlock.FACING,
			EnumFacing.byHorizontalIndex(metadata & 3)), this.parts, metadata >> 2 & this.partMask);
		if (this.sides != null) {
			state = withOrdinal(state, this.sides, this.fixedSide < 0 ? metadata >> 3 & 1 : this.fixedSide);
		}
		return state;
	}

	/**
	 * Encodes facing in bits 0–1, part above it and an optional variable side in bit three.
	 * @param state state containing this codec's properties
	 * @return saved metadata for the state
	 */
	public int encode(IBlockState state) {
		int metadata = state.getValue(HorizontalFurnitureBlock.FACING).getHorizontalIndex()
			+ state.getValue(this.parts).ordinal() * 4;
		return this.sides != null && this.fixedSide < 0 ? metadata + state.getValue(this.sides).ordinal() * 8 : metadata;
	}

	private static <P extends Enum<P> & IStringSerializable> IBlockState withOrdinal(
			IBlockState state, PropertyEnum<P> property, int index) {
		P[] values = property.getValueClass().getEnumConstants();
		return state.withProperty(property, values[index < values.length ? index : 0]);
	}

	/**
	 * Binds content-owned enum properties to the fixed four-bit Minecraft metadata layout.
	 */
	public static final class Builder {
		private PropertyEnum<?> parts;
		private PropertyEnum<?> sides;
		private int fixedSide = -1;

		/**
		 * Supplies the required part enum; its ordinal order is part of the save format.
		 * @param <P> serialisable part enum
		 * @param property part property with at most four values; at most two when sharing metadata with a variable side
		 * @return this builder
		 */
		public <P extends Enum<P> & IStringSerializable> Builder parts(PropertyEnum<P> property) {
			this.parts = property;
			return this;
		}

		/**
		 * Encodes a two-value side enum in bit three.
		 * @param <S> serialisable side enum
		 * @param property left/right property whose ordinal order must remain stable
		 * @return this builder
		 */
		public <S extends Enum<S> & IStringSerializable> Builder sides(PropertyEnum<S> property) {
			this.sides = property;
			this.fixedSide = -1;
			return this;
		}

		/** Retains a listed side property whose value was never encoded for this bed type. */
		public <S extends Enum<S> & IStringSerializable> Builder fixedSide(PropertyEnum<S> property, S side) {
			this.sides = property;
			this.fixedSide = Objects.requireNonNull(side).ordinal();
			return this;
		}

		/**
		 * Verifies that the supplied enum values fit the saved bit layout.
		 * @return the bed-state codec
		 * @throws NullPointerException if no part property was supplied
		 * @throws IllegalArgumentException if the properties exceed four metadata bits
		 */
		public BedStateDefinition build() {
			return new BedStateDefinition(this);
		}
	}
}
