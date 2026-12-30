// The native app (docs/native-migration-plan.md). `:shared` is the Kotlin Multiplatform domain the
// iOS app reuses; `:ui` the Compose Multiplatform UI it draws too (M8, #407); `:app` is the Android app,
// and `:ios` the iOS app's Kotlin half, the framework `native/ios` links. `:strings` generates the
// string resources of `:app` and `:ui` from the locale bundles, `:theme` `:ui`'s Compose theme and its
// fonts from `theme.json`, and `:art` `:ui`'s exercise drawings and the lookup of them, from
// `content/art/`.
// `:benchmark` times a cold start to a drawn home screen, the shell's against today's app.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "kettle"
include(":shared", ":ui", ":app", ":ios", ":strings", ":theme", ":art", ":benchmark", ":repo-checks")
