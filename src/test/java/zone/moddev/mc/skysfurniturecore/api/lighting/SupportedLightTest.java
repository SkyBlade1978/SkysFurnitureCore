package zone.moddev.mc.skysfurniturecore.api.lighting;

import static org.junit.Assert.*;

import org.junit.BeforeClass;
import org.junit.Test;

import zone.moddev.mc.skysfurniturecore.api.block.LampBlock.Mount;

import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public class SupportedLightTest {

	@BeforeClass
	public static void bootstrap() {
		Bootstrap.register();
	}

	@Test
	public void independentLampNeedsNoCandleOrSconceCatalogue() {
		LightDefinition design = LightDefinition.builder()
			.geometry(LightGeometry.rotated(EnumFacing.NORTH, new AxisAlignedBB(.1, 0, .2, .7, .8, .6)))
			.mount(Mount.CEILING).brightness(7).link(LightDefinition.Link.ITEM, () -> Blocks.GLASS).build();
		SupportedLightBlock lamp = new SupportedLightBlock(Material.GLASS, 2, .5F) {
			@Override protected LightDefinition getLightDefinition() { return design; }
		};

		assertEquals(1, lamp.getBlockState().getProperties().size());
		assertNull(design.getUse(new ItemStack(Items.WATER_BUCKET)));
		assertNull(design.getPoweredTarget());
		assertSame(Mount.CEILING, design.getMount());
		assertSame(Item.getItemFromBlock(Blocks.GLASS), lamp.getDrops(null, BlockPos.ORIGIN, lamp.getDefaultState(), 0).get(0).getItem());
		assertEquals(7, lamp.getLightValue(lamp.getDefaultState(), null, BlockPos.ORIGIN));

		for (int meta = 0; meta < 16; meta++) {
			assertEquals(meta & 3, lamp.getMetaFromState(lamp.getStateFromMeta(meta)));
			assertSame(EnumFacing.byHorizontalIndex(meta), lamp.getStateFromMeta(meta).getValue(SupportedLightBlock.FACING));
		}
	}

	@Test
	public void contentDefinesActionsAndToolCostsWithoutChangingOtherLights() {
		LightDefinition.Builder builder = LightDefinition.builder().mount(Mount.WALL)
			.useTool(stack -> stack.getItem() == Items.STICK, LightDefinition.Link.LIT, 3)
			.useItem(stack -> stack.getItem() == Items.SNOWBALL, LightDefinition.Link.UNLIT)
			.poweredTransition(LightDefinition.Link.EXTRA, 7);
		LightDefinition definition = builder.build();
		builder.useItem(stack -> true, LightDefinition.Link.EMPTY);

		assertEquals(3, definition.getUse(new ItemStack(Items.STICK)).getToolDamage());
		assertSame(LightDefinition.Link.LIT, definition.getUse(new ItemStack(Items.STICK)).getTarget());
		assertEquals(0, definition.getUse(new ItemStack(Items.SNOWBALL)).getToolDamage());
		assertSame(LightDefinition.Link.EXTRA, definition.getPoweredTarget());
		assertEquals(7, definition.getPowerDelayTicks());
		assertNull(definition.getUse(new ItemStack(Items.APPLE)));
		assertNull(definition.getUse(new ItemStack(Items.STICK, 0)));
		assertNull(definition.getUse(null));
	}

	@Test
	public void modelPositionsRotateAndKeepTheirHeight() {
		LightEffectPosition floor = LightEffectPosition.builder().xPixels(6.5).heightPixels(6.7).zPixels(6.5).build();
		LightEffectPosition wall = LightEffectPosition.builder().xPixels(7.5).heightPixels(14.6).zPixels(1.5)
			.modelFacing(EnumFacing.SOUTH).build();

		assertPoint(floor, EnumFacing.NORTH, 6.5, 6.7, 6.5);
		assertPoint(floor, EnumFacing.EAST, 9.5, 6.7, 6.5);
		assertPoint(floor, EnumFacing.SOUTH, 9.5, 6.7, 9.5);
		assertPoint(floor, EnumFacing.WEST, 6.5, 6.7, 9.5);
		assertPoint(wall, EnumFacing.SOUTH, 7.5, 14.6, 1.5);
		assertPoint(wall, EnumFacing.WEST, 14.5, 14.6, 7.5);
		assertPoint(wall, EnumFacing.NORTH, 8.5, 14.6, 14.5);
		assertPoint(wall, EnumFacing.EAST, 1.5, 14.6, 8.5);
	}

	@Test
	public void everyModelOrientationHasAnUnrotatedOrigin() {
		for (EnumFacing facing : EnumFacing.Plane.HORIZONTAL) {
			LightEffectPosition point = LightEffectPosition.builder().xPixels(3).heightPixels(18).zPixels(5).modelFacing(facing).build();
			assertPoint(point, facing, 3, 18, 5);
		}
	}

	@Test
	public void invalidDefinitionValuesAreRejected() {
		assertThrows(IllegalArgumentException.class, () -> LightDefinition.builder().poweredTransition(LightDefinition.Link.LIT, 0));
		assertThrows(IllegalArgumentException.class, () -> LightDefinition.builder().useTool(stack -> true, LightDefinition.Link.LIT, -1));
		assertThrows(IllegalArgumentException.class, () -> LightEffectPosition.builder().heightPixels(Double.NaN));
		assertThrows(IllegalArgumentException.class, () -> LightEffectPosition.builder().modelFacing(EnumFacing.UP));
		assertThrows(IllegalArgumentException.class, () -> LightEffectPosition.builder().build().getOffset(EnumFacing.DOWN));
	}

	private static void assertPoint(LightEffectPosition position, EnumFacing facing, double x, double y, double z) {
		Vec3d offset = position.getOffset(facing);
		assertEquals(x / 16, offset.x, .00000001);
		assertEquals(y / 16, offset.y, .00000001);
		assertEquals(z / 16, offset.z, .00000001);
	}
}
