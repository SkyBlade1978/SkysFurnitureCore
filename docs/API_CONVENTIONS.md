# API conventions

## Content ownership

Core supplies mechanisms that different furniture styles can share. A content
mod owns its blocks, recipes, names, materials and artwork, and chooses the
shape and behaviour through definitions and subclass hooks. It also owns any
saved identities it has already introduced.

For example, Core can manage a chair's rider and a light's activation rules.
A content mod decides whether that chair carries a shield or whether its lamp
shatters and starts a fire. Addons can contribute surface items or vessel
recipes without defining a furniture family of their own.

## Package map

These packages sit under `zone.moddev.mc.skysfurniturecore`:

| Package | Main responsibilities |
| --- | --- |
| [`api.block`](../src/main/java/zone/moddev/mc/skysfurniturecore/api/block) | Content-facing block bases |
| [`api.seating`](../src/main/java/zone/moddev/mc/skysfurniturecore/api/seating) | Seat definitions, benches and multipart chairs |
| [`api.bedding`](../src/main/java/zone/moddev/mc/skysfurniturecore/api/bedding) | Multipart bed states, layouts and frame geometry |
| [`api.storage`](../src/main/java/zone/moddev/mc/skysfurniturecore/api/storage) | Inventories, compartments, panels, layouts and storage tiles |
| [`api.surface`](../src/main/java/zone/moddev/mc/skysfurniturecore/api/surface) | Placement descriptors, layouts, hosts and interactions |
| [`api.display`](../src/main/java/zone/moddev/mc/skysfurniturecore/api/display) | Produce trays, rack sockets and bulk display volumes |
| [`api.appearance`](../src/main/java/zone/moddev/mc/skysfurniturecore/api/appearance) | Shared texture roles |
| [`api.lighting`](../src/main/java/zone/moddev/mc/skysfurniturecore/api/lighting) | Light definitions, mounts, transitions and effect positions |
| [`api.vessel`](../src/main/java/zone/moddev/mc/skysfurniturecore/api/vessel) | Fluid storage, dry goods and ageing contributions |
| [`client`](../src/main/java/zone/moddev/mc/skysfurniturecore/client) | Renderers, model loaders, screens and visual effects |

`api.FurnitureBlocks` contains convenience factories. These create configured
blocks for the content mod to register; they do not assign another mod's
registry identities or install its recipes.

## Units and directions

| Value | Units and origin |
| --- | --- |
| Builder methods ending in `Pixels` | Model pixels; sixteen equal one Minecraft block |
| Methods ending in `Blocks` | Block units, including fractional values where documented |
| `AxisAlignedBB` returned for a block | Block-local coordinates, normally within 0–1 |
| Surface item descriptor bounds | Block units around X/Z zero, resting at Y zero, facing north |
| Light effect position builder | Named pixel coordinates converted to block units |
| Capacity ending in `Mb` | Millibuckets; one Forge bucket is 1,000 mB |
| Recipe/transition duration | Loaded world ticks |
| Render yaw, pitch and tilt | Degrees |

Use the definition's dimensions for both artwork and interaction geometry.
A surface descriptor is centered on the item, while a block's box is relative
to the block corner; adding 0.5 to both by habit will misalign one of them.

Orientation is defined by the furniture base. Surface descriptors and ordinary
north-facing shapes use north as their canonical orientation; storage panels
use their storage-facing convention. `SeatFrameDefinition.modelFacesSouth()`
can match south-authored artwork. Check the specific geometry method's
Javadoc before supplying custom boxes, and inspect all four facings in game.

## Definitions and defaults

Definitions are immutable configuration shared by block, tile and rendering
code. A builder resolves related dimensions so a child mod does not need to
repeat them: depth can follow width, drawer bodies follow a frame interior,
and a top surface can follow its top panel. Override values only where the
design needs a different result.

Keep definitions in static fields or a static design holder. Base constructors
and blockstate creation can call overridden definition methods before the
child constructor body runs. Returning a field initialized after `super(...)`
is unsafe in those hooks.

Use inheritance for variants with an actual shared design. Each concrete style
should own its definition or deliberately inherit one; a name-parsing factory
is unnecessary for choosing dimensions or interactions.

## Registration lifecycle

| When | Work |
| --- | --- |
| Common pre-init | Register blocks, item blocks, tile/entity identities and items needed by definitions |
| Common pre-init or init | Register surface descriptors, interactions, attachments, dry goods, fluid policies and barrel recipes |
| Client initialization | Register item models, custom surface renderers and client effects |
| Core post-init | Surface descriptor/interaction/render registries and vessel registries close; later contributions to them are rejected |
| World/server thread | Apply inventory, item, fluid and block-state changes |

Only register contributions after the required items and fluids exist. A lazy
block supplier allows one variant to refer to another while the catalogue is
being constructed; resolve it after registration is complete.

## Client and server code

Keep imports from `client` in client setup or client-only classes. Common
blocks, tiles and registration must be loadable by a dedicated server. Core
provides client factories and registration points so a common GUI handler can
route a request without referring directly to a screen class.

Perform inventory and world mutations on the server. Client effects may draw
or play sounds, but they must not consume items or change the saved display.
A side annotation alone is not a substitute for keeping client class references
out of common initialization.

## Item ownership and simulation

Minecraft 1.12 uses null for many empty stacks. Validate a stack before reading
its item or NBT, and preserve metadata, damage, names and tags when copying it.

Read each method's contract before editing a returned stack. Some getters
return copies; others expose a live stored stack for read-only inspection.
For example, `BarrelTile.getFluid()` returns a copy, while its protected direct
accessor exposes the live tank data used by ageing policies.

Insertion methods on display storage commonly copy one item and report success;
the caller then removes that item from the source. Forge `IItemHandler` instead
returns the remainder, with null representing complete acceptance. A simulation
must leave both storage and the offered stack unchanged. Avoid applying the
same item decrement at both layers.

After changing a surface, call its host's `markSurfaceSettingChanged`. Storage
and vessel helpers provide their own synchronization methods. Marking a tile
dirty persists data; the appropriate update method also refreshes client state
and, where needed, emitted light.

## Dropped items

An item can opt into ordinary-fire resistance by overriding Forge's
`hasCustomEntity` and returning a `FireResistantItemEntity` from `createEntity`.
Pass the original `EntityItem` to its copy constructor to retain the exact
stack, position, motion, age, owner, pickup delay and lifespan. Core registers
the entity and its client item renderer, so the content mod does not need a
second entity registration. The item registry ID and metadata stay the same.

The dropped entity ignores contact and ongoing fire damage. Lava, other damage,
normal pickup and despawning retain vanilla item behaviour. This is separate
from an item's effects while displayed on furniture.

## Translations

Use your content namespace for furniture names and inventory titles. Definitions
accept `titleKey`, `bulkStorageTitleKey` and `bottlePickerTitleKey`. Item classes
also expose `colourNamePrefix`, `paddedNameKey`, `packedTooltipKey` and
`unavailableContentsTooltipKey`. Core owns shared button/status translations
and uses generic defaults when content does not supply its own key.

## Stable world data

Registry names, tile IDs, inventory keys, shelf-level tags and metadata encodings
are persistent interfaces. Keep them stable when changing Java class structure.
The [saving guide](SAVING_AND_TESTING.md) describes the migration and validation
work needed when a saved interface must change.
