import java.net.URI
import org.gradle.api.artifacts.dsl.RepositoryHandler
import org.gradle.api.artifacts.repositories.MavenArtifactRepository

// Keep each repository's position and content filters. Only replace Central
// for dependency reads, including the build-logic and Gradle plugin builds.
fun RepositoryHandler.useCentralMirror() {
    withType<MavenArtifactRepository>().configureEach {
        if (url.toString().trimEnd('/') == "https://repo.maven.apache.org/maven2") {
            url = URI("https://maven-central.storage-download.googleapis.com/maven2/")
        }
    }
}

beforeSettings {
    pluginManagement.repositories.useCentralMirror()
    dependencyResolutionManagement.repositories.useCentralMirror()
}

beforeProject {
    repositories.useCentralMirror()
    buildscript.repositories.useCentralMirror()
}
