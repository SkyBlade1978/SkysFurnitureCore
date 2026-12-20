package zone.moddev.mc.skysfurniturecore.api.block;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

/**
 * Stores one exact plant item for a flower vessel, with persistence and client updates.
 */
public class FlowerContainerTile extends TileEntity {

	private ItemStack plant;

	/**
	 * Checks for a nonempty stored plant.
	 * @return whether a plant is present
	 */
	public boolean hasPlant() {
		return this.plant != null && this.plant.getCount() > 0;
	}

	/**
	 * Reads the live stored plant; treat it as read-only.
	 * @return plant stack, or null
	 */
	public ItemStack getPlant() {
		return this.plant;
	}

	/**
	 * Copies one plant and synchronizes the vessel. Callers handle inventory consumption.
	 * @param plantStack plant to store, or null to clear
	 */
	public void setPlant(ItemStack plantStack) {
		this.plant = plantStack == null ? null : plantStack.copy();

		if (this.plant != null) {
			this.plant.setCount(1);
		}

		this.markForUpdate();
	}

	/**
	 * Clears and synchronizes the plant slot.
	 * @return removed exact plant, or null
	 */
	public ItemStack removePlant() {
		ItemStack plantStack = this.plant;
		this.plant = null;
		this.markForUpdate();
		return plantStack;
	}

	@Override
	public void readFromNBT(NBTTagCompound compound) {
		super.readFromNBT(compound);

		if (compound.hasKey("Plant")) {
			this.plant = new ItemStack(compound.getCompoundTag("Plant"));
		} else {
			this.plant = null;
		}
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound compound) {
		super.writeToNBT(compound);

		if (this.hasPlant()) {
			NBTTagCompound plantTag = new NBTTagCompound();
			this.plant.writeToNBT(plantTag);
			compound.setTag("Plant", plantTag);
		} else {
			compound.removeTag("Plant");
		}

		return compound;
	}

	@Override
	public SPacketUpdateTileEntity getUpdatePacket() {
		return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag());
	}

	@Override
	public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
		this.readFromNBT(pkt.getNbtCompound());
		this.refreshRender();
	}

	@Override
	public NBTTagCompound getUpdateTag() {
		return this.writeToNBT(new NBTTagCompound());
	}

	private void markForUpdate() {
		this.markDirty();

		if (this.world != null && !this.world.isRemote) {
			this.world.notifyBlockUpdate(this.pos, this.world.getBlockState(this.pos),
				this.world.getBlockState(this.pos), 3);
		}
	}

	private void refreshRender() {
		if (this.world != null && this.world.isRemote && this.pos != null) {
			this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
		}
	}
}
