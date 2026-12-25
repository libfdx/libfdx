import java.util.Properties

pluginManagement {
    repositories {
        google {
            content {
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.google.android")
                includeGroup("com.google.testing.platform")
            }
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

include(":libfdx:framework:math")
include(":libfdx:framework:json")
include(":libfdx:framework:collections")
include(":libfdx:framework:application")
include(":libfdx:framework:audio")
include(":libfdx:extensions:audio:loaders")
include(":libfdx:extensions:audio:openal")
include(":libfdx:extensions:audio:web")
include(":libfdx:framework:fdx:core")
include(":libfdx:framework:fdx:fdx-build")
include(":libfdx:framework:fdx:platform:shared")
include(":libfdx:framework:fdx:platform:desktop")
include(":libfdx:framework:fdx:platform:android")
include(":libfdx:framework:fdx:platform:web")
include(":libfdx:framework:display")
include(":libfdx:framework:files")
include(":libfdx:framework:input")
include(":libfdx:framework:net")
include(":libfdx:framework:storage")
include(":libfdx:framework:assets:manager")
include(":libfdx:framework:assets:loaders")
include(":libfdx:framework:graphics")
include(":libfdx:framework:shader-graph:core")
include(":libfdx:framework:shader-graph:runtime")
include(":libfdx:framework:providers:graphics:gl:core")
include(":libfdx:framework:providers:graphics:gl:platform:desktop")
include(":libfdx:framework:providers:graphics:gl:platform:desktop_cpp")
include(":libfdx:framework:providers:graphics:gl:platform:web")
include(":libfdx:framework:providers:graphics:vulkan:core")
include(":libfdx:framework:providers:graphics:vulkan:platform:desktop")
include(":libfdx:framework:providers:graphics:vulkan:platform:desktop_cpp")
include(":libfdx:framework:providers:graphics:vulkan:platform:android_jni")
include(":libfdx:framework:providers:graphics:d3d12:core")
include(":libfdx:framework:providers:graphics:wgpu:core")
include(":libfdx:framework:providers:graphics:wgpu:platform:desktop_jni")
include(":libfdx:framework:providers:graphics:wgpu:platform:desktop_ffm")
include(":libfdx:framework:providers:graphics:wgpu:platform:android_jni")
include(":libfdx:framework:providers:graphics:wgpu:platform:web")
include(":libfdx:framework:camera")
include(":libfdx:framework:g2d")
include(":libfdx:extensions:tiled:core")
include(":libfdx:extensions:tiled:g2d")
include(":libfdx:framework:g3d")
include(":libfdx:framework:ui-kit")
include(":libfdx:extensions:scenario_validator:core")
include(":libfdx:extensions:scenario_validator:ui-kit")
include(":libfdx:tools:font")
include(":libfdx:tools:ui-preview")
include(":libfdx:tools:shader-graph-editor")
include(":libfdx:tools:texturepacker")
include(":libfdx:tools:ibl")
include(":libfdx:tools:impostor")
include(":libfdx:tools:shader")
include(":libfdx:tools:project-generator:core")
include(":libfdx:tools:project-generator:ui")
include(":libfdx:tools:project-generator:platform:desktop")
include(":libfdx:tools:project-generator:platform:web")
include(":libfdx:extensions:graphics:effects")
include(":libfdx:extensions:graphics:fog-of-war:g2d")
include(":libfdx:extensions:graphics:fog-of-war:g3d")
include(":libfdx:extensions:graphics:impostors")
include(":libfdx:extensions:graphics:outlines:g2d")
include(":libfdx:extensions:graphics:outlines:g3d")
include(":libfdx:extensions:graphics:particles:core")
include(":libfdx:extensions:graphics:particles:g2d")
include(":libfdx:extensions:graphics:particles:g3d")
include(":libfdx:extensions:graphics:planar-reflections")
include(":libfdx:extensions:graphics:terrain")
include(":libfdx:extensions:graphics:visibility")
include(":libfdx:extensions:graphics:water")
include(":libfdx:extensions:graphics:wind")
include(":libfdx:extensions:graphics:meshoptimizer:core")
include(":libfdx:extensions:graphics:shader-graph:g2d")
include(":libfdx:extensions:graphics:shader-graph:g3d")
include(":libfdx:extensions:graphics:shader-graph:ui-kit")
include(":libfdx:extensions:net:webrtc:core")
include(":libfdx:extensions:net:webrtc:signaling_server")
include(":libfdx:extensions:net:webrtc:platform:desktop_jni")
include(":libfdx:extensions:net:webrtc:platform:web")
include(":libfdx:extensions:net:webrtc:platform:android_jni")
include(":libfdx:backends:desktop")
include(":libfdx:backends:cpp_shared")
include(":libfdx:backends:desktop_cpp")
include(":libfdx:backends:android")
include(":libfdx:backends:web")
include(":tests:core")
include(":tests:platform:desktop")
include(":tests:platform:desktop_native")
include(":tests:platform:android")
include(":tests:platform:web")
include(":benchmark:core")
include(":tests:runner")
include(":benchmark:platform:desktop")
include(":benchmark:platform:desktop_native")
include(":benchmark:platform:plugin")
include(":samples:base:starter-project:core")
include(":samples:base:starter-project:platform:desktop")
include(":samples:base:starter-project:platform:android")
include(":samples:base:starter-project:platform:web")
include(":samples:ui:scoreboard:core")
include(":samples:ui:scoreboard:platform:desktop")
include(":samples:ui:scoreboard:platform:web")
include(":samples:3d:orbit-scene:core")
include(":samples:3d:orbit-scene:platform:desktop")
include(":samples:3d:orbit-scene:platform:web")
include(":samples:3d:cedar-inlet:art")
include(":samples:3d:cedar-inlet:core")
include(":samples:3d:cedar-inlet:platform:desktop")
include(":samples:3d:cedar-inlet:platform:web")
include(":samples:2d:sprite-movement:core")
include(":samples:2d:sprite-movement:platform:desktop")
include(":samples:2d:sprite-movement:platform:android")
include(":samples:2d:sprite-movement:platform:web")
include(":samples:2d:platformer:core")
include(":samples:2d:platformer:platform:desktop")
include(":samples:2d:platformer:platform:android")
include(":samples:2d:platformer:platform:web")
include(":samples:2d:multiplayer-webrtc:core")
include(":samples:2d:multiplayer-webrtc:platform:desktop")
include(":samples:2d:multiplayer-webrtc:platform:android")
include(":samples:2d:multiplayer-webrtc:platform:web")
include(":samples:graphics:shader-graph:core")
include(":samples:graphics:shader-graph:platform:desktop")
include(":samples:graphics:shader-graph:platform:web")
include(":samples:graphics:shader-graph:platform:android")

includeBuild("build-logic")
includeBuild("libfdx/tools/gradle-plugin")

val localProperties = Properties()
providers.fileContents(layout.settingsDirectory.file("local.properties")).asText.orNull?.let { contents ->
    localProperties.load(contents.reader())
}

fun settingsProperty(name: String): String? =
    gradle.startParameter.projectProperties[name]
        ?: localProperties.getProperty(name)
        ?: providers.gradleProperty(name).orNull

val configuredJNativeDir = settingsProperty("jnative.dir")
val jnativeCheckout = configuredJNativeDir ?: "../jNative"
val useLocalJNative = settingsProperty("jnative.local")?.toBoolean()
    ?: (configuredJNativeDir != null || file(jnativeCheckout).isDirectory)
if (useLocalJNative) {
    includeBuild(jnativeCheckout) {
        name = "jnative"
        dependencySubstitution {
            val group = "com.github.xpenatan.jNative"
            substitute(module("$group:jnative-api")).using(project(":jNative:api"))
            substitute(module("$group:jnative-core")).using(project(":jNative:core"))
            substitute(module("$group:jnative-compiler")).using(project(":jNative:compiler"))
            substitute(module("$group:jnative-backend-cpp")).using(project(":jNative:backend:cpp"))
            substitute(module("$group:jnative-toolchain-cmake")).using(project(":jNative:toolchain:cmake"))
            substitute(module("$group:jnative-runtime")).using(project(":jNative:runtime"))
            substitute(module("$group:jnative-interop")).using(project(":jNative:interop"))
            substitute(module("$group:jnative-substitution")).using(project(":jNative:substitution"))
            substitute(module("$group:jnative-substitution-processor")).using(project(":jNative:substitution-processor"))
            substitute(module("$group:jnative-classlib")).using(project(":jNative:classlib"))
            substitute(module("$group:jnative-cli")).using(project(":jNative:cli"))
        }
    }
}

if (settingsProperty("jparser.local").toBoolean()) {
    includeBuild(settingsProperty("jparser.dir") ?: "../jParser") {
        name = "jParser"
        dependencySubstitution {
            val group = "com.github.xpenatan.jParser"
            substitute(module("$group:$group.gradle.plugin")).using(project(":gradle-plugin"))
            substitute(module("$group:gen-build-tool")).using(project(":jParser:gen:gen-build-tool"))
            substitute(module("$group:api-core")).using(project(":jParser:api:api-core"))
            substitute(module("$group:loader-core")).using(project(":jParser:loader:loader-core"))
            substitute(module("$group:loader-web")).using(project(":jParser:loader:loader-web"))
            substitute(module("$group:jvm")).using(project(":jParser:runtime:core"))
        }
    }
}

if (settingsProperty("jwebgpu.local").toBoolean()) {
    includeBuild(settingsProperty("jwebgpu.dir") ?: "../jWebGPU") {
        name = "jWebGPU"
        dependencySubstitution {
            val group = "com.github.xpenatan.jWebGPU"
            substitute(module("$group:webgpu-core")).using(project(":webgpu:core"))
            // Desktop and Android load their local native JARs from the binding build directories.
            substitute(module("$group:webgpu-jni")).using(project(":webgpu:bindings:jni")).withoutArtifactSelectors()
            substitute(module("$group:webgpu-ffm")).using(project(":webgpu:bindings:ffm")).withoutArtifactSelectors()
            substitute(module("$group:webgpu-web")).using(project(":webgpu:bindings:web"))
        }
    }
}
