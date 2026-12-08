import com.github.xpenatan.easypublishing.EasyPublishingExtension

val release = libs.versions.libfdxRelease.get()
val ref = providers.environmentVariable("LIBFDX_REF").orNull?.trim()?.removePrefix("refs/tags/")
val releaseGenerator = providers.gradleProperty("libfdx.projectGenerator.release").orNull.toBoolean()
    || ref == release || ref == "v$release"

val publishing = rootProject.extensions.getByType<EasyPublishingExtension>()
extra["generatorLibfdxVersion"] = if (releaseGenerator) release else publishing.snapshotVersion.get()
extra["generatorChannel"] = if (releaseGenerator) "release" else "snapshot"
