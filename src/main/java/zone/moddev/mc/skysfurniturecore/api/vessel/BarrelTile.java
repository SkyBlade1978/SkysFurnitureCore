package zone.moddev.mc.skysfurniturecore.api.vessel;

import java.util.Objects;
import javax.annotation.Nullable;

import zone.moddev.mc.skysfurniturecore.api.storage.FurnitureLabel;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

/**
 * Sealable fluid-vessel state with optional dry-goods storage and recipe processing. Fluid-only behavior is the default; subclasses and registrations opt into additional capabilities.
 */
public class BarrelTile extends TileEntity implements ITickable {

	/**
	 * Default tank capacity in millibuckets.
	 */
	public static final int DEFAULT_CAPACITY = Fluid.BUCKET_VOLUME;
	/**
	 * Container synchronization field for elapsed aging or batch ticks.
	 */
	public static final int FIELD_AGE_PROGRESS = 0;
	/**
	 * Container synchronization field for the current aging or batch duration.
	 */
	public static final int FIELD_AGE_PROGRESS_TOTAL = 1;
	/**
	 * Container synchronization field for the seal flag, encoded as zero or one.
	 */
	public static final int FIELD_SEALED = 2;
	/**
	 * NBT compound key for fluid data on vessel items.
	 */
	public static final String TANK_TAG = "Tank";

	private static final String SEALED_TAG = "Sealed";
	private static final String LABEL_TAG = "BarrelLabel";

	private final FluidTank tank;
	private VesselDefinition definition;
	private final IFluidHandler sealedFluidHandler = new SealedBarrelFluidHandler();
	private final BarrelBulkStorage bulkStorage = new BarrelBulkStorage(this);
	private final BarrelBatch batch = new BarrelBatch(this);
	private final FurnitureLabel label = new FurnitureLabel();
	private EnumFacing labelFacing = EnumFacing.NORTH;
	private boolean sealed;
	private int clientAgeProgress;
	private int clientAgeProgressTotal;

	/**
	 * Creates a fluid vessel with the default capacity and processing settings.
	 */
	public BarrelTile() {
		this(DEFAULT_CAPACITY);
	}

	/**
	 * Creates a fluid vessel with a specified capacity and otherwise default settings.
	 * @param capacity tank size in millibuckets
	 */
	public BarrelTile(int capacity) {
		this(VesselDefinition.builder().fluidCapacityMb(capacity).build());
	}

	/**
	 * Creates a vessel with matching block and tile configuration.
	 * @param definition non-null vessel definition
	 */
	public BarrelTile(VesselDefinition definition) {
		this.definition = Objects.requireNonNull(definition);
		this.tank = new BarrelFluidTank(this, definition.getCapacity());
		this.tank.setTileEntity(this);
	}

	@Override
	public void update() {
		if (this.world == null || this.world.isRemote || !this.isSealed()) {
			return;
		}

		FluidStack fluid = this.getFluidDirect();
		if (this.hasActiveBatch()) {
			this.batch.tick(fluid);
			return;
		}

		FluidAgingRegistry.Policy policy = FluidAgingRegistry.find(fluid);
		if (policy == null || !policy.canAgeFurther(fluid)) {
			return;
		}
		if (policy.age(fluid, 1)) {
			this.markForFluidUpdate();
		} else if (this.world.getTotalWorldTime() % 20L == 0L) {
			this.markDirty();
		}
	}

	/**
	 * Exposes the fluid handler that enforces sealing and vessel interaction rules.
	 * @return live fluid capability handler
	 */
	public IFluidHandler getFluidHandler() {
		return this.sealedFluidHandler;
	}

	/**
	 * Gets this vessel's dry-goods storage component.
	 * @return live storage component
	 */
	public BarrelBulkStorage getBulkStorage() {
		return this.bulkStorage;
	}

	/**
	 * Gets the persistent sign label attached to the vessel.
	 * @return live label state
	 */
	public FurnitureLabel getBarrelLabel() {
		return this.label;
	}

	/**
	 * Gets the horizontal side on which the label is displayed.
	 * @return saved label facing
	 */
	public EnumFacing getLabelFacing() {
		return this.labelFacing;
	}

	/**
	 * Sets a sign label on a horizontal face and schedules contents synchronization. The first label fixes its facing until removed.
	 * @param facing clicked horizontal face
	 * @param sign sign item to copy
	 * @param text label text
	 * @return false for an unsupported item or vertical face
	 */
	public boolean writeLabel(EnumFacing facing, ItemStack sign, String text) {
		if (!FurnitureLabel.isSign(sign) || !facing.getAxis().isHorizontal()) {
			return false;
		}

		if (this.label.getSign() == null) {
			this.labelFacing = facing;
		}
		this.label.set(sign, text);
		this.markForContentsUpdate();
		return true;
	}

	/**
	 * Detaches the label and schedules contents synchronization.
	 * @return stored sign item, or null if no label was present
	 */
	public ItemStack removeLabel() {
		ItemStack sign = this.label.remove();
		this.markForContentsUpdate();
		return sign;
	}

	/**
	 * Opts a subclass into dry-goods storage. The base fluid vessel returns false.
	 * @return whether dry-goods insertion is supported
	 */
	public boolean isBulkBarrel() { return false; }

	/** Return null for appliances with their own processing rules. */
	public ResourceLocation getAgingVesselType() { return BarrelRecipe.BARREL; }

	/** Both the vessel and a registered recipe must explicitly enable item processing. */
	public boolean isBatchProcessingEnabled() {
		ResourceLocation vessel = this.getAgingVesselType();
		return this.definition.allowsItemProcessing() && vessel != null && BarrelAgingRegistry.hasRecipes(vessel);
	}

	/**
	 * Gets the optional ingredient/result inventory. Slot availability is separately controlled by the processing definition.
	 * @return live batch inventory
	 */
	public ItemStackHandler getBatchInventory() { return this.batch.inventory(); }
	/**
	 * Gets the status key for an active batch.
	 * @return batch status, or an empty string when inactive
	 */
	public String getBatchStatus() { return this.hasActiveBatch() ? this.batch.status() : ""; }
	/**
	 * Checks whether ingredient or result items occupy batch storage.
	 * @return whether either slot contains items
	 */
	public boolean hasBatchItems() { return this.batch.hasItems(); }

	private boolean hasActiveBatch() {
		return this.batch.ownsSeal() && this.isBatchProcessingEnabled();
	}

	/**
	 * Checks the held ingredient against registered recipes and the vessel's fluid, seal and storage state.
	 * @param stack proposed ingredient
	 * @return whether it can be added now
	 */
	public boolean canAddBatchIngredient(ItemStack stack) {
		return this.isBatchProcessingEnabled() && !this.isSealed()
			&& this.bulkStorage.getCount() == 0
			&& BarrelAgingRegistry.acceptsIngredient(this.getAgingVesselType(), this.getFluidDirect(), stack);
	}

	/**
	 * Copies the tank's fluid, including amount and NBT.
	 * @return fluid copy, or null when empty
	 */
	@Nullable
	public FluidStack getFluid() {
		FluidStack fluid = this.tank.getFluid();
		return fluid == null ? null : fluid.copy();
	}

	/**
	 * Exposes the tank's live fluid for internal aging and processing. Changes require the appropriate update notification.
	 * @return live fluid, or null when empty
	 */
	@Nullable
	protected FluidStack getFluidDirect() {
		return this.tank.getFluid();
	}

	/**
	 * Gets the stored fluid volume.
	 * @return amount in millibuckets
	 */
	public int getFluidAmount() {
		return this.tank.getFluidAmount();
	}

	/**
	 * Gets the tank's maximum fluid volume.
	 * @return capacity in millibuckets
	 */
	public int getCapacity() {
		return this.tank.getCapacity();
	}

	/**
	 * Copies and sanitizes replacement tank data, then schedules synchronization. Nonempty fluid is rejected while dry goods are stored.
	 * @param fluid replacement fluid, or null to empty the tank
	 */
	protected void setFluid(@Nullable FluidStack fluid) {
		if (fluid != null && fluid.amount > 0 && this.bulkStorage.getCount() > 0) {
			return;
		}

		this.tank.setFluid(fluid == null ? null : fluid.copy());
		this.sanitizeFluid();
		this.markForFluidUpdate();
	}

	/**
	 * Gets the content mod's translated vessel title.
	 * @return translation key from the vessel definition
	 */
	public String getContainerNameKey() {
		return this.definition.getTitle();
	}

	/**
	 * Gets the content mod's dry-goods screen title.
	 * @return translation key from the vessel definition
	 */
	public String getBulkStorageTitleKey() {
		return this.definition.getBulkStorageTitle();
	}

	/**
	 * Checks fluid emptiness only; dry goods and batch inventory are separate.
	 * @return whether the tank contains no fluid
	 */
	public boolean isEmpty() {
		return this.getFluidAmount() <= 0;
	}

	/**
	 * Checks the effective seal flag; an empty fluid tank cannot remain sealed.
	 * @return whether the vessel is sealed and contains fluid
	 */
	public boolean isSealed() {
		return this.sealed && !this.isEmpty();
	}

	/**
	 * Checks whether the fluid tank is nonempty and currently open.
	 * @return whether sealing is allowed
	 */
	public boolean canSeal() {
		return !this.sealed && this.getFluidAmount() > 0;
	}

	/**
	 * Changes the seal state and updates batch/aging progress when opening or sealing. Sealing an empty tank is ignored. Call on the server.
	 * @param sealed desired seal state
	 */
	public void setSealed(boolean sealed) {
		if (sealed && !this.sealed && !this.canSeal()) {
			return;
		}

		if (this.sealed == sealed) {
			return;
		}

		boolean opening = this.sealed && !sealed;
		this.sealed = sealed;

		if (sealed && this.isBatchProcessingEnabled()) {
			FluidAgingRegistry.Policy policy = FluidAgingRegistry.find(this.getFluidDirect());
			this.batch.seal(this.getAgingVesselType(), this.getFluidDirect(),
				policy != null && policy.canAgeFurther(this.getFluidDirect()));
		} else if (opening) {
			this.batch.open();
			FluidAgingRegistry.Policy policy = FluidAgingRegistry.find(this.getFluidDirect());
			if (policy != null) policy.resetToCurrentLevel(this.getFluidDirect());
		}

		this.markForFluidUpdate();
	}

	/**
	 * Switches between open and sealed through the normal sealing rules.
	 */
	public void toggleSealed() {
		this.setSealed(!this.sealed);
	}

	/**
	 * Gets elapsed progress for the active batch or fluid-aging policy, using synchronized values on the client.
	 * @return elapsed ticks, or zero without an applicable policy
	 */
	public int getAgeProgress() {
		if (this.world != null && this.world.isRemote) {
			return this.clientAgeProgress;
		}

		if (this.hasActiveBatch()) return this.batch.elapsed();
		FluidAgingRegistry.Policy policy = FluidAgingRegistry.find(this.getFluidDirect());
		return policy == null ? 0 : policy.progress(this.getFluidDirect());
	}

	/**
	 * Gets the duration of the active batch or aging level, using synchronized values on the client.
	 * @return total ticks, or zero without an applicable policy
	 */
	public int getAgeProgressTotal() {
		if (this.world != null && this.world.isRemote) {
			return this.clientAgeProgressTotal;
		}

		if (this.hasActiveBatch()) return this.batch.duration();
		FluidAgingRegistry.Policy policy = FluidAgingRegistry.find(this.getFluidDirect());
		return policy == null ? 0 : policy.progressTotal(this.getFluidDirect());
	}

	/**
	 * Asks the fluid policy for the next aging level's display name.
	 * @return policy name, or an empty string when no policy exists
	 */
	public String getNextAgeLevelName() {
		FluidStack fluid = this.getFluid();
		FluidAgingRegistry.Policy policy = FluidAgingRegistry.find(fluid);
		return policy == null ? "" : policy.nextLevelName(fluid);
	}

	/**
	 * Checks that this tile still occupies its position and the player is within eight blocks.
	 * @param player player attempting access
	 * @return whether the screen may remain open
	 */
	public boolean isUsableByPlayer(EntityPlayer player) {
		return this.world.getTileEntity(this.pos) != this ? false
			: player.getDistanceSq(this.pos.getX() + 0.5D, this.pos.getY() + 0.5D,
				this.pos.getZ() + 0.5D) <= 64.0D;
	}

	/**
	 * Checks that a fluid stack and its fluid type exist; amount is not checked here.
	 * @param fluid proposed fluid
	 * @return whether it identifies a fluid
	 */
	public static boolean isAllowedFluid(@Nullable FluidStack fluid) {
		return fluid != null && fluid.getFluid() != null;
	}

	/**
	 * Reads fluid from a vessel item's saved tank compound.
	 * @param stack vessel item
	 * @return decoded fluid, or null without tank data
	 */
	@Nullable
	public static FluidStack getFluidFromItemStack(ItemStack stack) {
		NBTTagCompound tankTag = getTankTag(stack);
		return tankTag == null ? null : FluidStack.loadFluidStackFromNBT(tankTag);
	}

	/**
	 * Checks for the saved batch compound on a vessel item.
	 * @param stack candidate item
	 * @return whether batch data is present
	 */
	public static boolean hasBatchData(ItemStack stack) {
		return stack != null && stack.hasTagCompound() && stack.getTagCompound().hasKey(BarrelBatch.TAG, 10);
	}

	/**
	 * Writes fluid, seal and batch state to a vessel item, removing obsolete empty-state tags. Does not serialize dry goods or labels here.
	 * @param stack destination item; null is ignored
	 */
	public void writeToItemStack(ItemStack stack) {
		if (stack == null) {
			return;
		}

		NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();

		if (this.isEmpty()) {
			removeTankTag(stack);
			tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
		} else {
			tag.setTag(TANK_TAG, this.tank.writeToNBT(new NBTTagCompound()));
		}

		if (this.sealed && !this.isEmpty()) {
			tag.setBoolean(SEALED_TAG, true);
		} else {
			tag.removeTag(SEALED_TAG);
		}
		this.batch.write(tag);

		if (tag.isEmpty()) {
			stack.setTagCompound(null);
			return;
		}

		stack.setTagCompound(tag);
	}

	/**
	 * Restores fluid, seal and batch state from an item, sanitizes the tank and schedules synchronization. Does nothing while dry goods are stored.
	 * @param stack source item, or null for empty data
	 */
	public void readFromItemStack(ItemStack stack) {
		if (this.bulkStorage.getCount() > 0) {
			return;
		}

		this.batch.read(stack != null && stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound());
		NBTTagCompound tankTag = getTankTag(stack);

		if (tankTag == null) {
			this.tank.setFluid(null);
		} else {
			this.tank.readFromNBT(tankTag);
		}

		this.sanitizeFluid();
		this.sealed = stack != null && stack.hasTagCompound() && stack.getTagCompound().getBoolean(SEALED_TAG);
		this.clearSealIfEmpty();
		this.markForFluidUpdate();
	}

	/**
	 * Marks vessel contents dirty and schedules the normal client contents update.
	 */
	public void markForFluidUpdate() {
		this.markForContentsUpdate();
	}

	void markForContentsUpdate() {
		this.markDirty();

		if (this.world != null && !this.world.isRemote && this.pos != null) {
			IBlockState state = this.world.getBlockState(this.pos);
			this.world.notifyBlockUpdate(this.pos, state, state, 3);
			this.world.updateComparatorOutputLevel(this.pos, state.getBlock());
		}
	}

	@Override
	public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
		if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
			return this.itemPort(facing) != null;
		}

		return capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY
			|| super.hasCapability(capability, facing);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
		if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
			return (T)this.itemPort(facing);
		}

		if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
			return (T)this.getFluidHandler();
		}

		return super.getCapability(capability, facing);
	}

	private IItemHandler itemPort(EnumFacing facing) {
		if ((this.getFluidAmount() > 0 || this.hasBatchItems()) && this.isBatchProcessingEnabled()) {
			if (facing == EnumFacing.UP) return this.batch.input();
			if (facing == EnumFacing.DOWN) return this.batch.output();
			return null;
		}
		return this.isBulkBarrel() ? this.bulkStorage.getPort(facing) : null;
	}

	@Override
	public void readFromNBT(NBTTagCompound compound) {
		super.readFromNBT(compound);

		if (this.getClass() == BarrelTile.class) {
			VesselDefinition.Builder settings = VesselDefinition.builder()
				.fluidCapacityMb(compound.getInteger("VesselCapacity") > 0 ? compound.getInteger("VesselCapacity") : this.getCapacity())
				.titleKey(compound.hasKey("VesselTitle", 8) ? compound.getString("VesselTitle") : this.definition.getTitle())
				.bulkStorageTitleKey(compound.hasKey("VesselBulkTitle", 8)
					? compound.getString("VesselBulkTitle") : this.definition.getBulkStorageTitle());
			if (compound.getBoolean("VesselItemProcessing") || this.definition.allowsItemProcessing()) settings.allowItemProcessing();
			this.definition = settings.build();
		}
		if (this.getClass() == BarrelTile.class && compound.getInteger("VesselCapacity") > 0) {
			this.tank.setCapacity(compound.getInteger("VesselCapacity"));
		}
		if (compound.hasKey(TANK_TAG, 10)) {
			this.tank.readFromNBT(compound.getCompoundTag(TANK_TAG));
		} else {
			this.tank.setFluid(null);
		}

		this.sanitizeFluid();
		this.sealed = compound.getBoolean(SEALED_TAG);
		this.clearSealIfEmpty();
		this.bulkStorage.readFromNBT(compound);
		this.batch.read(compound);
		NBTTagCompound labelTag = compound.getCompoundTag(LABEL_TAG);
		this.label.readFromNBT(labelTag);
		this.labelFacing = labelTag.hasKey("Facing", 1) ? EnumFacing.byHorizontalIndex(labelTag.getByte("Facing")) : EnumFacing.NORTH;
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound compound) {
		super.writeToNBT(compound);
		if (this.getClass() == BarrelTile.class) {
			compound.setBoolean("VesselItemProcessing", this.definition.allowsItemProcessing());
			compound.setString("VesselTitle", this.definition.getTitle());
			compound.setString("VesselBulkTitle", this.definition.getBulkStorageTitle());
		}
		if (this.getClass() == BarrelTile.class && this.getCapacity() != DEFAULT_CAPACITY) {
			compound.setInteger("VesselCapacity", this.getCapacity());
		}
		compound.setTag(TANK_TAG, this.tank.writeToNBT(new NBTTagCompound()));
		compound.setBoolean(SEALED_TAG, this.sealed && !this.isEmpty());
		this.bulkStorage.writeToNBT(compound);
		this.batch.write(compound);
		if (this.label.getSign() != null) {
			NBTTagCompound labelTag = new NBTTagCompound();
			this.label.writeToNBT(labelTag);
			labelTag.setByte("Facing", (byte)this.labelFacing.getHorizontalIndex());
			compound.setTag(LABEL_TAG, labelTag);
		} else {
			compound.removeTag(LABEL_TAG);
		}
		return compound;
	}

	/**
	 * Reads one of the three integer fields synchronized by the barrel container.
	 * @param id field identifier
	 * @return current value, or zero for an unknown field
	 */
	public int getField(int id) {
		switch (id) {
		case FIELD_AGE_PROGRESS:
			return this.getAgeProgress();
		case FIELD_AGE_PROGRESS_TOTAL:
			return this.getAgeProgressTotal();
		case FIELD_SEALED:
			return this.isSealed() ? 1 : 0;
		default:
			return 0;
		}
	}

	/**
	 * Applies a synchronized progress, duration or seal value on the client.
	 * @param id field identifier
	 * @param value received integer value
	 */
	public void setField(int id, int value) {
		switch (id) {
		case FIELD_AGE_PROGRESS:
			this.clientAgeProgress = value;
			break;
		case FIELD_AGE_PROGRESS_TOTAL:
			this.clientAgeProgressTotal = value;
			break;
		case FIELD_SEALED:
			this.sealed = value != 0;
			break;
		default:
			break;
		}
	}

	/**
	 * Gets the number of synchronized integer fields.
	 * @return three fields: elapsed ticks, total ticks and sealed state
	 */
	public int getFieldCount() {
		return 3;
	}

	@Override
	public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
		return oldState.getBlock() != newState.getBlock();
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

	private void sanitizeFluid() {
		FluidStack fluid = this.tank.getFluid();

		if (fluid == null) {
			this.clearSealIfEmpty();
			return;
		}

		if (!isAllowedFluid(fluid) || fluid.amount <= 0) {
			this.tank.setFluid(null);
			this.clearSealIfEmpty();
			return;
		}

		if (fluid.amount > this.tank.getCapacity()) {
			fluid.amount = this.tank.getCapacity();
		}
	}

	private void clearSealIfEmpty() {
		if (this.sealed && this.getFluidAmount() <= 0) {
			this.sealed = false;
		}
	}

	private void refreshRender() {
		if (this.world != null && this.world.isRemote && this.pos != null) {
			this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
		}
	}

	@Nullable
	private static NBTTagCompound getTankTag(ItemStack stack) {
		return stack != null && stack.hasTagCompound() && stack.getTagCompound().hasKey(TANK_TAG, 10)
			? stack.getTagCompound().getCompoundTag(TANK_TAG) : null;
	}

	private static void removeTankTag(ItemStack stack) {
		if (stack == null || !stack.hasTagCompound()) {
			return;
		}

		stack.getTagCompound().removeTag(TANK_TAG);

		if (stack.getTagCompound().isEmpty()) {
			stack.setTagCompound(null);
		}
	}

	private final class SealedBarrelFluidHandler implements IFluidHandler {
		@Override
		public IFluidTankProperties[] getTankProperties() {
			return BarrelTile.this.bulkStorage.getCount() > 0
				? new IFluidTankProperties[0] : BarrelTile.this.tank.getTankProperties();
		}

		@Override
		public int fill(FluidStack resource, boolean doFill) {
			boolean staleSeal = BarrelTile.this.sealed && BarrelTile.this.isEmpty();

			if (BarrelTile.this.bulkStorage.getCount() > 0 || BarrelTile.this.isSealed()) {
				return 0;
			}

			int filled = BarrelTile.this.tank.fill(resource, doFill);

			if (doFill && staleSeal && filled > 0) {
				BarrelTile.this.sealed = false;
				BarrelTile.this.markForFluidUpdate();
			}

			return filled;
		}

		@Override
		@Nullable
		public FluidStack drain(FluidStack resource, boolean doDrain) {
			return BarrelTile.this.isSealed() ? null : BarrelTile.this.tank.drain(resource, doDrain);
		}

		@Override
		@Nullable
		public FluidStack drain(int maxDrain, boolean doDrain) {
			return BarrelTile.this.isSealed() ? null : BarrelTile.this.tank.drain(maxDrain, doDrain);
		}
	}

	private static class BarrelFluidTank extends FluidTank {
		private final BarrelTile owner;

		BarrelFluidTank(BarrelTile owner, int capacity) {
			super(capacity);
			this.owner = owner;
		}

		@Override
		public boolean canFillFluidType(FluidStack fluid) {
			return BarrelTile.isAllowedFluid(fluid);
		}

		@Override
		protected void onContentsChanged() {
			this.owner.markForFluidUpdate();
		}
	}
}
