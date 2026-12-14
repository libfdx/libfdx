pluginManagement {
    repositories {
        gradlePluginPortal {
            content { includeGroupAndSubgroups("org.gradle.kotlin") }
        }
        mavenCentral {
            mavenContent { releasesOnly() }
        }
        maven {
            url = uri("https://central.sonatype.com/repository/maven-snapshots/")
            mavenContent { snapshotsOnly() }
        }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven {
            url = uri("../../../build/staging-deploy")
            content { includeGroupAndSubgroups("io.github.libfdx") }
        }
        maven {
            url = uri("../../../build/snapshot-deploy")
            content { includeGroupAndSubgroups("io.github.libfdx") }
        }
        mavenCentral {
            mavenContent { releasesOnly() }
        }
        maven {
            url = uri("https://teavm.org/maven/repository")
            content { includeVersionByRegex("org\\.teavm(\\..*)?", ".+", ".+-.*") }
        }
        maven {
            url = uri("https://central.sonatype.com/repository/maven-snapshots/")
            mavenContent { snapshotsOnly() }
        }
    }
    versionCatalogs {
        create("libs") {
            from(files("../../../gradle/libs.versions.toml"))
        }
    }
}
