import org.jetbrains.kotlin.gradle.tasks.KotlinNativeCompile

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

// The IDE's metadata alone, as `:ui`'s build file says: its loader warns of libraries CMP brings twice. Each
// target still compiles these sources at zero.
tasks.withType<KotlinNativeCompile>().matching { it.name == "compileIosMainKotlinMetadata" }.configureEach {
    compilerOptions.allWarningsAsErrors.set(false)
}
