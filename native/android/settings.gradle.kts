// The native app (docs/native-migration-plan.md). `:shared` is the Kotlin Multiplatform domain the
// iOS app reuses later; `:ui` the Compose Multiplatform UI the screens move into over M8 (#407); `:app`
// is the Android app. `:strings` generates the string resources of `:app` and `:ui` from the locale
// bundles, `:theme` `:app`'s Compose theme and `:ui`'s fonts from `theme.json`, and `:art` `:ui`'s
// exercise drawings, with `:app`'s lookup of them, from `content/art/`.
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
include(":shared", ":ui", ":app", ":strings", ":theme", ":art", ":benchmark", ":repo-checks")
