package com.ryandens.javaagent.otel

import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class OTelExtensionFunctionalTest {
    @ParameterizedTest
    @ValueSource(ints = [0, 1, 2])
    fun `extendedAgent embeds every otelExtension jar`(
        extensionCount: Int,
        @TempDir projectDir: File,
    ) {
        writeJar(File(projectDir, "libs/agent.jar"), "io/opentelemetry/javaagent/OpenTelemetryAgent.class")
        val extensionNames = (1..extensionCount).map { "extension-$it.jar" }
        extensionNames.forEach { writeJar(File(projectDir, "libs/$it"), "META-INF/services/example") }

        File(projectDir, "settings.gradle.kts").writeText("""rootProject.name = "extensions-test"""")
        File(projectDir, "build.gradle.kts").writeText(
            """
            plugins {
                id("com.ryandens.javaagent-otel-modification")
            }

            dependencies {
                otel(files("libs/agent.jar"))
                ${extensionNames.joinToString("\n") { """otelExtension(files("libs/$it"))""" }}
            }
            """.trimIndent(),
        )

        val result =
            GradleRunner
                .create()
                .forwardOutput()
                .withPluginClasspath()
                .withArguments("extendedAgent", "--configuration-cache")
                .withProjectDir(projectDir)
                .build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":extendedAgent")?.outcome)
        val embeddedExtensions =
            ZipFile(File(projectDir, "build/agents/extended-opentelemetry-javaagent.jar")).use { agent ->
                agent
                    .entries()
                    .asSequence()
                    .map { it.name }
                    .filter { it.startsWith("extensions/") && it.endsWith(".jar") }
                    .toSet()
            }
        assertEquals(extensionNames.map { "extensions/$it" }.toSet(), embeddedExtensions)
    }

    private fun writeJar(
        jar: File,
        entryName: String,
    ) {
        jar.parentFile.mkdirs()
        ZipOutputStream(jar.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry(entryName))
            zip.closeEntry()
        }
    }
}
