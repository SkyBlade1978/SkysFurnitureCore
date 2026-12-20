# Setup and registration

Core's mod ID is `skysfurniturecore`. The current development version is
`0.1.0.112021`; its build settings are in
[`gradle.properties`](../gradle.properties). Use a Core build for the same
Minecraft version, Forge environment and mappings as your content project.

## Adding the dependency

In a ForgeGradle project, compile against Core's development classifier:

```groovy
repositories {
    maven {
        url = uri(providers.gradleProperty('furnitureCoreMavenUrl').get())
        content { includeModule('zone.moddev.mc', 'skys-furniture-core') }
    }
}

dependencies {
    implementation 'zone.moddev.mc:skys-furniture-core:0.1.0.112021:deobf'
}
```

Set `furnitureCoreMavenUrl` to the repository containing that version. For
local development, build Core and use `publishToMavenLocal`, then resolve it
from `mavenLocal()` instead. A file dependency on
`build/libs-dev/skys-furniture-core-0.1.0.112021-deobf.jar` is another option
when working with a sibling checkout; build that JAR before compiling the
content project.

Add a required Forge dependency to your mod declaration. For the current API,
the dependency string is `required-after:skysfurniturecore@[0.1.0.112021,0.2)`.
This establishes load order and prevents a content mod from starting without
Core. The players' installation needs the Core runtime JAR alongside your
content mod on both the client and dedicated server.

Keep Core as a separate mod JAR. When remapping your content artifact, use the
development dependency as a library rather than copying its classes into your
output. Core's runtime JAR is already remapped for Forge.

## Registering a chair

Use a definition for the shared behaviour and register the result under your
mod's namespace. This registration fragment belongs in common pre-init:

```java
SeatDefinition seat = SeatDefinition.builder()
    .frame(SeatFrameDefinition.builder()
        .seatWidthPixels(14)
        .seatTopHeightPixels(7)
        .backHeightAboveSeatPixels(9)
        .build())
    .build();

ChairBlock chair = FurnitureBlocks.chair(
    new ResourceLocation("examplefurniture", "oak_chair"),
    CreativeTabs.DECORATIONS, Material.WOOD, seat);

ForgeRegistries.BLOCKS.register(chair);
ForgeRegistries.ITEMS.register(new ItemBlock(chair).setRegistryName(chair.getRegistryName()));
```

`FurnitureBlocks` is in `zone.moddev.mc.skysfurniturecore.api`; the seat types
are in `api.seating`. Minecraft and Forge supply the remaining types. The
factory assigns registry/translation names and the creative tab, then returns
the block for normal registration. It does not register a recipe or artwork.

For custom behaviour, extend `ChairBlock` and override `getSeatDefinition()`
with a shared immutable definition. Keep that definition available during
construction; several furniture bases consult their definition from their
constructor or while building blockstate properties.

## Models, translations and recipes

Provide blockstates, block/item models and textures under
`assets/examplefurniture`. A frame definition supplies construction geometry
and collision; static furniture still needs its artwork. A content mod can
use the named construction parts in its own model generator. Dynamic storage
layouts have a shared panel renderer; see [storage](STORAGE.md).

Register inventory models in client initialization. For the chair above, the
usual Forge model binding is:

```java
ModelLoader.setCustomModelResourceLocation(
    Item.getItemFromBlock(chair), 0,
    new ModelResourceLocation(chair.getRegistryName(), "inventory"));
```

Use your own `en_US.lang` entries and other locales for names, tooltips and
inventory titles. Core translates keys supplied by the content definitions;
its own language entries describe shared controls and status messages.
Recipes remain in the content mod.

## Eclipse development

For Core itself, use Java 17 for Gradle and an Adoptium Java 8 toolchain.
Import an Existing Gradle Project with the wrapper. Configure a Java 8 JDK for
the JavaSE-1.8 execution environment, then refresh the Gradle project.

Core's Buildship synchronization generates `runClient` and `runServer` launches.
It also generates `runClientJei`, an optional client with JEI `3.14.7.420` for
looking up items and recipes. Select it under **Run Configurations > Java
Application**. It uses `run/client-jei`, keeping its saves and configuration
separate from the ordinary client. The normal client and server omit JEI.

`gradlew.bat prepareEclipse` prepares them from the command line. Launches use
the development JAR, so refresh Gradle after editing Java or resources. Client
and server data live separately under `run/client` and `run/server`. Review the
server EULA before starting a new dedicated-server directory.

Eclipse setup resolves the pinned public JEI archive, verifies its SHA-256 and
maps a development copy. The JEI profile also uses a private Forge copy with
JEI's access rules applied; legacy Forge does not apply mod access transformers
automatically in development. These archives are build output and are not
included in Core's release JAR or Maven dependencies. Use `verifyJeiLaunch` to
check profile isolation after changing launch configuration.

For a consuming project, attach Core's matching source archive to its binary
dependency so Eclipse can display API help and open declarations. Maven
publications include the `sources` and `javadoc` classifiers. A raw file
dependency needs an explicit source attachment; it has no module metadata from
which the IDE can infer one.

With the Eclipse Gradle plugin, this model hook attaches a matching archive or
source directory to a file dependency. The two paths are supplied by the
content project's properties:

```groovy
def coreDev = file(providers.gradleProperty('furnitureCoreDeobfJar').get())
def coreSources = file(providers.gradleProperty('furnitureCoreSourcesJar').get())

eclipse.classpath.file.whenMerged { model ->
    model.entries.findAll {
        it instanceof org.gradle.plugins.ide.eclipse.model.AbstractLibrary &&
            it.library.file.canonicalFile == coreDev.canonicalFile
    }.each { library ->
        library.sourcePath = model.fileReference(coreSources)
    }
}
```

Pair the source with the binary that was built from it. Iron Age Furniture's
build already handles sibling and Maven source attachment automatically.

## Artifacts and publishing

```powershell
.\gradlew.bat check build javadoc sourcesJar
```

| Output | Purpose |
| --- | --- |
| `build/libs/skys-furniture-core-0.1.0.112021.jar` | Forge runtime installed by players |
| `build/libs-dev/skys-furniture-core-0.1.0.112021-deobf.jar` | Named development classes for compiling content mods |
| `build/libs/skys-furniture-core-0.1.0.112021-sources.jar` | Matching source and IDE help |
| `build/libs/skys-furniture-core-0.1.0.112021-javadoc.jar` | Generated API reference |

`publishToMavenLocal` installs these locally. Configuring `MAVEN_UPLOAD_URL`,
`MAVEN_UPLOAD_USERNAME` and `MAVEN_UPLOAD_PASSWORD` enables the remote
`publishCorePublicationToReleaseRepository` task. Ordinary builds do not upload.

Install the Core runtime JAR on both clients and servers. Content mods should mark `skysfurniturecore`
(project `1882883`) as a required CurseForge dependency.

After CurseForge approves a release, record its file ID and SHA-256 in
`gradle.properties`. Run **Publish Core to MMD Maven** on the matching branch.
The workflow uses the verified CurseForge JAR for the runtime and builds the
development, sources and Javadoc JARs from the same revision.
