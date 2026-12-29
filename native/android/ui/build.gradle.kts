import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The Compose Multiplatform UI both apps will share (M8, #407): the screens move here from `:app`
// over Phase 1, and the iOS app hosts them in Phase 2. It starts empty but for `pluralText` (#589).
// Only `:app`'s platform pieces stay behind, reached through interfaces it passes in, so nothing
// Android-only may enter `commonMain`; the iOS targets are here from the first PR to hold that.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.android.lint)
}

kotlin {
    android {
        namespace = "com.casco.kettle.ui"
        compileSdk = 37
        minSdk = 26
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        // Both, or every `Res` lookup throws `MissingResourceException` under Robolectric (#401).
        androidResources { enable = true }
        withHostTest { isIncludeAndroidResources = true }
        // The zero-warning rule ktlint and detekt hold, as `:app`'s.
        lint { warningsAsErrors = true }
    }
    // As `:shared`'s (#368): devices and the Apple-silicon simulator, built on a Mac only.
    iosArm64()
    iosSimulatorArm64()

    compilerOptions { allWarningsAsErrors.set(true) }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.cmp.runtime)
            implementation(libs.kotlinx.coroutines.core)
            // `api`: `Res` and `pluralText` hand out its `StringResource`s, and `:app` renders them.
            api(libs.cmp.components.resources)
        }
        getByName("androidHostTest").dependencies {
            implementation(project(":strings"))
            implementation(libs.junit4)
            implementation(libs.robolectric)
            implementation(project.dependencies.platform(libs.compose.bom))
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui.test.junit4)
            implementation(libs.compose.ui.test.manifest)
            // `:app`'s constraint, as a dependency: its build file says why 3.7.0.
            implementation(libs.espresso.core)
        }
    }
}

val repoRoot: Directory by rootProject.extra

/** The locale bundles, read in place, as `:app` reads them. */
val localesDir: Directory = repoRoot.dir("locales")

/** What a generator task runs on, as `:app`'s: a project's runtime jar, resolved here and never published. */
fun generatorClasspath(name: String): Configuration =
    configurations.create(name) {
        isCanBeConsumed = false
        attributes { attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME)) }
    }

/**
 * `:strings` in its Compose dialect, writing `Res`'s strings into a build directory
 * ([gatherComposeResources] reads it), so nothing generated is committed. Up to date until a bundle or
 * the generator changes.
 */
abstract class GenerateComposeStrings : JavaExec() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val locales: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty
}

val stringsGenerator = generatorClasspath("stringsGenerator")
val themeGenerator = generatorClasspath("themeGenerator")
val artGenerator = generatorClasspath("artGenerator")

dependencies {
    stringsGenerator(project(":strings"))
    themeGenerator(project(":theme"))
    artGenerator(project(":art"))
}

val generateComposeStrings =
    tasks.register<GenerateComposeStrings>("generateComposeStrings") {
        classpath = stringsGenerator
        mainClass.set("com.casco.kettle.strings.MainKt")
        locales.set(localesDir)
        output.set(layout.buildDirectory.dir("generated/strings/composeResources"))
        argumentProviders.add { listOf("--compose", locales.get().asFile.path, output.get().asFile.path) }
    }

/**
 * The faces `theme.json`'s `Fonts` names, copied out of `theme/fonts` by `:theme`, which fails naming one
 * that isn't there. `:app` generates the families that read them.
 */
abstract class GenerateFonts : JavaExec() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val theme: RegularFileProperty

    /** The whole fonts directory, since which faces are read is theme.json's to say. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val fonts: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty
}

val generateFonts =
    tasks.register<GenerateFonts>("generateFonts") {
        classpath = themeGenerator
        mainClass.set("com.casco.kettle.theme.MainKt")
        theme.set(repoRoot.file("theme.json"))
        // Committed with their OFL licences, since the build reads nothing a JS install provides (see the
        // fonts entry in docs/decisions.md).
        fonts.set(rootProject.layout.projectDirectory.dir("theme/fonts"))
        output.set(layout.buildDirectory.dir("generated/fonts/composeResources"))
        argumentProviders.add { listOf("--fonts") + listOf(theme, fonts, output).map { it.get().asFile.path } }
    }

/** Each drawing in `content/art/` as a VectorDrawable, which `Res` reads on every platform, by `:art`. */
abstract class GenerateDrawings : JavaExec() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val map: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val drawings: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty
}

val generateDrawings =
    tasks.register<GenerateDrawings>("generateDrawings") {
        classpath = artGenerator
        mainClass.set("com.casco.kettle.art.MainKt")
        map.set(repoRoot.file("content/art.json"))
        drawings.set(repoRoot.dir("content/art"))
        output.set(layout.buildDirectory.dir("generated/art/composeResources"))
        argumentProviders.add { listOf("--drawables") + listOf(map, drawings, output).map { it.get().asFile.path } }
    }

/**
 * Everything `Res` holds, in the one directory `compose.resources` takes per source set: what the three
 * generators write, and the hand-drawn icons committed in `commonMain`'s own `composeResources`. Two
 * files of one name fail rather than one winning.
 */
val gatherComposeResources =
    tasks.register<Sync>("gatherComposeResources") {
        from(generateComposeStrings, generateFonts, generateDrawings)
        from("src/commonMain/composeResources")
        into(layout.buildDirectory.dir("generated/composeResources"))
        duplicatesStrategy = DuplicatesStrategy.FAIL
    }

compose.resources {
    packageOfResClass = "com.casco.kettle.ui.res"
    // `:app` reads it until the screens move here, which is the whole of Phase 1.
    publicResClass = true
    customDirectory("commonMain", layout.dir(gatherComposeResources.map { it.destinationDir }))
}

/** The same bundles, for the round-trip test, as `:app`'s `LocaleBundles`. */
class LocaleBundles(
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val dir: Directory,
) : CommandLineArgumentProvider {
    override fun asArguments() = listOf("-Dkettle.localesDir=${dir.asFile.absolutePath}")
}

// `:app`'s Robolectric settings, for the reasons its build file gives: a JDK 21 test JVM for SDK 37,
// and the `jdk.internal.access` export its sandbox setup needs.
tasks.withType<Test>().configureEach {
    jvmArgumentProviders.add(LocaleBundles(localesDir))
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) })
    jvmArgs("--add-exports=java.base/jdk.internal.access=ALL-UNNAMED")
}

/**
 * The Compose BOM `:app` builds with against the Jetpack Compose that CMP maps to. Two versions of one
 * toolkit in one APK resolve to the newer, so a BOM bumped past CMP (or CMP past the BOM) would ship
 * `:ui`'s screens on a Compose that CMP was never built or tested against, with nothing failing. This
 * makes a bump of either a decision about both.
 *
 * `androidRuntimeClasspath` holds CMP's own mapping only while nothing BOM-managed is a dependency of
 * `:ui`; the second configuration is the BOM alone, resolved for the same Android variant.
 */
val composeFromBom: Configuration =
    configurations.create("composeFromBom") {
        isCanBeConsumed = false
        val android = configurations.getByName("androidRuntimeClasspath").attributes
        attributes {
            android.keySet().forEach { key ->
                @Suppress("UNCHECKED_CAST")
                attribute(key as Attribute<Any>, android.getAttribute(key)!!)
            }
        }
    }

dependencies {
    composeFromBom(platform(libs.compose.bom))
    composeFromBom(libs.compose.ui)
}

/** The resolved `androidx.compose.ui:ui` in [configuration], as a provider the configuration cache keeps. */
fun composeUiVersion(configuration: String): Provider<String> =
    configurations.getByName(configuration).incoming.resolutionResult.rootComponent.map { root ->
        val seen = mutableSetOf(root)
        val queue = ArrayDeque(listOf(root))
        while (queue.isNotEmpty()) {
            val component = queue.removeFirst()
            val id = component.moduleVersion
            if (id?.group == "androidx.compose.ui" && id.name == "ui") return@map id.version
            component.dependencies
                .filterIsInstance<org.gradle.api.artifacts.result.ResolvedDependencyResult>()
                .map { it.selected }
                .filter(seen::add)
                .forEach(queue::addLast)
        }
        error("androidx.compose.ui:ui isn't in $configuration")
    }

abstract class CheckComposeAlignment : DefaultTask() {
    @get:Input
    abstract val fromCmp: Property<String>

    @get:Input
    abstract val fromBom: Property<String>

    @TaskAction
    fun check() {
        check(fromCmp.get() == fromBom.get()) {
            "Compose Multiplatform resolves androidx.compose.ui ${fromCmp.get()} but the Compose BOM pins " +
                "${fromBom.get()}. Move composeBom in libs.versions.toml to the release that maps to " +
                "composeMultiplatform, or the other way round."
        }
    }
}

val checkComposeAlignment =
    tasks.register<CheckComposeAlignment>("checkComposeAlignment") {
        fromCmp.set(composeUiVersion("androidRuntimeClasspath"))
        fromBom.set(composeUiVersion("composeFromBom"))
    }

tasks.named("check") { dependsOn(checkComposeAlignment) }
