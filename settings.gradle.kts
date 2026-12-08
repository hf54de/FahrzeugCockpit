pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven {
            url = uri("test-repository")
            content {
                includeModule("androidx.lifecycle", "lifecycle-common")
                includeModule("androidx.annotation", "annotation")
                includeModule("androidx.annotation", "annotation-experimental")
            }
        }
        google(); mavenCentral()
    }
}
rootProject.name = "StellantisApp"
include(":app")
