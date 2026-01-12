pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { setUrl("https://jitpack.io") }
    }
}

includeBuild("./Fossify_Commons_Fork") {
    dependencySubstitution {
        substitute(module("org.fossify:commons"))
            .using(project(":commons"))
    }
}
include(":app")
