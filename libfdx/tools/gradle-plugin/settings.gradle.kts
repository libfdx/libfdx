pluginManagement {
    repositories {
        google {
            content { excludeGroupByRegex("org\\.teavm(\\..*)?") }
        }
        mavenCentral()
        maven {
            url = uri("https://central.sonatype.com/repository/maven-snapshots/")
        }
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven {
            url = uri("../../../build/staging-deploy")
        }
        maven {
            url = uri("../../../build/snapshot-deploy")
        }
        google {
            content { excludeGroupByRegex("org\\.teavm(\\..*)?") }
        }
        mavenCentral()
        maven {
            url = uri("https://teavm.org/maven/repository")
            content { includeGroupByRegex("org\\.teavm(\\..*)?") }
        }
        maven {
            url = uri("https://central.sonatype.com/repository/maven-snapshots/")
        }
        gradlePluginPortal()
    }
    versionCatalogs {
        create("libs") {
            from(files("../../../gradle/libs.versions.toml"))
        }
    }
}

apply(from = "../../../gradle/snapshot-version.settings.gradle.kts")
