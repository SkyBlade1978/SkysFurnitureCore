package zone.moddev.mc.skysfurniturecore.api.surface;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting.Slot;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Optional interactions with an item already displayed on a surface. */
public final class SurfaceInteractionRegistry {

	/**
	 * Handles secondary interactions with an item already stored on a surface, such as adding a flower to a vase.
	 */
	public interface Handler {
		/**
		 * Checks whether this displayed/held item combination has a secondary action without mutating either stack.
		 * @param displayed stored display stack
		 * @param held player's held stack, which may be null
		 * @return whether handle should process this interaction
		 */
		boolean canHandle(ItemStack displayed, ItemStack held);
		/**
		 * Performs an accepted secondary interaction and updates the host as needed.
		 * @param host owning surface and persistence callbacks
		 * @param slot displayed item's slot
		 * @param player interacting player
		 * @param hand hand used for the interaction
		 * @param held player's held stack, which may be null
		 */
		void handle(SurfaceSettingHost host, Slot slot, EntityPlayer player, EnumHand hand, ItemStack held);
		/**
		 * Splits a displayed container into its drops; the default returns a copy of the displayed stack.
		 * @param displayed an independent copy of the stored stack
		 * @return the item stacks to drop without modifying saved display data
		 */
		default List<ItemStack> getDrops(ItemStack displayed) {
			return Collections.singletonList(displayed.copy());
		}
	}

	private static final Map<Item, Handler> HANDLERS = new IdentityHashMap<>();
	private static boolean frozen;

	private SurfaceInteractionRegistry() { }

	/**
	 * Registers one handler for a displayed item before the registry is frozen.
	 * @param displayedItem non-null item represented by the handler
	 * @param handler non-null secondary-interaction handler
	 * @throws IllegalStateException for late, null or duplicate registrations
	 */
	public static synchronized void register(Item displayedItem, Handler handler) {
		if (frozen || displayedItem == null || handler == null || HANDLERS.containsKey(displayedItem)) {
			throw new IllegalStateException("Invalid or duplicate surface interaction registration");
		}
		HANDLERS.put(displayedItem, handler);
	}

	/**
	 * Closes interaction registration after addon contributions have been made; later registrations fail.
	 */
	public static synchronized void freeze() { frozen = true; }

	/**
	 * Finds the registered secondary-interaction handler for a displayed stack.
	 * @param displayed stack to inspect; may be null or empty
	 * @return the handler, or null when no secondary interaction was registered
	 */
	public static synchronized Handler get(ItemStack displayed) {
		return displayed == null || displayed.getCount() <= 0 ? null : HANDLERS.get(displayed.getItem());
	}

	/** Stored containers can return contents separately without changing their saved stack. */
	public static List<ItemStack> drops(ItemStack displayed) {
		if (displayed == null || displayed.getCount() <= 0) return Collections.emptyList();
		Handler handler = get(displayed);
		return handler == null ? Collections.singletonList(displayed.copy()) : handler.getDrops(displayed.copy());
	}

	/**
	 * Spawns this display's normal or handler-supplied drops at the host block. Call from server-side removal code.
	 * @param world owning world
	 * @param pos block position at which to spawn drops
	 * @param displayed saved display stack, which is copied before handler processing
	 */
	public static void drop(World world, BlockPos pos, ItemStack displayed) {
		for (ItemStack stack : drops(displayed)) Block.spawnAsEntity(world, pos, stack);
	}
}
