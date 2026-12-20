package zone.moddev.mc.skysfurniturecore.api.lighting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.function.BiFunction;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import zone.moddev.mc.skysfurniturecore.api.block.LampBlock.Mount;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/**
 * Geometry, brightness, related block variants and interaction rules for one registered light block.
 * Define each form separately and link it to the forms it can become, such as lit, unlit or wall-mounted.
 * Block suppliers are resolved when an interaction needs them, so related blocks can be registered in any order.
 *
 * <p>Held-item actions and insertion have different meanings: {@link Builder#useItem(Predicate, LightDefinition.Link)} changes the light without consuming the item,
 * while {@link Builder#insert(Predicate, Supplier)} installs one item into a mount outside Creative mode.
 */
public final class LightDefinition {

	/**
	 * Roles by which one light definition resolves its related blocks lazily; role names are not saved registry IDs.
	 */
	public enum Link {
		/** Wall-mounted form used when placing against a side face. */
		WALL,

		/** Empty mount left after removing its contents, in the mount's current orientation. */
		EMPTY,

		/** Block whose item represents the empty frame in drops. */
		HOLDER_ITEM,

		/** Block whose item represents this light for inventory and pick-block operations. */
		ITEM,

		/** Block whose item represents an individual removable light source. */
		CONTENT,

		/** Active or burning form selected by ignition. */
		LIT,

		/** Inactive or extinguished form selected by extinguishing. */
		UNLIT,

		/** Additional variant used by mount-specific interactions, such as a second light source. */
		EXTRA
	}
	private final Map<Link, Supplier<Block>> links;
	private final List<Insertion> insertions;
	private final Predicate<ItemStack> holderItems;
	private final Predicate<ItemStack> sourceItems;
	private final BiFunction<Integer, Boolean, Block> count, wallCount;
	private final IntFunction<Block> signal;
	private final int capacity;
	private final LightGeometry geometry;
	private final ResourceLocation effectKey;
	private final int contentCount;
	private final int brightness;
	private final Predicate<ItemStack> ignoredItems;
	private final Mount mount;
	private final List<Use> uses;
	private final Link poweredTarget;
	private final int powerDelayTicks;

	private LightDefinition(Builder builder) {
		this.links = Collections.unmodifiableMap(new EnumMap<>(builder.links));
		this.insertions = Collections.unmodifiableList(new ArrayList<>(builder.insertions));
		this.holderItems = builder.holderItems;
		this.sourceItems = builder.sourceItems;
		this.count = builder.count;
		this.wallCount = builder.wallCount;
		this.signal = builder.signal;
		this.capacity = builder.capacity;
		this.geometry = builder.geometry;
		this.effectKey = builder.effectKey;
		this.contentCount = builder.contentCount;
		this.brightness = builder.brightness;
		this.ignoredItems = builder.ignoredItems;
		this.mount = builder.mount;
		this.uses = Collections.unmodifiableList(new ArrayList<>(builder.uses));
		this.poweredTarget = builder.poweredTarget;
		this.powerDelayTicks = builder.powerDelayTicks;
	}

	/**
	 * Starts a definition with no links or actions, zero brightness, one source and a capacity of one.
	 *
	 * @return a new builder; supply geometry before using the definition on a block
	 */
	public static Builder builder() {
		return new Builder();
	}

	/**
	 * Resolves a related block when it is needed rather than during construction.
	 *
	 * @param link role to resolve
	 * @return the linked block, or null if the role is unbound or its supplier returns null
	 */
	public Block get(Link link) {
		Supplier<Block> block = this.links.get(link);
		return block == null ? null : block.get();
	}

	/**
	 * Resolves the mount variant for a source count and active state.
	 *
	 * @param count requested number of sources; passed unchanged to the registered resolver
	 * @param lit whether the sources are active
	 * @return the resolved block, or null when no matching variant is provided
	 */
	public Block forCount(int count, boolean lit) {
		return this.count.apply(count, lit);
	}

	/**
	 * Resolves the wall-mounted form for a source count and active state.
	 *
	 * @param count requested number of sources
	 * @param lit whether the sources are active
	 * @return the resolved wall block, or null when no matching variant is provided
	 */
	public Block wallForCount(int count, boolean lit) {
		return this.wallCount.apply(count, lit);
	}

	/**
	 * Resolves a variant for a redstone signal strength.
	 *
	 * @param signal signal strength supplied by the block; passed unchanged to the resolver
	 * @return the resolved block, or null when no matching variant is provided
	 */
	public Block forSignal(int signal) {
		return this.signal.apply(signal);
	}

	/** @return the maximum source count accepted by a counted mount */
	public int getCapacity() {
		return this.capacity;
	}

	/**
	 * Returns the facing-specific selection, click and collision shapes.
	 *
	 * @return the geometry supplied by the content block
	 * @throws NullPointerException if the builder did not supply geometry
	 */
	public LightGeometry getGeometry() {
		return Objects.requireNonNull(this.geometry, "Supply light geometry before using a block");
	}

	/** @return the client effect registry key, or null if no effect key was supplied */
	public ResourceLocation getEffectKey() {
		return this.effectKey;
	}

	/** @return the source count represented by this block variant, independently of its maximum capacity */
	public int getContentCount() {
		return this.contentCount;
	}

	/** @return the emitted block-light level, from 0 to 15 */
	public int getBrightness() {
		return this.brightness;
	}

	/**
	 * Tests whether a held stack should have its click handled without changing the light.
	 *
	 * @param stack held stack; may be null or empty
	 * @return false for a null or empty stack, otherwise the result of the configured ignore predicate
	 */
	public boolean ignores(ItemStack stack) {
		return stack != null && stack.getCount() > 0 && this.ignoredItems.test(stack);
	}

	/**
	 * Identifies frame items used by the mount's interaction guards.
	 *
	 * @param stack held stack; may be null or empty
	 * @return whether the stack matches the configured holder predicate
	 */
	public boolean isHolder(ItemStack stack) {
		return stack != null && stack.getCount() > 0 && this.holderItems.test(stack);
	}

	/** @return the required support type; defaults to {@link Mount#FREE} */
	public Mount getMount() {
		return this.mount;
	}

	/** @return the linked role selected by a powered transition, or null if no transition is configured */
	public Link getPoweredTarget() {
		return this.poweredTarget;
	}

	/** @return the scheduled power-transition delay in server ticks, or zero if no transition is configured */
	public int getPowerDelayTicks() {
		return this.powerDelayTicks;
	}

	/**
	 * Finds the first registered held-item action whose predicate accepts the stack.
	 *
	 * @param stack held stack; may be null or empty
	 * @return the matching action, or null when none matches
	 */
	public Use getUse(ItemStack stack) {
		if (stack != null && stack.getCount() > 0) {
			for (Use rule : this.uses) {
				if (rule.accepts.test(stack)) {
					return rule;
				}
			}
		}

		return null;
	}

	/** A held-item action changes the linked state without consuming the item; tools may lose durability. */
	public static final class Use {
		private final Predicate<ItemStack> accepts;
		private final Link target;
		private final int toolDamage;

		private Use(Predicate<ItemStack> accepts, Link target, int toolDamage) {
			this.accepts = Objects.requireNonNull(accepts);
			this.target = Objects.requireNonNull(target);
			this.toolDamage = toolDamage;
		}

		/** @return the role to resolve for this action's destination block */
		public Link getTarget() {
			return this.target;
		}

		/** @return durability charged outside Creative mode; zero for an ordinary item action */
		public int getToolDamage() {
			return this.toolDamage;
		}
	}

	/**
	 * Finds the filled mount produced by the first matching insertion rule.
	 * This lookup does not change the stack; the mount's activation handler performs insertion and consumption.
	 *
	 * @param stack source item offered to the mount; may be null or empty
	 * @return the insertion result, or null when no rule matches or its supplier returns null
	 */
	public Block inserted(ItemStack stack) {
		if (stack == null || stack.getCount() < 1)
			return null;
		for (Insertion rule : this.insertions)
			if (rule.accepts.test(stack))
				return rule.result.get();
		return null;
	}

	/**
	 * Identifies source items using the source predicate and insertion predicates.
	 * A filled mount can recognise an item as a source without accepting it as replacement contents.
	 *
	 * @param stack held stack; may be null or empty
	 * @return whether either classification accepts the stack
	 */
	public boolean isSource(ItemStack stack) {
		if (stack == null || stack.getCount() < 1)
			return false;
		if (this.sourceItems.test(stack))
			return true;
		for (Insertion rule : this.insertions)
			if (rule.accepts.test(stack))
				return true;
		return false;
	}

	/**
	 * Matches a block's inventory item without comparing stack damage or NBT.
	 *
	 * @param stack stack to inspect; may be null or empty
	 * @param block block whose item is expected; may be null
	 * @return whether the non-empty stack contains that block's item
	 */
	public static boolean matches(ItemStack stack, Block block) {
		return stack != null && stack.getCount() > 0 && block != null && stack.getItem() == Item.getItemFromBlock(block);
	}

	private static final class Insertion {
		private final Predicate<ItemStack> accepts;
		private final Supplier<Block> result;
		private Insertion(Predicate<ItemStack> accepts, Supplier<Block> result) {
			this.accepts = accepts;
			this.result = result;
		}
	}

	/**
	 * Builds the definition of one light variant.
	 * Rules are evaluated in registration order within each action or insertion list; the first match wins.
	 */
	public static final class Builder {
		private final Map<Link, Supplier<Block>> links = new EnumMap<>(Link.class);
		private final List<Insertion> insertions = new ArrayList<>();
		private Predicate<ItemStack> holderItems = stack -> false;
		private Predicate<ItemStack> sourceItems = stack -> false;
		private BiFunction<Integer, Boolean, Block> count = (number, lit) -> null, wallCount = (number, lit) -> null;
		private IntFunction<Block> signal = level -> null;
		private int capacity = 1;
		private LightGeometry geometry;
		private ResourceLocation effectKey;
		private int contentCount = 1;
		private int brightness;
		private Predicate<ItemStack> ignoredItems = stack -> false;
		private Mount mount = Mount.FREE;
		private final List<Use> uses = new ArrayList<>();
		private Link poweredTarget;
		private int powerDelayTicks;

		/**
		 * Selects the support requirement used by {@link SupportedLightBlock}.
		 *
		 * @param mount free, floor, wall or ceiling support; defaults to free
		 * @return this builder
		 * @throws NullPointerException if mount is null
		 */
		public Builder mount(Mount mount) {
			this.mount = Objects.requireNonNull(mount);
			return this;
		}

		/**
		 * Adds a right-click action that switches to a linked light variant without consuming or damaging the held item.
		 * For example, a held flame can ignite a light already fitted to the block without inserting another source.
		 * The first matching useItem/useTool rule wins; use {@link #insert(Predicate, Supplier)} when one item should become the mount's contents.
		 *
		 * @param accepts predicate for a non-empty held stack; must not modify the stack
		 * @param target role of the destination block, bound separately with {@link #link(LightDefinition.Link, Supplier)}
		 * @return this builder
		 * @throws NullPointerException if accepts or target is null
		 */
		public Builder useItem(Predicate<ItemStack> accepts, Link target) {
			return this.useTool(accepts, target, 0);
		}

		/**
		 * Adds a right-click variant change with a durability cost, such as ignition with flint and steel.
		 * The held stack is not consumed; the block applies durability damage outside Creative mode.
		 *
		 * @param accepts predicate for a non-empty held stack; must not modify the stack
		 * @param target destination role, bound separately with {@link #link(LightDefinition.Link, Supplier)}
		 * @param durabilityCost durability charged per handled action; zero makes this an ordinary item action
		 * @return this builder
		 * @throws IllegalArgumentException if durabilityCost is negative
		 * @throws NullPointerException if accepts or target is null
		 */
		public Builder useTool(Predicate<ItemStack> accepts, Link target, int durabilityCost) {
			if (durabilityCost < 0)
				throw new IllegalArgumentException("Tool damage cannot be negative");
			this.uses.add(new Use(accepts, target, durabilityCost));
			return this;
		}

		/**
		 * Schedules a linked variant change when the block is placed under power or receives a powered neighbour update.
		 * The transition runs only if the block is still powered at the scheduled tick; removing power does not reverse it automatically.
		 *
		 * @param target destination role, bound separately with {@link #link(LightDefinition.Link, Supplier)}
		 * @param delayTicks positive number of server ticks before checking power again
		 * @return this builder
		 * @throws IllegalArgumentException if delayTicks is less than one
		 * @throws NullPointerException if target is null
		 */
		public Builder poweredTransition(Link target, int delayTicks) {
			if (delayTicks < 1)
				throw new IllegalArgumentException("Power delay must be positive");
			this.poweredTarget = Objects.requireNonNull(target);
			this.powerDelayTicks = delayTicks;
			return this;
		}

		/**
		 * Sets the block-light output of this variant; defaults to zero.
		 *
		 * @param level light level from 0 (dark) to 15 (maximum)
		 * @return this builder
		 * @throws IllegalArgumentException if level is outside 0 to 15
		 */
		public Builder brightness(int level) {
			if (level < 0 || level > 15)
				throw new IllegalArgumentException("Brightness must be in [0, 15]");
			this.brightness = level;
			return this;
		}

		/**
		 * Marks held-item clicks as handled without changing the light or using the item.
		 * Matching useItem/useTool actions take precedence over this guard.
		 *
		 * @param items predicate for stacks whose normal item action should be suppressed
		 * @return this builder
		 * @throws NullPointerException if items is null
		 */
		public Builder ignoreItems(Predicate<ItemStack> items) {
			this.ignoredItems = Objects.requireNonNull(items);
			return this;
		}

		/**
		 * Selects a callback registered separately in the client LightEffectRegistry.
		 * The key alone creates no particles or sounds and does not change block-light output.
		 *
		 * @param key namespaced effect key, or null for no registered effect
		 * @return this builder
		 */
		public Builder effectKey(ResourceLocation key) {
			this.effectKey = key;
			return this;
		}

		/**
		 * Sets the number of source items represented by this particular block variant; defaults to one.
		 * This is distinct from the mount's maximum {@link #capacity(int)}.
		 *
		 * @param count number of fitted sources, from 0 to 64
		 * @return this builder
		 * @throws IllegalArgumentException if count is outside 0 to 64
		 */
		public Builder contentCount(int count) {
			if (count < 0 || count > 64)
				throw new IllegalArgumentException("Invalid content count");
			this.contentCount = count;
			return this;
		}

		/**
		 * Supplies the selection, click-target and collision shapes for all horizontal facings.
		 *
		 * @param geometry content-owned light geometry
		 * @return this builder
		 * @throws NullPointerException if geometry is null
		 */
		public Builder geometry(LightGeometry geometry) {
			this.geometry = Objects.requireNonNull(geometry);
			return this;
		}

		/**
		 * Binds a role to a related block, replacing any previous binding for that role.
		 * The supplier is called when the role is needed, not while the definition is built.
		 *
		 * @param role relationship such as lit, unlit, wall form or inventory item
		 * @param block lazy lookup of the related block; may return null when the variant is unavailable
		 * @return this builder
		 * @throws NullPointerException if role or block is null
		 */
		public Builder link(Link role, Supplier<Block> block) {
			this.links.put(role, Objects.requireNonNull(block));
			return this;
		}

		/**
		 * Adds a source-insertion rule for an empty mount.
		 * The mount switches to the supplied filled variant and consumes one held item outside Creative mode.
		 *
		 * @param accepts predicate for a non-empty source stack; must not modify the stack
		 * @param result lazy lookup of the filled mount; returning null declines the insertion
		 * @return this builder
		 * @throws NullPointerException if accepts or result is null
		 */
		public Builder insert(Predicate<ItemStack> accepts, Supplier<Block> result) {
			this.insertions.add(new Insertion(Objects.requireNonNull(accepts), Objects.requireNonNull(result)));
			return this;
		}

		/**
		 * Identifies empty-frame items for the mount's interaction guards.
		 * Classification alone does not add an insertion or removal action.
		 *
		 * @param accepts predicate for non-empty holder stacks
		 * @return this builder
		 * @throws NullPointerException if accepts is null
		 */
		public Builder holderItems(Predicate<ItemStack> accepts) {
			this.holderItems = Objects.requireNonNull(accepts);
			return this;
		}

		/**
		 * Identifies light-source items for interaction guards without adding insertion rules.
		 * Filled mounts use this to handle clicks with other source types without replacing their contents.
		 *
		 * @param accepts predicate for non-empty source stacks
		 * @return this builder
		 * @throws NullPointerException if accepts is null
		 */
		public Builder sourceItems(Predicate<ItemStack> accepts) {
			this.sourceItems = Objects.requireNonNull(accepts);
			return this;
		}

		/**
		 * Supplies the variants used when a counted mount changes its number of sources.
		 *
		 * @param variants resolver taking source count and lit state, returning a block or null for an unsupported combination
		 * @return this builder
		 * @throws NullPointerException if variants is null
		 */
		public Builder countVariants(BiFunction<Integer, Boolean, Block> variants) {
			this.count = Objects.requireNonNull(variants);
			return this;
		}

		/**
		 * Supplies wall-mounted variants for counted sources, independently of the standing variants.
		 *
		 * @param variants resolver taking source count and lit state, returning the wall block or null
		 * @return this builder
		 * @throws NullPointerException if variants is null
		 */
		public Builder wallCountVariants(BiFunction<Integer, Boolean, Block> variants) {
			this.wallCount = Objects.requireNonNull(variants);
			return this;
		}

		/**
		 * Supplies the block variants used by a signal-controlled light.
		 *
		 * @param variants resolver taking a redstone strength and returning the corresponding block or null
		 * @return this builder
		 * @throws NullPointerException if variants is null
		 */
		public Builder signalVariants(IntFunction<Block> variants) {
			this.signal = Objects.requireNonNull(variants);
			return this;
		}

		/**
		 * Sets the maximum number of source items a counted mount accepts; defaults to one.
		 *
		 * @param capacity maximum count, from 1 to 64
		 * @return this builder
		 * @throws IllegalArgumentException if capacity is outside 1 to 64
		 */
		public Builder capacity(int capacity) {
			if (capacity < 1 || capacity > 64)
				throw new IllegalArgumentException("Invalid light capacity");
			this.capacity = capacity;
			return this;
		}

		/**
		 * Copies this builder's links and rules into a definition without resolving block suppliers.
		 * Supply geometry before a block calls {@link LightDefinition#getGeometry()}.
		 *
		 * @return the new definition
		 */
		public LightDefinition build() {
			return new LightDefinition(this);
		}
	}
}
