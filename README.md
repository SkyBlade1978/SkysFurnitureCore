# Skys Furniture Core

Skys Furniture Core is a library mod for Minecraft 1.12.2 and Forge
14.23.5.2859. It provides reusable seating, beds, tables, storage, surfaces,
lighting and fluid-vessel behaviour for furniture mods.

A content mod defines the furniture: shape, materials, artwork, inventory
layout, names and recipes. Core supplies placement, interaction, inventories,
seating, collision, synchronization and shared display rendering. Independent
furniture mods can use it together without depending on Iron Age Furniture.

| | |
| --- | --- |
| Mod ID | `skysfurniturecore` |
| Development version | `0.1.0.112021` |
| Maven module | `zone.moddev.mc:skys-furniture-core` |
| Java package | `zone.moddev.mc.skysfurniturecore` |
| License | [LGPL-2.1](LICENSE.md) |

## Developer guides

Start with [setup and registration](docs/GETTING_STARTED.md), then choose the
guide for the feature you are building:

- [API conventions](docs/API_CONVENTIONS.md): units, directions, immutable
  definitions, registration lifecycle and client/server boundaries.
- [Furniture definitions](docs/FURNITURE.md): chairs, beds, tables, shelves,
  racks, produce furniture and flower vessels.
- [Storage](docs/STORAGE.md): named drawers, cupboards, portable containers,
  multi-block layouts, surfaces and automation.
- [Surface content](docs/SURFACES.md): addon items, quantities and layouts,
  produce trays, custom renderers, interactions and effects.
- [Lighting](docs/LIGHTING.md): lamps, mounted sources, activation rules,
  particles and material-preserving state changes.
- [Vessels and ageing](docs/VESSELS.md): fluid-only barrels, dry goods, generic
  fluid ageing, processing recipes and the Brewing API boundary.
- [Saving and validation](docs/SAVING_AND_TESTING.md): content-owned identities,
  metadata, exact item data and checking custom furniture.

The [documentation index](docs/README.md) links the guides and runnable source
examples. Public APIs and protected extension points also have Javadocs;
`gradlew.bat javadoc` generates the HTML reference under `build/docs/javadoc`.
Attach the matching source archive to development dependencies for Eclipse
hover help and Open Declaration.

## Build and run

Use Java 17 for Gradle and an Adoptium Java 8 toolchain for compilation.

```powershell
.\gradlew.bat check build
.\gradlew.bat prepareEclipse
```

Import the project into Eclipse as an Existing Gradle Project using the
wrapper. Configure JavaSE-1.8, refresh Gradle and use the generated `runClient`
or `runServer` launch. Use `runClientJei` for an isolated client with JEI item
and recipe lookup. Each launch has a separate directory under `run`.
See [Eclipse development](docs/GETTING_STARTED.md#eclipse-development) for
runtime and source-attachment details.

The distributable is `build/libs/skys-furniture-core-0.1.0.112021.jar`.
Content mods compile against the `deobf` classifier and install the runtime
JAR on both clients and servers. Core supplies shared services and default
item displays; the content mod registers its own craftable furniture.

The Maven publication includes runtime, development, source and Javadoc JARs.
Publishing configuration is described in the
[build guide](docs/GETTING_STARTED.md#artifacts-and-publishing).
Build the 1.12.2 runtime with `gradlew.bat build` and use the unclassified JAR in `build/libs`.
