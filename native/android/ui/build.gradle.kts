import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeCompile

// The Compose Multiplatform UI both apps share (M8, #407): the shell, its back stack, every screen, the
// theme and `Res`. `:app` hosts it on Android, and the iOS app will in Phase 2.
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
    // PROTOTYPE #763: the framework native/ios-prototype links.
    iosSimulatorArm64 {
        binaries.framework {
            baseName = "KettleProto"
            isStatic = true
            binaryOption("bundleId", "com.casco.kettle.proto")
        }
    }

    compilerOptions {
        allWarningsAsErrors.set(false)
        // `PlatformLocale` is an expect class, a feature Kotlin still calls beta and warns of at each use.
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain.dependencies {
            // `api`: the screens' types are the domain's.
            api(project(":shared"))
            implementation(libs.cmp.runtime)
            implementation(libs.cmp.ui)
            implementation(libs.cmp.foundation)
            implementation(libs.cmp.material3)
            implementation(libs.cmp.lifecycle.runtime.compose)
            implementation(libs.cmp.navigation.compose)
            // The workout editor's block drag (#242). Nothing it adds touches the network (#226).
            implementation(libs.reorderable)
            // `ShippedContent`'s two lists. `:shared` reads its JSON with it too.
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            // `api`: `Res` and `pluralText` hand out its `StringResource`s, and `:app` renders them.
            api(libs.cmp.components.resources)
        }
        // The previews, which Android Studio draws.
        androidMain.dependencies {
            implementation(libs.cmp.ui.tooling.preview)
        }
        iosTest.dependencies {
            implementation(kotlin("test"))
        }
        // `support` is the helpers `:app`'s suites use too, which its build file adds to its own tests.
        getByName("androidHostTest").kotlin.srcDir("src/androidHostTest/support")
        getByName("androidHostTest").dependencies {
            implementation(project(":strings"))
            implementation(project(":theme"))
            implementation(libs.junit4)
            implementation(libs.robolectric)
            implementation(project.dependencies.platform(libs.compose.bom))
            implementation(libs.compose.foundation)
            implementation(libs.activity.compose)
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

/** The theme, read in place, so a color has one home. */
val themeFile: RegularFile = repoRoot.file("theme.json")

/** The faces it names, committed with their OFL licences. */
val fontsDir: Directory = rootProject.layout.projectDirectory.dir("theme/fonts")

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
 * that isn't there. [generateTheme] writes the families that read them.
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
        theme.set(themeFile)
        // Committed, since the build reads nothing a JS install provides (see the fonts entry in
        // docs/decisions.md).
        fonts.set(fontsDir)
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
 * `theme.json` as a Kotlin source file in a build directory, by `:theme`, so a color changed there reaches
 * Compose on the next build with no hand edit. The faces its `Fonts` names are [generateFonts]'.
 */
abstract class GenerateTheme : JavaExec() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val theme: RegularFileProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty
}

val generateTheme =
    tasks.register<GenerateTheme>("generateTheme") {
        classpath = themeGenerator
        mainClass.set("com.casco.kettle.theme.MainKt")
        theme.set(themeFile)
        output.set(layout.buildDirectory.dir("generated/theme/kotlin"))
        argumentProviders.add { listOf(theme, output).map { it.get().asFile.path } }
    }

/**
 * `art.json` as an id → `Res.drawable` lookup, by `:art`, the drawings themselves being
 * [generateDrawings]'. It fails the build on any SVG outside the subset it accepts, and on a map and
 * directory that disagree.
 */
abstract class GenerateArt : JavaExec() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val map: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val drawings: DirectoryProperty

    @get:OutputDirectory
    abstract val source: DirectoryProperty
}

val generateArt =
    tasks.register<GenerateArt>("generateArt") {
        classpath = artGenerator
        mainClass.set("com.casco.kettle.art.MainKt")
        map.set(repoRoot.file("content/art.json"))
        drawings.set(repoRoot.dir("content/art"))
        source.set(layout.buildDirectory.dir("generated/art/kotlin"))
        argumentProviders.add { listOf(map, drawings, source).map { it.get().asFile.path } }
    }

// `iosMain`'s metadata alone, for the IDE and nothing that ships: its loader warns of libraries CMP brings
// twice, under Jetpack's coordinates and its own. Each iOS target still compiles these sources at zero.
tasks.withType<KotlinNativeCompile>().matching { it.name == "compileIosMainKotlinMetadata" }.configureEach {
    compilerOptions.allWarningsAsErrors.set(false)
}

// Every target's, so iOS reads the one theme too. A task as a source directory carries its dependency.
kotlin.sourceSets.commonMain {
    kotlin.srcDir(generateTheme.map { it.output })
    kotlin.srcDir(generateArt.map { it.source })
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
    // `:app` reads it too, for the notifications, the widget and the reminder.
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

/** `content/`, which the import screen's tests read as the app ships it. */
class ShippedFiles(
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val dir: Directory,
) : CommandLineArgumentProvider {
    override fun asArguments() = listOf("-Dkettle.contentDir=${dir.asFile.absolutePath}")
}

/** The same theme and its fonts, for the theme test to hold every generated token against its source. */
class ThemeSource(
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val file: RegularFile,
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val fonts: Directory,
) : CommandLineArgumentProvider {
    override fun asArguments() =
        listOf("-Dkettle.themeFile=${file.asFile.absolutePath}", "-Dkettle.fontsDir=${fonts.asFile.absolutePath}")
}

/** Both modules' sources, which the scans for a wrong edge or a glyph icon read as text (`uiSources`). */
class ScannedSources(
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val files: FileCollection,
) : CommandLineArgumentProvider {
    override fun asArguments() = emptyList<String>()
}

// `:app`'s Robolectric settings, for the reasons its build file gives: a JDK 21 test JVM for SDK 37,
// and the `jdk.internal.access` export its sandbox setup needs.
tasks.withType<Test>().configureEach {
    jvmArgumentProviders.add(LocaleBundles(localesDir))
    jvmArgumentProviders.add(ShippedFiles(repoRoot.dir("content")))
    jvmArgumentProviders.add(ThemeSource(themeFile, fontsDir))
    jvmArgumentProviders.add(ScannedSources(fileTree("src") + fileTree("../app/src/main/java")))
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
    composeFromBom(libs.compose.material3)
}

/** The resolved `androidx.compose.[group]:[name]` in [configuration], as a provider the configuration cache keeps. */
fun composeVersion(
    configuration: String,
    group: String,
    name: String,
): Provider<String> =
    configurations.getByName(configuration).incoming.resolutionResult.rootComponent.map { root ->
        val seen = mutableSetOf(root)
        val queue = ArrayDeque(listOf(root))
        while (queue.isNotEmpty()) {
            val component = queue.removeFirst()
            val id = component.moduleVersion
            if (id?.group == "androidx.compose.$group" && id.name == name) return@map id.version
            component.dependencies
                .filterIsInstance<org.gradle.api.artifacts.result.ResolvedDependencyResult>()
                .map { it.selected }
                .filter(seen::add)
                .forEach(queue::addLast)
        }
        error("androidx.compose.$group:$name isn't in $configuration")
    }

abstract class CheckComposeAlignment : DefaultTask() {
    /** Each library's version, by its name: material3 has a release line of its own on both sides. */
    @get:Input
    abstract val fromCmp: MapProperty<String, String>

    @get:Input
    abstract val fromBom: MapProperty<String, String>

    @TaskAction
    fun check() {
        check(fromCmp.get() == fromBom.get()) {
            "Compose Multiplatform resolves ${fromCmp.get()} but the Compose BOM pins " +
                "${fromBom.get()}. Move composeBom in libs.versions.toml to the release that maps to " +
                "composeMultiplatform and composeMultiplatformMaterial3, or the other way round."
        }
    }
}

val checkComposeAlignment =
    tasks.register<CheckComposeAlignment>("checkComposeAlignment") {
        for ((group, name) in listOf("ui" to "ui", "material3" to "material3")) {
            fromCmp.put(name, composeVersion("androidRuntimeClasspath", group, name))
            fromBom.put(name, composeVersion("composeFromBom", group, name))
        }
    }

tasks.named("check") { dependsOn(checkComposeAlignment) }
