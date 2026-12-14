// The Kotlin DSL plugin is on the portal. Its Kotlin classpath comes from Central.
pluginManagement {
    repositories {
        gradlePluginPortal {
            content { includeGroupAndSubgroups("org.gradle.kotlin") }
        }
        mavenCentral()
    }
}

rootProject.name = "libfdx-build-logic"
