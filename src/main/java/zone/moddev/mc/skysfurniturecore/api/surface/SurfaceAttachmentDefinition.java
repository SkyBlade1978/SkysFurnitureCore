package zone.moddev.mc.skysfurniturecore.api.surface;

import java.util.Objects;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Describes a content mod's attachment without assigning a particular lamp, model or effect to it. */
public final class SurfaceAttachmentDefinition {

	private final String stateName;
	private final ItemStack item;
	private final int lightLevel;
	private final boolean embedded;
	private final boolean restoreLegacyItem;

	private SurfaceAttachmentDefinition(Builder builder) {
		this.stateName = builder.stateName;
		this.item = Objects.requireNonNull(builder.item, "Supply an attachment item").copy();
		this.item.setCount(1);
		this.lightLevel = builder.lightLevel;
		this.embedded = builder.embedded;
		this.restoreLegacyItem = builder.restoreLegacyItem;
	}

	/**
	 * Starts a dark, non-embedded attachment with a required item.
	 * @param stateName lower-case saved/model state identity; {@code none} is reserved for an empty host
	 * @return a new definition builder
	 * @throws IllegalArgumentException if the name is empty, reserved or contains unsupported characters
	 */
	public static Builder builder(String stateName) {
		return new Builder(stateName);
	}

	/**
	 * @return the stable attachment identity used by model states and saved host data
	 */
	public String getStateName() {
		return this.stateName;
	}

	/**
	 * @return the attachment's embedded block-light output, from 0 to 15
	 */
	public int getLightLevel() {
		return this.lightLevel;
	}

	/**
	 * @return whether this item may use a host's built-in attachment arrangement rather than only a loose display
	 */
	public boolean allowsEmbedding() {
		return this.embedded;
	}

	/**
	 * @return whether old state-only host data may recover a missing item from this definition
	 */
	public boolean restoresLegacyItem() {
		return this.restoreLegacyItem;
	}

	/**
	 * @return an independent one-item copy of the registered template, including its damage and NBT
	 */
	public ItemStack createItem() {
		return this.item.copy();
	}

	/**
	 * @return the inventory item used to classify this attachment
	 */
	public Item getItem() {
		return this.item.getItem();
	}

	/**
	 * Declares an attachment's item, saved state name, light level and opt-in embedding/recovery policies.
	 */
	public static final class Builder {
		private final String stateName;
		private ItemStack item;
		private int lightLevel;
		private boolean embedded;
		private boolean restoreLegacyItem;

		private Builder(String stateName) {
			if (stateName == null || !stateName.matches("[a-z0-9_]+") || stateName.equals("none")) {
				throw new IllegalArgumentException("Supply a non-empty attachment state name");
			}
			this.stateName = stateName;
		}

		/**
		 * Uses a block's inventory item as the attachment template.
		 * @param block non-null block with an inventory item
		 * @return this builder
		 */
		public Builder item(Block block) {
			return this.item(new ItemStack(Objects.requireNonNull(block)));
		}

		/**
		 * Copies an exact item template, including damage and NBT; the final definition stores a count of one.
		 * @param item non-empty stack with a valid item
		 * @return this builder
		 * @throws IllegalArgumentException if item is null, empty or has no item
		 */
		public Builder item(ItemStack item) {
			if (item == null || item.getCount() <= 0 || item.getItem() == null)
				throw new IllegalArgumentException("Invalid attachment item");
			this.item = item.copy();
			return this;
		}

		/**
		 * Sets embedded block-light output; defaults to zero.
		 * @param level light level from 0 to 15
		 * @return this builder
		 * @throws IllegalArgumentException if level is outside 0–15
		 */
		public Builder lightLevel(int level) {
			if (level < 0 || level > 15)
				throw new IllegalArgumentException("Light level must be in [0, 15]");
			this.lightLevel = level;
			return this;
		}

		/**
		 * Allows built-in host arrangements when the host's model-state set also supports this attachment name.
		 * @return this builder
		 */
		public Builder allowEmbedding() {
			this.embedded = true;
			return this;
		}

		/** Allows an old state-only save to recover its original item from this definition. */
		public Builder restoreLegacyItem() {
			this.restoreLegacyItem = true;
			return this;
		}

		/**
		 * Copies the required item template into an immutable attachment definition.
		 * @return the attachment definition
		 * @throws NullPointerException if no item template was supplied
		 */
		public SurfaceAttachmentDefinition build() {
			return new SurfaceAttachmentDefinition(this);
		}
	}
}
