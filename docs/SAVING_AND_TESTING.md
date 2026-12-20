# Saving and validation

Furniture saves outlive its Java implementation. Treat registry names, tile
IDs, metadata and NBT structure as interfaces, even when the classes that
implement them move into a shared library.

## Content owns persistent identities

| Identity | Keep stable |
| --- | --- |
| Block/item registry names | Content namespace and name, including hidden state blocks |
| Tile/entity registration IDs | The ID in saved NBT, even when the Java base changes |
| Metadata | Facing, part, upholstery and other packed-bit interpretation |
| Compartment and shelf keys | Named inventory keys, level names and explicit save tags |
| Stored items | Count, damage, metadata and complete NBT |
| Stored fluids | Registry identifier, amount and complete NBT |
| Processing | Recipe ID, vessel category, completed state and progress |
| Surface attachments | Saved state names and exact embedded items |

Use a small content tile subclass when it is necessary to retain a tile ID or
factory. Registering a new generic tile in place of an old content identity is
not automatically a migration. Numeric block assignments can vary between
worlds; compare saved registry mappings as well as registry names and state
meaning when testing an old world.

In Minecraft 1.12, preserve packed metadata and block-ID efficiency. A refactor
must not replace a colour-in-NBT or part-in-metadata format with a separately
registered block for every variation. Do not rename saved keys to match a new
Java member unless a tested loader or fixer reads the previous format.

## Loading and missing content

Defer block-dependent tile initialization with `LoadedBlockActions.enqueue`.
Its callback runs at world-tick END for loaded positions. Querying even a tile's
own block state inside `onLoad` can recurse into chunk loading on 1.12.

Keep unresolved saved items and processing payloads recoverable when an addon
is absent. Do not interpret an unknown item as an empty container and then save
that empty state over its original data. Validate both removal and restoration
of the addon against a disposable save copy.

Runtime mutations belong on the server. Mark inventories dirty, notify client
state changes, and keep rendering callbacks read-only. Test that simulation,
failed insertion, invalid packets and full-inventory retrieval leave stored
items unchanged.

## Build checks

From the Core project root:

```powershell
.\gradlew.bat check build
```

`check` runs unit tests, compiles the standalone example mods, audits the Core
artifact and verifies API documentation. It also runs Javadoc with markup and
link checks and warnings treated as errors. Sources and Javadoc archives are
produced with the build. These checks do not establish visual or multiplayer
acceptance by themselves.

The content mod still needs its own checks for registry inventory, metadata,
assets, recipes, locale parity and packaged dependencies. Keep optional-mod
classes and development dependency JARs out of its public artifact.

## Running the example mods

Build the packaged examples:

```powershell
.\gradlew.bat renameProbeJar
```

Run `build/probe/furniture-core-probe.jar` and the Core runtime JAR on a stock
Forge 1.12.2 / 14.23.5.2859 dedicated server in a new temporary directory. Use
Java 8 and review the server EULA before starting it. Do not install the probe
in a personal world: its startup checks deliberately place furniture and
exercise inventories and recipes. Run this standalone fixture without IAF or
Brewing; one check explicitly requires their absence.

The log includes these success markers when the respective checks complete:

```text
SKYS FURNITURE CORE STANDALONE PROBE PASSED
SKYS FURNITURE CORE TWO CONTENT MODS PROBE PASSED
SKYS FURNITURE CORE GENERIC CLUSTER PROBE PASSED
```

Allow the server to tick after startup for the scheduled-light check, then stop
it cleanly. Retain exceptions and failed assertions as failures; a success
marker from one check does not cancel another failure. Inspect the complete
log and test the content mod separately under its own runtime combinations.

## Consumer acceptance checklist

- Check client and dedicated-server startup with required dependencies and with
  each optional integration absent and present.
- Inspect every horizontal facing, wall/floor placement and joined form. Compare
  rendered geometry, selection and physical collision, including open panels.
- Place, take, feed and extract exact named/damaged/enchanted items. Test full
  inventories, simulated insertion, creative interaction and survival drops.
- Save, stop and reload partial displays, paired drawers, packed containers,
  fluids and active processing. Check that no item is duplicated or discarded.
- Place two independent furniture mods together. Check content namespaces,
  tray identity, hidden surface reservations and addon provider precedence.
- Open two viewers where appropriate and verify panel state, item changes and
  picker updates synchronize. A single-player render check is insufficient.
- For migrations, use disposable copies of old worlds and their matching mod
  sets. Compare saved mappings and contents before and after, then reload again.

Record the exact candidate, dependency versions and results outside public
usage guides. Distinguish automated assertions, visual inspection and manual
gameplay acceptance so later maintainers know what a result actually proves.
