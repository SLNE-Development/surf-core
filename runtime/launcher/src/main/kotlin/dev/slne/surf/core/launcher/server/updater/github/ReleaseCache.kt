package dev.slne.surf.core.launcher.server.updater.github

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import dev.slne.surf.core.launcher.server.updater.io.moveReplacingAtomically
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/**
 * ETag cache of release lookups, kept across launcher runs in one JSON file: URL -> (ETag, body).
 * A broken file is ignored (the next lookups simply are unconditional).
 */
class ReleaseCache(private val file: Path?) {
    data class Entry(val etag: String, val body: ByteArray)

    private val entries = ConcurrentHashMap<String, Entry>()
    private val mapper = ObjectMapper()

    init {
        val source = file
        if (source != null && Files.isRegularFile(source)) {
            try {
                mapper.readTree(source.toFile()).fields().forEach { (url, node) ->
                    val etag = node.path("etag").asText("")
                    val body = node.path("body").asText("")
                    if (etag.isNotEmpty() && body.isNotEmpty()) {
                        entries[url] = Entry(etag, Base64.getDecoder().decode(body))
                    }
                }
            } catch (_: Exception) {
                entries.clear()
            }
        }
    }

    fun get(url: String): Entry? = entries[url]

    fun put(url: String, etag: String, body: ByteArray) {
        entries[url] = Entry(etag, body)
    }

    @Synchronized
    fun persist() {
        val target = file ?: return
        val root: ObjectNode = mapper.createObjectNode()
        entries.toSortedMap().forEach { (url, entry) ->
            root.putObject(url)
                .put("etag", entry.etag)
                .put("body", Base64.getEncoder().encodeToString(entry.body))
        }
        Files.createDirectories(target.toAbsolutePath().parent)
        val temporary = Files.createTempFile(target.toAbsolutePath().parent, ".github-cache-", ".tmp")
        try {
            Files.write(temporary, mapper.writeValueAsBytes(root))
            moveReplacingAtomically(temporary, target.toAbsolutePath())
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
