package zone.moddev.mc.skysfurniturecore.api.bedding;

import static org.junit.Assert.*;

import org.junit.BeforeClass;
import org.junit.Test;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.BlockPos;

public class BedStateDefinitionTest {

	private enum End implements IStringSerializable {
		FOOT, HEAD;
		@Override public String getName() { return this.name().toLowerCase(java.util.Locale.ROOT); }
	}

	private enum Side implements IStringSerializable {
		LEFT, RIGHT;
		@Override public String getName() { return this.name().toLowerCase(java.util.Locale.ROOT); }
	}

	private enum Canopy implements IStringSerializable {
		FOOT_LOWER, FOOT_UPPER, HEAD_LOWER, HEAD_UPPER;
		@Override public String getName() { return this.name().toLowerCase(java.util.Locale.ROOT); }
	}

	@BeforeClass
	public static void bootstrap() {
		Bootstrap.register();
	}

	@Test
	public void twoPartsAndTwoSidesUseExactlyFourMetadataBits() {
		PropertyEnum<End> part = PropertyEnum.create("part", End.class);
		PropertyEnum<Side> side = PropertyEnum.create("side", Side.class);
		BedStateDefinition states = BedStateDefinition.builder().parts(part).sides(side).build();
		IBlockState base = states.createBlockState(new Block(Material.WOOD)).getBaseState();
		for (int metadata = 0; metadata < 16; metadata++) {
			IBlockState decoded = states.decode(base, metadata);
			assertEquals(metadata, states.encode(decoded));
			assertEquals(End.values()[metadata / 4 % 2], decoded.getValue(part));
			assertEquals(Side.values()[metadata / 8], decoded.getValue(side));
			assertEquals(EnumFacing.byHorizontalIndex(metadata % 4), decoded.getValue(zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock.FACING));
		}
	}

	@Test
	public void singleBedsRetainTheListedSideWithoutSpendingItsMetadataBit() {
		PropertyEnum<End> part = PropertyEnum.create("part", End.class);
		PropertyEnum<Side> side = PropertyEnum.create("side", Side.class);
		BedStateDefinition states = BedStateDefinition.builder().parts(part).fixedSide(side, Side.LEFT).build();
		IBlockState base = states.createBlockState(new Block(Material.WOOD)).getBaseState();
		for (int metadata = 0; metadata < 16; metadata++) {
			assertEquals(metadata % 8, states.encode(states.decode(base, metadata)));
			assertEquals(Side.LEFT, states.decode(base, metadata).getValue(side));
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void fourPartBedsCannotAlsoEncodeASideInTheSameBlock() {
		BedStateDefinition.builder().parts(PropertyEnum.create("part", Canopy.class))
			.sides(PropertyEnum.create("side", Side.class)).build();
	}

	@Test
	public void columnsDeriveCellsSupportAndSleepingTargetsFromTheDeclaredFrame() {
		PropertyEnum<Canopy> part = PropertyEnum.create("part", Canopy.class);
		BedStateDefinition states = BedStateDefinition.builder().parts(part).build();
		Block block = new Block(Material.WOOD);
		IBlockState base = states.createBlockState(block).getBaseState();
		BedFrameDefinition frame = BedFrameDefinition.builder().widthPixels(14).canopyThicknessPixels(2).build();
		BedDefinition bed = BedDefinition.builder().frame(frame).root("custom_foot_lower").itemBlock(() -> block)
			.column("custom").rightBlocks(1)
				.foot(() -> base.withProperty(part, Canopy.FOOT_LOWER))
				.head(() -> base.withProperty(part, Canopy.HEAD_LOWER))
				.upperFoot(() -> base.withProperty(part, Canopy.FOOT_UPPER))
				.upperHead(() -> base.withProperty(part, Canopy.HEAD_UPPER)).add().build();
		assertEquals(4, bed.getCells().size());
		assertTrue(bed.getRoot().isFoot());
		assertTrue(bed.getRoot().needsSupport());
		assertFalse(bed.getCell("custom_head_upper").needsSupport());
		assertEquals("custom_head_lower", bed.getCell("custom_head_upper").getSleepingCellKey());
		assertEquals(new BlockPos(-1, 1, 1), bed.getCell("custom_head_upper").getOffset(EnumFacing.NORTH));
		assertEquals(frame.getBounds(BedFrameDefinition.End.HEAD, BedFrameDefinition.WidthPart.SINGLE,
			BedFrameDefinition.Level.UPPER), bed.getCell("custom_head_upper").getShape());
		BedDefinition hidden = bed.withoutPlacement();
		assertFalse(hidden.isPlaceable());
		assertSame(bed.getCells(), hidden.getCells());
		assertSame(block, hidden.getItemBlock());
	}
}
