plugins {
    id("org.jetbrains.kotlin.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xjvm-default=all")
    }
}

dependencies {
    // The app supplies these classes at runtime: never bundle them in a plugin.
    compileOnly(project(":provider-api"))
}

/**
 * Builds an installable plugin: build/plugin/sample-plugin.jar, containing classes.dex
 * and the META-INF/services entry. Run: ./gradlew :sample-plugin:dexJar
 */
val dexJar by tasks.registering {
    dependsOn(tasks.named("jar"))
    val jarFile = tasks.named<Jar>("jar").flatMap { it.archiveFile }
    val outDir = layout.buildDirectory.dir("plugin")
    inputs.file(jarFile)
    outputs.dir(outDir)
    doLast {
        val sdk = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")
            ?: error("Set ANDROID_HOME to your Android SDK")
        val buildTools = File(sdk, "build-tools").listFiles()!!.maxByOrNull { it.name }!!
        val androidJar = File(sdk, "platforms").listFiles()!!.maxByOrNull { it.name }!!.resolve("android.jar")
        val out = outDir.get().asFile.apply { deleteRecursively(); mkdirs() }
        val dexOut = File(out, "dex").apply { mkdirs() }
        val apiJars = project(":provider-api").tasks.named<Jar>("jar").get().archiveFile.get().asFile
        project.exec {
            commandLine(
                File(buildTools, "d8").absolutePath, "--release", "--min-api", "23",
                "--lib", androidJar.absolutePath, "--classpath", apiJars.absolutePath,
                "--output", dexOut.absolutePath, jarFile.get().asFile.absolutePath
            )
        }
        val pluginJar = File(out, "sample-plugin.jar")
        ant.withGroovyBuilder {
            "jar"("destfile" to pluginJar) {
                "fileset"("dir" to dexOut)
                "zipfileset"("src" to jarFile.get().asFile, "includes" to "META-INF/services/**")
            }
        }
        println("Plugin written to ${pluginJar.absolutePath}")
    }
}
tasks.named("dexJar") { dependsOn(":provider-api:jar") }
