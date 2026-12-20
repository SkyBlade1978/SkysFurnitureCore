package zone.moddev.mc.skysfurniturecore.client.gui;

import java.io.IOException;

import zone.moddev.mc.skysfurniturecore.api.container.ContainerStorageCell;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Scrollable client inventory view for a named storage cell of arbitrary supported capacity.
 */
@SideOnly(Side.CLIENT)
public final class GuiStorageCell extends GuiContainer {

	private final ContainerStorageCell menu;
	private GuiButton previous;
	private GuiButton next;

	/**
	 * Creates a cell screen sized to the visible inventory rows.
	 * @param menu synchronized storage-cell container
	 */
	public GuiStorageCell(ContainerStorageCell menu) {
		super(menu);
		this.menu = menu;
		this.xSize = 176;
		this.ySize = 114 + menu.getVisibleRows() * 18;
	}

	@Override
	public void initGui() {
		super.initGui();
		if (this.menu.getPageCount() > 1) {
			this.previous = this.addButton(new GuiButton(0, this.guiLeft + 116, this.guiTop + 3, 16, 12, "<"));
			this.next = this.addButton(new GuiButton(1, this.guiLeft + 152, this.guiTop + 3, 16, 12, ">"));
		}
	}

	@Override
	protected void actionPerformed(GuiButton button) throws IOException {
		int target = this.menu.getPage() + (button.id == 0 ? -1 : 1);
		if (target >= 0 && target < this.menu.getPageCount()) this.mc.playerController.sendEnchantPacket(this.menu.windowId, target);
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
		drawRect(this.guiLeft, this.guiTop, this.guiLeft + this.xSize, this.guiTop + this.ySize, 0xFF422B1B);
		drawRect(this.guiLeft + 3, this.guiTop + 3, this.guiLeft + this.xSize - 3, this.guiTop + this.ySize - 3, 0xFFD9B98A);
		for (Slot slot : this.menu.inventorySlots) {
			int x = this.guiLeft + slot.xPos - 1, y = this.guiTop + slot.yPos - 1;
			drawRect(x, y, x + 18, y + 18, 0xFF765034);
			drawRect(x + 1, y + 1, x + 17, y + 17, 0xFFC5A47C);
		}
		if (this.previous != null) {
			this.previous.enabled = this.menu.getPage() > 0;
			this.next.enabled = this.menu.getPage() + 1 < this.menu.getPageCount();
		}
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
		int width = this.menu.getPageCount() > 1 ? 104 : 160;
		this.fontRenderer.drawString(this.fontRenderer.trimStringToWidth(this.menu.getTitle(), width), 8, 6, 0xFF362316);
		if (this.menu.getPageCount() > 1) this.fontRenderer.drawString((this.menu.getPage() + 1) + "/" + this.menu.getPageCount(), 133, 5, 0xFF362316);
		this.fontRenderer.drawString(I18n.format("container.inventory"), 8, this.menu.getVisibleRows() * 18 + 20, 0xFF362316);
	}
}
