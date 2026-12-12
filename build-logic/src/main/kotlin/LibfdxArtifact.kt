import org.gradle.api.Project
import org.gradle.api.plugins.BasePluginExtension
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.getByType

fun Project.libfdxArtifact(id: String) {
    extensions.getByType<BasePluginExtension>().archivesName.set(id)
    extensions.getByType<PublishingExtension>().publications.create<MavenPublication>("maven") {
        artifactId = id
        from(components.getByName("java"))
    }
}
