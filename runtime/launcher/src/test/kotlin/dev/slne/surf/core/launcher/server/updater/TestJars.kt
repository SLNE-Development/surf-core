package dev.slne.surf.core.launcher.server.updater

import java.nio.file.Files
import java.nio.file.Path
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream

/** Builds small plugin jars with a descriptor for tests. */
object TestJars {
    fun paper(path: Path, id: String, version: String, apiVersion: String? = "26.3", website: String? = null): Path =
        write(path, "paper-plugin.yml", buildString {
            apiVersion?.let { append("api-version: \"$it\"\n") }
            append("name: $id\nversion: $version\nmain: x.Main\n")
            website?.let { append("website: $it\n") }
        })

    fun velocity(path: Path, id: String, version: String, url: String? = null): Path =
        write(path, "velocity-plugin.json", buildString {
            append("{\"id\": \"$id\", \"version\": \"$version\"")
            url?.let { append(", \"url\": \"$it\"") }
            append("}")
        })

    fun minestom(path: Path, id: String, version: String): Path =
        write(path, "minestom-plugin.json", "{\"id\": \"$id\", \"name\": \"$id\", \"version\": \"$version\"}")

    fun write(path: Path, descriptor: String, content: String): Path {
        Files.createDirectories(path.toAbsolutePath().parent)
        JarOutputStream(Files.newOutputStream(path)).use { output ->
            output.putNextEntry(JarEntry(descriptor))
            output.write(content.toByteArray())
            output.closeEntry()
        }
        return path
    }
}
