package zone.moddev.mc.skysfurniturecore.api.storage;

import zone.moddev.mc.skysfurniturecore.api.block.GridStorageBlock;
import zone.moddev.mc.skysfurniturecore.api.block.LoadedBlockActions;
import zone.moddev.mc.skysfurniturecore.api.block.StorageBlock;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;

/** A pointer, never another copy of the unit's inventories. Unloaded owners are not force-loaded. */
public final class StoragePartTile extends TileEntity {

	private BlockPos owner;

	/**
	 * Stores an immutable controller position and marks the part dirty.
	 * @param owner multipart storage controller position
	 */
	public void setOwner(BlockPos owner) {
		this.owner = owner.toImmutable();
		this.markDirty();
	}

	/**
	 * Gets the saved controller position without loading its chunk.
	 * @return owner position, or null if unassigned
	 */
	public BlockPos getOwnerPos() {
		return this.owner;
	}

	@Override
	public void onLoad() {
		super.onLoad();
		LoadedBlockActions.enqueue(this.world, this.pos, StoragePartTile::scheduleValidation);
	}

	private static void scheduleValidation(World world, BlockPos pos) {
		if (world.getTileEntity(pos) instanceof StoragePartTile) {
			world.scheduleUpdate(pos, world.getBlockState(pos).getBlock(), 20);
		}
	}

	/**
	 * Resolves a loaded valid controller and verifies this part falls inside its defined grid. Does not force-load chunks.
	 * @param access containing block access
	 * @return owner tile, or null for an invalid or unavailable owner
	 */
	public GridStorageTile getOwner(IBlockAccess access) {
		if (access == null || this.owner == null || this.owner.equals(this.pos)
				|| access instanceof World && !((World)access).isBlockLoaded(this.owner)) return null;
		TileEntity tile = access.getTileEntity(this.owner);
		if (!(tile instanceof GridStorageTile) || tile.isInvalid()) {
			return null;
		}
		if (!(access.getBlockState(this.owner).getBlock() instanceof GridStorageBlock)) {
			return null;
		}
		GridStorageTile storage = (GridStorageTile)tile;
		EnumFacing facing = access.getBlockState(this.owner).getValue(StorageBlock.FACING);
		BlockPos delta = this.pos.subtract(this.owner);
		EnumFacing right = facing.rotateYCCW();
		int column = delta.getX() * right.getXOffset() + delta.getZ() * right.getZOffset();
		return column >= 0 && column < storage.getLayout().getColumns() && delta.getY() >= 0
			&& delta.getY() < storage.getLayout().getHeightBlocks()
			&& GridStorageBlock.partPosition(this.owner, facing, column, delta.getY()).equals(this.pos)
			? storage : null;
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound tag) {
		super.writeToNBT(tag);
		if (this.owner != null) tag.setLong("Owner", this.owner.toLong());
		return tag;
	}

	@Override
	public void readFromNBT(NBTTagCompound tag) {
		super.readFromNBT(tag);
		this.owner = tag.hasKey("Owner", 4) ? BlockPos.fromLong(tag.getLong("Owner")) : null;
	}

	@Override
	public NBTTagCompound getUpdateTag() {
		return this.writeToNBT(new NBTTagCompound());
	}
	@Override
	public SPacketUpdateTileEntity getUpdatePacket() {
		return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag());
	}
	@Override
	public void onDataPacket(NetworkManager manager, SPacketUpdateTileEntity packet) {
		this.readFromNBT(packet.getNbtCompound());
	}

	@Override
	public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
		GridStorageTile owner = this.getOwner(this.world);
		return owner != null && owner.hasCapability(capability, facing);
	}

	@Override
	public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
		GridStorageTile owner = this.getOwner(this.world);
		return owner == null ? null : owner.getCapability(capability, facing);
	}
}
