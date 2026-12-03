package dev.slne.surf.monitoring.metrics

import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ContainerMetricsTest {
    @TempDir
    lateinit var root: Path

    private fun file(relative: String, content: String) {
        val path = root.resolve(relative)
        Files.createDirectories(path.parent)
        Files.writeString(path, content)
    }

    @Test
    fun `reads the resident set size in bytes`() {
        file("proc/self/status", "Name:\tjava\nVmPeak:\t 9000 kB\nVmRSS:\t  2048 kB\nThreads:\t40\n")
        assertEquals(2048L * 1024, ContainerMetrics(root).residentBytes())
    }

    @Test
    fun `reads cgroup v2 limits`() {
        file("sys/fs/cgroup/memory.max", "4294967296\n")
        file("sys/fs/cgroup/memory.current", "1073741824\n")
        file("sys/fs/cgroup/cpu.max", "250000 100000\n")
        file("sys/fs/cgroup/cpu.stat", "usage_usec 100\nnr_periods 50\nnr_throttled 7\nthrottled_usec 3500000\n")
        val metrics = ContainerMetrics(root)
        assertEquals(4_294_967_296L, metrics.memoryLimitBytes())
        assertEquals(1_073_741_824L, metrics.memoryUsageBytes())
        assertEquals(2.5, metrics.cpuLimitCores())
        assertEquals(3.5, metrics.cpuThrottledSeconds())
        assertEquals(7.0, metrics.cpuThrottledPeriods())
    }

    @Test
    fun `no limit is no value`() {
        file("sys/fs/cgroup/memory.max", "max\n")
        file("sys/fs/cgroup/cpu.max", "max 100000\n")
        val metrics = ContainerMetrics(root)
        assertNull(metrics.memoryLimitBytes())
        assertNull(metrics.cpuLimitCores())
    }

    @Test
    fun `reads cgroup v1 limits and treats the huge default as unlimited`() {
        file("sys/fs/cgroup/memory/memory.limit_in_bytes", "9223372036854771712\n")
        file("sys/fs/cgroup/cpu/cpu.cfs_quota_us", "200000\n")
        file("sys/fs/cgroup/cpu/cpu.cfs_period_us", "100000\n")
        file("sys/fs/cgroup/cpu/cpu.stat", "nr_periods 10\nnr_throttled 2\nthrottled_time 1500000000\n")
        val metrics = ContainerMetrics(root)
        assertNull(metrics.memoryLimitBytes())
        assertEquals(2.0, metrics.cpuLimitCores())
        assertEquals(1.5, metrics.cpuThrottledSeconds())
        assertEquals(2.0, metrics.cpuThrottledPeriods())
    }

    @Test
    fun `missing files give nothing`() {
        val metrics = ContainerMetrics(root)
        assertNull(metrics.residentBytes())
        assertNull(metrics.memoryLimitBytes())
        assertNull(metrics.cpuThrottledSeconds())
    }
}
