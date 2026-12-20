package zone.moddev.mc.skysfurniturecore.api.container;

import zone.moddev.mc.skysfurniturecore.api.storage.StorageBarrelTile;
import zone.moddev.mc.skysfurniturecore.api.vessel.BarrelContainer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;

/**
 * Server-backed vessel container exposing the storage-barrel tile and optional processing slots.
 */
public class ContainerBarrel extends BarrelContainer {

	/**
	 * Gets the exact vessel whose screen is open, used to validate server actions.
	 * @return vessel tile
	 */
	public StorageBarrelTile getBarrel() { return this.barrel; }
	private static final int DISPLAY_PROGRESS_TOTAL = 100;
	private static final int MAX_IN_PROGRESS_PERCENT = 99;

	private final StorageBarrelTile barrel;
	private int lastAgeProgress;
	private int lastAgeProgressTotal;
	private int lastSealed;

	/**
	 * Creates a fluid-only vessel container without player inventory slots.
	 * @param barrel target vessel
	 */
	public ContainerBarrel(StorageBarrelTile barrel) {
		this(barrel, null);
	}

	/**
	 * Creates a vessel container with processing slots only when enabled by its definition.
	 * @param barrel target vessel
	 * @param inventory player inventory, or null for fluid-only viewing
	 */
	public ContainerBarrel(StorageBarrelTile barrel, InventoryPlayer inventory) {
		super(barrel, inventory);
		this.barrel = barrel;
	}

	@Override
	public boolean canInteractWith(EntityPlayer playerIn) {
		return this.barrel != null && this.barrel.isUsableByPlayer(playerIn);
	}

	@Override
	public void detectAndSendChanges() {
		super.detectAndSendChanges();

		int ageProgress = this.getDisplayProgress(this.barrel.getAgeProgress(), this.barrel.getAgeProgressTotal());
		int ageProgressTotal = this.getDisplayProgressTotal(this.barrel.getAgeProgressTotal());

		this.sendFieldIfChanged(StorageBarrelTile.FIELD_AGE_PROGRESS, ageProgress, this.lastAgeProgress);
		this.sendFieldIfChanged(StorageBarrelTile.FIELD_AGE_PROGRESS_TOTAL, ageProgressTotal,
			this.lastAgeProgressTotal);
		this.sendFieldIfChanged(StorageBarrelTile.FIELD_SEALED, this.barrel.isSealed() ? 1 : 0,
			this.lastSealed);

		this.lastAgeProgress = ageProgress;
		this.lastAgeProgressTotal = ageProgressTotal;
		this.lastSealed = this.barrel.isSealed() ? 1 : 0;
	}

	@Override
	public void updateProgressBar(int id, int data) {
		this.barrel.setField(id, data);
	}

	private void sendFieldIfChanged(int field, int value, int previousValue) {
		if (value == previousValue) {
			return;
		}

		for (int i = 0; i < this.listeners.size(); i++) {
			this.listeners.get(i).sendWindowProperty(this, field, value);
		}
	}

	private int getDisplayProgress(int progress, int total) {
		if (total <= 0) {
			return 0;
		}

		return (int)Math.min(MAX_IN_PROGRESS_PERCENT, Math.max(0L, (long)progress * DISPLAY_PROGRESS_TOTAL / total));
	}

	private int getDisplayProgressTotal(int total) {
		return total > 0 ? DISPLAY_PROGRESS_TOTAL : 0;
	}
}
