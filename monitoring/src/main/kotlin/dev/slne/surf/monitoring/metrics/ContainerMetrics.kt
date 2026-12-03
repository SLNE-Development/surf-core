package dev.slne.surf.monitoring.metrics

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Memory and CPU of the process as the operating system and its container see them, which the
 * JVM's own metrics do not show: the resident set size (heap, metaspace, direct buffers, native
 * libraries together) and the cgroup limits a Pterodactyl or Docker container runs under. With
 * those the dashboards can tell how close a server is to being killed by the OOM killer and how
 * often its CPU limit throttles it.
 *
 * Linux only; elsewhere (and for files that do not exist) every value is `null` and the gauges stay
 * empty. Supports cgroup v2 (unified hierarchy) and v1.
 */
class ContainerMetrics(private val root: Path = Paths.get("/")) {
    /** Resident set size of this process in bytes (`VmRSS` of `/proc/self/status`). */
    fun residentBytes(): Long? = read("proc/self/status")?.let(::parseVmRss)

    /** Memory limit of the container in bytes; `null` without a limit. */
    fun memoryLimitBytes(): Long? =
        read("sys/fs/cgroup/memory.max")?.let(::parseLimit)
            ?: read("sys/fs/cgroup/memory/memory.limit_in_bytes")?.let(::parseLimit)

    /** Memory the container uses (including the page cache it can reclaim), in bytes. */
    fun memoryUsageBytes(): Long? =
        read("sys/fs/cgroup/memory.current")?.trim()?.toLongOrNull()
            ?: read("sys/fs/cgroup/memory/memory.usage_in_bytes")?.trim()?.toLongOrNull()

    /** CPU limit of the container in cores (`2.5` = 250 % of one core); `null` without a limit. */
    fun cpuLimitCores(): Double? =
        read("sys/fs/cgroup/cpu.max")?.let(::parseCpuMax)
            ?: run {
                val quota = read("sys/fs/cgroup/cpu/cpu.cfs_quota_us")?.trim()?.toLongOrNull() ?: return@run null
                val period = read("sys/fs/cgroup/cpu/cpu.cfs_period_us")?.trim()?.toLongOrNull() ?: return@run null
                if (quota <= 0 || period <= 0) null else quota.toDouble() / period
            }

    /** Total time the container's CPU limit held it back, in seconds (a counter). */
    fun cpuThrottledSeconds(): Double? =
        read("sys/fs/cgroup/cpu.stat")?.let { parseStat(it, "throttled_usec") }?.let { it / 1_000_000.0 }
            ?: read("sys/fs/cgroup/cpu/cpu.stat")?.let { parseStat(it, "throttled_time") }?.let { it / 1_000_000_000.0 }

    /** How many CPU periods the container was throttled in (a counter). */
    fun cpuThrottledPeriods(): Double? =
        (read("sys/fs/cgroup/cpu.stat") ?: read("sys/fs/cgroup/cpu/cpu.stat"))
            ?.let { parseStat(it, "nr_throttled") }?.toDouble()

    private fun read(relative: String): String? = runCatching {
        val path = root.resolve(relative)
        if (Files.isReadable(path)) Files.readString(path) else null
    }.getOrNull()

    companion object {
        /** No real container limit: cgroup v1 reports "unlimited" as a value near `Long.MAX_VALUE`. */
        private const val UNLIMITED = 1L shl 60

        internal fun parseVmRss(status: String): Long? =
            status.lineSequence().firstOrNull { it.startsWith("VmRSS:") }
                ?.removePrefix("VmRSS:")?.trim()?.substringBefore(' ')?.toLongOrNull()?.times(1024)

        internal fun parseLimit(value: String): Long? {
            val text = value.trim()
            if (text == "max") return null
            return text.toLongOrNull()?.takeIf { it in 1 until UNLIMITED }
        }

        internal fun parseCpuMax(value: String): Double? {
            val parts = value.trim().split(Regex("\\s+"))
            if (parts.size != 2 || parts[0] == "max") return null
            val quota = parts[0].toLongOrNull() ?: return null
            val period = parts[1].toLongOrNull() ?: return null
            return if (quota <= 0 || period <= 0) null else quota.toDouble() / period
        }

        internal fun parseStat(stat: String, key: String): Long? =
            stat.lineSequence().map { it.trim().split(' ') }
                .firstOrNull { it.size == 2 && it[0] == key }?.get(1)?.toLongOrNull()
    }
}
