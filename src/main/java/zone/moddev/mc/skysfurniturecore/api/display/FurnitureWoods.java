package zone.moddev.mc.skysfurniturecore.api.display;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;

/** Content-owned appearance keys for portable trays and their frame models. */
public final class FurnitureWoods {

	private static final Map<String, List<String>> WOODS = new LinkedHashMap<>();
	private static final List<String> VANILLA = Collections.unmodifiableList(Arrays.asList("oak", "spruce", "birch", "jungle", "acacia", "big_oak"));

	private FurnitureWoods() {
	}

	/**
	 * Copies a namespace's enabled wood suffixes in model/creative order, replacing an earlier registration.
	 * @param namespace content resource domain
	 * @param woods enabled suffixes
	 */
	public static void register(String namespace, List<String> woods) {
		WOODS.put(namespace, Collections.unmodifiableList(new ArrayList<>(woods)));
	}

	/**
	 * Resolves a registered block's wood catalogue, defaulting to the six vanilla woods.
	 * @param block registered content block, possibly null
	 * @return read-only suffix list
	 */
	public static List<String> getEnabledWoodSuffixes(Block block) {
		return block == null || block.getRegistryName() == null ? VANILLA
			: getEnabledWoodSuffixes(block.getRegistryName().getNamespace());
	}

	/**
	 * Looks up a content namespace's wood catalogue.
	 * @param namespace content resource domain
	 * @return read-only registered list or the six vanilla suffixes
	 */
	public static List<String> getEnabledWoodSuffixes(String namespace) {
		return WOODS.getOrDefault(namespace, VANILLA);
	}

	/**
	 * Collects distinct registered suffixes in registration order.
	 * @return independent combined list
	 */
	public static List<String> allWoodSuffixes() {
		List<String> result = new ArrayList<>();
		for (List<String> woods : WOODS.values()) {
			for (String wood : woods) {
				if (!result.contains(wood)) result.add(wood);
			}
		}
		return result;
	}

	/**
	 * Gets the registered content resource domains; treat the backing key view as read-only.
	 * @return registered namespace iterable
	 */
	public static Iterable<String> namespaces() {
		return WOODS.keySet();
	}
}
