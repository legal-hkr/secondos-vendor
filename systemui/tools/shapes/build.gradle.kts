// Generates the PIN pad's shapes (systemui/res-keyguard) from androidx.graphics.shapes. Run once, when the set
// changes, and commit the generated XML:
//
//   gradle -p systemui/tools/shapes run --args="$PWD/systemui/res-keyguard"
//
// (from secondos-vendor; any Gradle 9 and JDK 17 or newer). The AOSP build doesn't run it: Android 11's tree has
// no graphics-shapes and its Kotlin is too old for it.

plugins {
    kotlin("jvm") version "2.5.0"
    application
}

dependencies {
    // The JVM ("desktop") build of the library, chosen by Gradle from its Kotlin Multiplatform metadata
    implementation("androidx.graphics:graphics-shapes:1.0.1")
    // Its point type (TransformResult is an alias of FloatFloatPair), which the library only declares at run time
    implementation("androidx.collection:collection:1.4.2")
}

application {
    mainClass.set("GenerateShapesKt")
}
