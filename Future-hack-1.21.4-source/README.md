# Future Hack (Minecraft 1.21.4 / Meteor Client)

Meteor Client addon: minimap for KingSMP (4x3 clusters) and DonutSMP (9x9 regions).
Data recovered from Future Hack 1.2.2 (MIT). Not compiled/tested by the author of this port.

## Build
Requires JDK 21 and Gradle 8.12.

    gradle build          (or: gradle wrapper --gradle-version 8.12 && ./gradlew build)

Jar: build/libs/future-hack-1.0.0.jar. Put it in `mods` together with Meteor Client 1.21.4 and Fabric.

Or push this folder to GitHub: the workflow in .github/workflows/build.yml builds the jar for you (Actions tab > Artifacts).

## Modules
- `region-map`: minimap for KingSMP / DonutSMP.
- `light-anomaly`: flags deep chunk sections whose server-sent light data is uniform (all 0 / all 15).
  Written from scratch; untested against real servers. Using it may be against server rules.
