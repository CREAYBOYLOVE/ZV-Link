# 第三方来源与改动 / Attribution

ZV Link is an independent Android adaptation. It is distributed under the [Apache License 2.0](../LICENSE). The original [NOTICE](../NOTICE) is retained verbatim. References to Go dependencies in that notice concern the upstream project.

## Adapted code and test data

- [Knallli/alpha2go at 0288342](https://github.com/Knallli/alpha2go/tree/02883425c9445c653b2950210187cdd1547320c2) · Copyright 2026 The alpha2go Authors · Apache-2.0.
- The Kotlin port adapts PTP/IP session handling, Sony operations, property parsing, SSH transport, live view framing and button timing. See [Wire.kt](../app/src/main/java/link/zv/Wire.kt), [Data.kt](../app/src/main/java/link/zv/Data.kt) and [Monitor.kt](../app/src/main/java/link/zv/Monitor.kt).
- Android-specific work includes Wi-Fi network binding, JSch integration, ZV-E10M2 checks, card browsing, selection gestures, explicit transfer confirmation, MediaStore output and camera state handling. No camera delete action is exposed.
- [a6700-9209.bin](https://github.com/Knallli/alpha2go/blob/02883425c9445c653b2950210187cdd1547320c2/ptpip/testdata/a6700-9209.bin) is an unchanged upstream test fixture, used only by JVM tests. It is not camera data collected from a ZV Link user.

## References

[alpha6700-ios](https://github.com/class-undefined/alpha6700-ios) helped cross-check discovery and authentication. [SonyPhotoTransfer](https://github.com/Morning-Sea/SonyPhotoTransfer) informed D8B1 thumbnail and event handling. Its UI and libptp are not included. The [property reference](https://github.com/Fireflaker/Sony-Camera-Image-Edge-REPLACEMENT/blob/main/ptp_property_reference.md) informed recording state handling. See [GUIDE](GUIDE.md) for Sony references.

## Dependencies

- [JSch 2.28.9](https://github.com/mwiede/jsch) · [BSD-style license and copyright notice](JSCH-LICENSE.txt), copied from the dependency. The APK also contains JZlib and jBCrypt notices.
- [AndroidX](https://android.googlesource.com/platform/frameworks/support/), [Kotlin](https://github.com/JetBrains/kotlin), [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) and [Gradle](https://github.com/gradle/gradle) use Apache-2.0. [JUnit 4](https://github.com/junit-team/junit4) is a test dependency under EPL-1.0. See [build.gradle](../app/build.gradle) for declared versions.

No Sony SDK is included. Sony and Alpha are trademarks of Sony Group Corporation. This project is not affiliated with or endorsed by Sony.

## Creative LUTs

The 16 built-in looks use [DAEDAL Cinematic Looks](https://daedal.art/resources/cinematic-pack/) and [Film & Mono](https://daedal.art/resources/film-and-mono-pack/), released under CC0 1.0. The 33-point tables were converted to 8-bit RGB. See [Cinematic license](../app/src/main/assets/cinematic-pack-LICENSE.txt) and [Film & Mono license](../app/src/main/assets/film-and-mono-pack-LICENSE.txt).
