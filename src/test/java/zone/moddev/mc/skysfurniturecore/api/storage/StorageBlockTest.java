package zone.moddev.mc.skysfurniturecore.api.storage;

import static org.junit.Assert.*;

import java.lang.reflect.Proxy;

import org.junit.BeforeClass;
import org.junit.Test;

import zone.moddev.mc.skysfurniturecore.api.block.StorageBlock;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceDefinition;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public class StorageBlockTest {

	private static final SurfaceDefinition TOP = SurfaceDefinition.builder("worktop").heightPixels(14).build();
	private static final StorageDefinition WITHOUT_TOP = definition(null);
	private static final StorageDefinition WITH_TOP = definition(TOP);

	private static StorageDefinition definition(SurfaceDefinition surface) {
		return StorageDefinition.builder()
			.interiorHeightPixels(14)
			.surface(surface)
			.drawer(DrawerDefinition.builder("linen").titleKey("Linen").inventoryRows(1)
				.frontBottomPixels(0).frontHeightPixels(4).build())
			.drawer(DrawerDefinition.builder("supplies").titleKey("Supplies").inventoryRows(2)
				.frontBottomPixels(4).frontHeightPixels(4).build())
			.drawer(DrawerDefinition.builder("tools").titleKey("Tools").inventoryRows(3)
				.frontBottomPixels(8).frontHeightPixels(4).build())
			.build();
	}

	@BeforeClass
	public static void bootstrap() {
		Bootstrap.register();
	}

	@Test
	public void namedSurfaceDimensionsAreCentredAndUsePixels() {
		SurfaceDefinition top = SurfaceDefinition.builder("top")
			.topWidthPixels(14).topDepthPixels(12).heightPixels(10).build();

		assertEquals(new AxisAlignedBB(1.0D / 16, 10.0D / 16, 2.0D / 16,
			15.0D / 16, 10.0D / 16, 14.0D / 16), top.getBounds());
		assertEquals(14, top.getTopWidthPixels(), 0);
		assertEquals(12, top.getTopDepthPixels(), 0);
		assertEquals(10, top.getHeightPixels(), 0);
	}

	@Test
	public void threeNamedDrawersShareOneInteriorWithoutGeometryOverrides() {
		ExampleStorage block = new PlainStorage();
		ExampleTile tile = new ExampleTile(WITHOUT_TOP);

		assertNull(block.getSurface());
		assertEquals(3, block.getDrawers().length);
		assertEquals(9, tile.getDrawer("linen").getSizeInventory());
		assertEquals(18, tile.getDrawer("supplies").getSizeInventory());
		assertEquals(27, tile.getDrawer("tools").getSizeInventory());
		assertEquals(new AxisAlignedBB(0, 0.25D, 0, 1, 0.5D, 1), block.getDrawers()[1].getBody(WITHOUT_TOP));
		assertEquals(0.25D, block.getDrawers()[1].getTravel(WITHOUT_TOP), 0);

		ItemStack apple = new ItemStack(Items.APPLE).setStackDisplayName("Stored separately");
		tile.getDrawer("supplies").setInventorySlotContents(17, apple);
		assertTrue(ItemStack.areItemStacksEqual(apple, tile.getDrawer("supplies").getStackInSlot(17)));
		assertTrue(tile.getDrawer("linen").getStackInSlot(0).isEmpty());
		assertTrue(tile.getDrawer("tools").getStackInSlot(0).isEmpty());

		DrawerDefinition[] returned = block.getDrawers();
		returned[0] = null;
		assertEquals("linen", block.getDrawers()[0].getKey());
	}

	@Test
	public void offsetSurfaceBoundsAndRenderOriginsRotateTogether() {
		SurfaceDefinition surface = SurfaceDefinition.builder("side")
			.topWidthPixels(4).topDepthPixels(6).heightPixels(14)
			.offsetXPixels(4).offsetZPixels(-2).build();

		assertEquals(new AxisAlignedBB(0.625D, 0.875D, 0.1875D, 0.875D, 0.875D, 0.5625D), surface.getBounds(EnumFacing.SOUTH));
		assertEquals(new AxisAlignedBB(0.125D, 0.875D, 0.4375D, 0.375D, 0.875D, 0.8125D), surface.getBounds(EnumFacing.NORTH));
		assertEquals(new AxisAlignedBB(0.1875D, 0.875D, 0.125D, 0.5625D, 0.875D, 0.375D), surface.getBounds(EnumFacing.EAST));
		assertEquals(new AxisAlignedBB(0.4375D, 0.875D, 0.625D, 0.8125D, 0.875D, 0.875D), surface.getBounds(EnumFacing.WEST));
		assertEquals(-0.25D, surface.getOffsetX(EnumFacing.NORTH), 0);
		assertEquals(0.125D, surface.getOffsetZ(EnumFacing.NORTH), 0);
	}

	@Test
	public void libraryBuildsAndSynchronisesEveryRegisteredOpenProperty() {
		ExampleStorage block = new ToppedStorage();
		ExampleTile tile = new ExampleTile(WITH_TOP);
		assertEquals(0.875D, tile.getSurfaceHeight(), 0);

		NBTTagCompound visualState = new NBTTagCompound();
		visualState.setBoolean("Open:supplies", true);
		tile.handleUpdateTag(visualState);

		for (EnumFacing facing : EnumFacing.Plane.HORIZONTAL) {
			IBlockState state = block.getDefaultState().withProperty(StorageBlock.FACING, facing);
			IBlockAccess world = (IBlockAccess)Proxy.newProxyInstance(IBlockAccess.class.getClassLoader(),
				new Class<?>[] { IBlockAccess.class }, (proxy, method, args) -> {
					if (method.getName().equals("getTileEntity")) return tile;
					if (method.getName().equals("getBlockState")) return state;
					throw new AssertionError("Unexpected world access: " + method.getName());
				});

			IBlockState actual = block.getActualState(state, world, BlockPos.ORIGIN);
			DrawerDefinition[] drawers = block.getDrawers();
			assertFalse(actual.getValue(drawers[0].getOpenProperty()));
			assertTrue(actual.getValue(drawers[1].getOpenProperty()));
			assertFalse(actual.getValue(drawers[2].getOpenProperty()));
			assertEquals("supplies_open", drawers[1].getOpenProperty().getName());

			AxisAlignedBB expected = ExampleStorage.rotateBox(new AxisAlignedBB(0, 0, 0, 1, 0.875D, 1.25D), facing);
			assertEquals(expected, block.getBoundingBox(state, world, BlockPos.ORIGIN));
			assertEquals(facing, block.getStateFromMeta(block.getMetaFromState(actual)).getValue(StorageBlock.FACING));
			assertFalse(block.getStateFromMeta(block.getMetaFromState(actual)).getValue(drawers[1].getOpenProperty()));
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void rejectsDrawerFacesOutsideTheDeclaredInterior() {
		StorageDefinition.builder().interiorHeightPixels(6)
			.drawer(DrawerDefinition.builder("invalid").frontBottomPixels(4).frontHeightPixels(4).build()).build();
	}

	private abstract static class ExampleStorage extends StorageBlock {
		ExampleStorage() { super(Material.WOOD, 5, 2); }

		@Override
		protected AxisAlignedBB[] getFrameBoxes(IBlockState state) {
			return new AxisAlignedBB[] { new AxisAlignedBB(0, 0, 0, 1, 0.875D, 1) };
		}

		@Override
		public TileEntity createTileEntity(World world, IBlockState state) {
			return new ExampleTile(this.getStorageDefinition());
		}

		static AxisAlignedBB rotateBox(AxisAlignedBB box, EnumFacing facing) {
			return rotate(box, facing);
		}
	}

	private static final class PlainStorage extends ExampleStorage {
		@Override protected StorageDefinition getStorageDefinition() { return WITHOUT_TOP; }
	}

	private static final class ToppedStorage extends ExampleStorage {
		@Override protected StorageDefinition getStorageDefinition() { return WITH_TOP; }
	}

	private static final class ExampleTile extends StorageTile {
		ExampleTile(StorageDefinition storage) { super(storage); }
	}
}
