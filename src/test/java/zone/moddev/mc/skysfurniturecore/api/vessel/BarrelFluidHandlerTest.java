package zone.moddev.mc.skysfurniturecore.api.vessel;

import net.minecraftforge.fluids.capability.IFluidHandler;
import org.junit.BeforeClass;
import org.junit.Test;

import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;

import static org.junit.Assert.*;

public class BarrelFluidHandlerTest {
	@BeforeClass
	public static void bootstrap() {
		Bootstrap.register();
	}

	@Test
	public void openedSubclassCanTransferAfterLoadingASealedSave() {
		ContentVessel source = new ContentVessel();
		source.readFromNBT(saved(128000, true));
		assertNull(source.getFluidHandler().drain(16000, false));
		source.setSealed(false);
		assertFalse(source.isSealed());
		FluidTank barrel = new FluidTank(16000);

		FluidStack preview = FluidUtil.tryFluidTransfer(barrel, source.getFluidHandler(), Integer.MAX_VALUE, false);
		assertNotNull("An opened content vessel must not retain its inherited seal", preview);
		assertEquals(16000, preview.amount);
		assertEquals(128000, source.getFluidAmount());
		assertEquals(0, barrel.getFluidAmount());

		FluidStack moved = FluidUtil.tryFluidTransfer(barrel, source.getFluidHandler(), Integer.MAX_VALUE, true);
		assertNotNull(moved);
		assertEquals(112000, source.getFluidAmount());
		assertEquals(16000, barrel.getFluidAmount());
		assertEquals(source.getFluid().tag, barrel.getFluid().tag);

		assertNotNull(FluidUtil.tryFluidTransfer(source.getFluidHandler(), barrel, Integer.MAX_VALUE, true));
		assertEquals(128000, source.getFluidAmount());
		assertEquals(0, barrel.getFluidAmount());
		assertEquals(24000, source.getFluid().tag.getInteger("FoudreAgeTicks"));
	}

	@Test
	public void subclassSealAlsoBlocksAnInheritedOpenTank() {
		ContentVessel source = new ContentVessel();
		source.readFromNBT(saved(8000, false));
		assertTrue(source.isSealed());
		assertEquals(0, source.getFluidHandler().fill(new FluidStack(FluidRegistry.WATER, 1000), false));
		assertNull(source.getFluidHandler().drain(1000, false));
		assertNull(source.getFluidHandler().drain(source.getFluid(), false));
		assertEquals(8000, source.getFluidAmount());

		source.readFromNBT(saved(0, false));
		assertTrue(source.isSealed());
		assertEquals(0, source.getFluidHandler().fill(new FluidStack(FluidRegistry.WATER, 1000), false));
	}

	@Test
	public void capabilityAllowsTaggedTopUpsWithoutMixingBatches() {
		BarrelTile barrel = new BarrelTile(16000);
		barrel.readFromNBT(saved(15925, false));
		IFluidHandler port = barrel.getFluidHandler();

		assertEquals(75, port.fill(new FluidStack(barrel.getFluid(), 1000), false));
		assertEquals(1, port.drain(1, false).amount);
		assertEquals(0, port.fill(new FluidStack(FluidRegistry.LAVA, 1), false));
		assertNull(port.drain(new FluidStack(FluidRegistry.LAVA, 1), false));
		assertEquals(15925, barrel.getFluidAmount());

		FluidStack different = new FluidStack(barrel.getFluid(), 1000);
		different.tag.setInteger("FoudreAgeTicks", 48000);
		assertEquals(0, port.fill(different, true));
		assertNull(port.drain(different, true));
		assertEquals(75, port.fill(new FluidStack(barrel.getFluid(), 1000), true));
		assertEquals(0, port.fill(new FluidStack(barrel.getFluid(), 1), false));
		assertEquals(24000, barrel.getFluid().tag.getInteger("FoudreAgeTicks"));

		barrel.readFromNBT(saved(8000, true));
		assertEquals(0, port.fill(new FluidStack(barrel.getFluid(), 1), false));
		assertNull(port.drain(1, false));
	}

	@Test
	public void ordinaryBarrelsStillEnforceTheirSealAndClearEmptySeals() {
		BarrelTile barrel = new BarrelTile(16000);
		barrel.readFromNBT(saved(8000, true));
		assertTrue(barrel.isSealed());
		assertNull(barrel.getFluidHandler().drain(1000, false));
		assertEquals(0, barrel.getFluidHandler().fill(new FluidStack(FluidRegistry.WATER, 1000), false));
		barrel.setSealed(false);
		assertNotNull(barrel.getFluidHandler().drain(1000, true));
		assertEquals(7000, barrel.getFluidAmount());

		barrel.readFromNBT(saved(0, true));
		assertFalse(barrel.isSealed());
		assertEquals(1000, barrel.getFluidHandler().fill(new FluidStack(FluidRegistry.WATER, 1000), true));
	}

	private static NBTTagCompound saved(int amount, boolean sealed) {
		NBTTagCompound saved = new NBTTagCompound();
		saved.setBoolean("Sealed", sealed);
		if (amount > 0) {
			FluidStack fluid = new FluidStack(FluidRegistry.WATER, amount);
			fluid.tag = new NBTTagCompound();
			fluid.tag.setInteger("FoudreAgeTicks", 24000);
			saved.setTag("Tank", fluid.writeToNBT(new NBTTagCompound()));
		}
		return saved;
	}

	/** A content mod supplies its own seal transitions while inheriting the tank capability. */
	private static final class ContentVessel extends BarrelTile {
		private boolean closed = true;

		ContentVessel() { super(128000); }

		@Override public boolean isSealed() { return this.closed; }
		@Override public void setSealed(boolean sealed) { this.closed = sealed; }
	}
}
