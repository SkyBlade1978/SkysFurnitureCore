package zone.moddev.mc.skysfurniturecore.client.render;

import java.io.IOException;

import zone.moddev.mc.skysfurniturecore.api.vessel.BarrelContainer;
import zone.moddev.mc.skysfurniturecore.api.vessel.BarrelTile;
import zone.moddev.mc.skysfurniturecore.api.vessel.FluidAgingRegistry;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraftforge.fluids.FluidStack;

/**
 * Client fluid-vessel screen using common vessel state without referencing a child mod's GUI classes.
 */
public final class CoreBarrelScreen extends GuiContainer {

	private final BarrelTile tile;

	/**
	 * Creates a vessel screen with optional batch inventory slots.
	 * @param tile target vessel
	 * @param inventory local player inventory
	 */
	public CoreBarrelScreen(BarrelTile tile, InventoryPlayer inventory) {
		this(tile, new BarrelContainer(tile, inventory));
	}

	private CoreBarrelScreen(BarrelTile tile, BarrelContainer container) {
		super(container);
		this.tile = tile;
		this.ySize = container.hasBatchSlots() ? 224 : 132;
	}

	@Override
	public void initGui() {
		super.initGui();
		this.buttonList.add(new GuiButton(0, this.guiLeft + 54, this.guiTop + 54, 68, 20, ""));
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		this.buttonList.get(0).displayString = text(this.tile.isSealed() ? "unseal" : "seal");
		super.drawScreen(mouseX, mouseY, partialTicks);
	}

	@Override
	protected void actionPerformed(GuiButton button) throws IOException {
		if (button.id == 0) this.mc.playerController.sendEnchantPacket(this.inventorySlots.windowId, 0);
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
		this.fontRenderer.drawString(I18n.format(this.tile.getContainerNameKey()), 8, 9, 0x333333);
		FluidStack fluid = this.tile.getFluid();
		String contents = fluid == null ? text("empty") : FluidAgingRegistry.getDisplayName(fluid) + "  " + fluid.amount + " mB";
		this.fontRenderer.drawString(contents, 8, 28, 0x333333);
		String status = this.tile.getBatchStatus();
		if (!status.isEmpty()) this.fontRenderer.drawString(text(status), 8, 116, 0x333333);
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
		drawRect(this.guiLeft, this.guiTop, this.guiLeft + this.xSize, this.guiTop + this.ySize, 0xFFC8B38A);
		for (Slot slot : this.inventorySlots.inventorySlots) {
			int x = this.guiLeft + slot.xPos;
			int y = this.guiTop + slot.yPos;
			drawRect(x - 1, y - 1, x + 17, y + 17, 0xFFA18B67);
		}
	}

	private static String text(String key) { return I18n.format("gui.skysfurniturecore.barrel." + key); }
}
