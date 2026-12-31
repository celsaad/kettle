import org.jetbrains.kotlin.gradle.tasks.KotlinNativeCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink

// The iOS app's Kotlin half (#769), `:app`'s counterpart: what `:ui`'s screens ask of the platform, and the
// framework `native/ios/Kettle.xcodeproj` links. Swift sees one small facade (`KettleApp`) and nothing of
// `:shared` or `:ui`, so no API of theirs is exported.
//
// Built on a Mac only, like the iOS targets of the two it stands on; elsewhere it configures and does nothing.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "KettleKit"
            // Linked into the app's own binary: one app uses it, and nothing has to be embedded or signed.
            isStatic = true
            binaryOption("bundleId", "com.casco.kettle.kit")
        }
    }

    compilerOptions {
        allWarningsAsErrors.set(true)
    }

    sourceSets {
        iosMain.dependencies {
            implementation(project(":ui"))
            implementation(libs.cmp.runtime)
            implementation(libs.cmp.ui)
            implementation(libs.cmp.foundation)
            implementation(libs.cmp.material3)
            implementation(libs.cmp.lifecycle.runtime.compose)
            implementation(libs.cmp.navigationevent.compose)
            implementation(libs.kotlinx.coroutines.core)
        }
        iosTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// Metadata for modules that depend on this one, and none does. It can't compile here: the Foundation Kotlin
// shares between the two targets lacks calls each target has (`promisedItemResourceValuesForKeys`), which failed
// `gradlew build` on a Mac. Each target still compiles these sources, at zero warnings.
tasks.withType<KotlinNativeCompile>().matching { it.name == "compileIosMainKotlinMetadata" }.configureEach {
    enabled = false
}

// One release framework at a time: two together run out of the heap `gradle.properties` gives, which failed
// `gradlew build` too.
tasks.withType<KotlinNativeLink>().matching { it.name == "linkReleaseFrameworkIosSimulatorArm64" }.configureEach {
    mustRunAfter("linkReleaseFrameworkIosArm64")
}
