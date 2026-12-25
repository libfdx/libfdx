
plugins {
    id("maven-publish")
    alias(libs.plugins.android.library)
}

val androidCompileSdkVersion = providers.gradleProperty("androidCompileSdk").get().toInt()
val androidMinSdkVersion = providers.gradleProperty("androidMinSdk").get().toInt()


android {
    namespace = "io.github.libfdx.graphics.wgpu.android"
    compileSdk = androidCompileSdkVersion

    defaultConfig {
        minSdk = androidMinSdkVersion
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

val moduleName = "wgpu_android_jni"

base {
    archivesName.set(moduleName)
}

val localNatives = gradle.includedBuilds.find { it.name == "jWebGPU" }?.let {
    val backend = System.getProperty("libfdx.test.wgpuLoader", "WGPU").lowercase()
    fileTree(it.projectDir.resolve("webgpu/bindings/jni/build/classifiers")) {
        include("android-*-$backend.jar")
    }
}

dependencies {
    api(project(":libfdx:framework:providers:graphics:wgpu:core"))
    api(libs.jwebgpu.jni)
    runtimeOnly(variantOf(libs.jwebgpu.jni) { classifier("android-arm64-v8a-wgpu") })
    runtimeOnly(variantOf(libs.jwebgpu.jni) { classifier("android-armeabi-v7a-wgpu") })
    runtimeOnly(variantOf(libs.jwebgpu.jni) { classifier("android-x86-wgpu") })
    runtimeOnly(variantOf(libs.jwebgpu.jni) { classifier("android-x86_64-wgpu") })
    if (localNatives != null) runtimeOnly(localNatives)
}
val androidJavadocJar = tasks.register("androidJavadocJar", org.gradle.api.tasks.bundling.Jar::class) {
    archiveClassifier.set("javadoc")
}

tasks.register("androidSourcesJar", org.gradle.api.tasks.bundling.Jar::class) {
    archiveClassifier.set("sources")
    from(layout.projectDirectory.dir("src/main/java"))
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            artifactId = moduleName
            artifact(androidJavadocJar)
        }
    }
}

afterEvaluate {
    publishing {
        publications.named<MavenPublication>("maven") {
            from(components["release"])
        }
    }
}
