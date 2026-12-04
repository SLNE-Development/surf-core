package dev.slne.surf.core.launcher.server.updater.asset

import java.net.URI
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test

class PluginAssetSelectorTest {
    private fun assets(vararg names: String) = names.mapIndexed { index, name ->
        ReleaseAsset(index.toLong(), name, 1, URI("https://api.github.com/assets/$index"))
    }

    private fun selected(result: AssetSelectionResult) = (result as AssetSelectionResult.Selected).asset.name

    @Test
    fun `all jar wins over the plain jar and sources are ignored`() {
        val release = assets(
            "surf-core-paper-3.0.10.jar",
            "surf-core-paper-3.0.10-all.jar",
            "surf-core-paper-3.0.10-sources.jar",
            "surf-core-velocity-3.0.10-all.jar"
        )
        assertEquals("surf-core-paper-3.0.10-all.jar", selected(PluginAssetSelector.select(release, "surf-core-paper", "v3.0.10")))
        assertEquals("surf-core-velocity-3.0.10-all.jar", selected(PluginAssetSelector.select(release, "surf-core-velocity", "3.0.10")))
    }

    @Test
    fun `surf-api velocity server jar is found with its prefix`() {
        val release = assets("surf-api-velocity-server-3.52.2-all.jar", "surf-api-paper-server-3.52.2-all.jar")
        assertEquals(
            "surf-api-velocity-server-3.52.2-all.jar",
            selected(PluginAssetSelector.select(release, "surf-api-velocity-server", "v3.52.2"))
        )
        assertInstanceOf(
            AssetSelectionResult.Missing::class.java,
            PluginAssetSelector.select(release, "surf-api-velocity", "v3.52.2")
        )
    }

    @Test
    fun `explicit name from the manifest`() {
        val release = assets("custom.jar", "surf-core-paper-3.0.10-all.jar")
        assertEquals("custom.jar", selected(PluginAssetSelector.select(release, "surf-core-paper", "v3.0.10", "custom.jar")))
        assertInstanceOf(
            AssetSelectionResult.Missing::class.java,
            PluginAssetSelector.select(release, "surf-core-paper", "v3.0.10", "missing.jar")
        )
    }

    @Test
    fun `fallback with classifier and ambiguity`() {
        assertEquals(
            "surf-x-paper-1.0.0-shaded.jar",
            selected(PluginAssetSelector.select(assets("surf-x-paper-1.0.0-shaded.jar", "surf-x-paper-1.0.0-javadoc.jar"), "surf-x-paper", "1.0.0"))
        )
        assertInstanceOf(
            AssetSelectionResult.Ambiguous::class.java,
            PluginAssetSelector.select(assets("surf-x-paper-1.0.0-a.jar", "surf-x-paper-1.0.0-b.jar"), "surf-x-paper", "1.0.0")
        )
    }

    // Further cases (TST-04).
    private var nextId = 1L

    private fun asset(name: String) = ReleaseAsset(nextId++, name, 1L, URI.create("https://example.invalid/$name"))

    private fun selectedName(result: AssetSelectionResult) =
        (result as AssetSelectionResult.Selected).asset.name

    @Test
    fun `the shadow jar of the release is preferred`() {
        val assets = listOf(
            asset("surf-core-paper-3.0.9.jar"),
            asset("surf-core-paper-3.0.9-all.jar"),
            asset("surf-core-velocity-3.0.9-all.jar"),
        )

        assertEquals("surf-core-paper-3.0.9-all.jar", selectedName(PluginAssetSelector.select(assets, "surf-core-paper", "v3.0.9")))
    }

    @Test
    fun `the plain jar is taken when there is no shadow jar`() {
        val assets = listOf(asset("surf-core-paper-3.0.9.jar"))

        assertEquals("surf-core-paper-3.0.9.jar", selectedName(PluginAssetSelector.select(assets, "surf-core-paper", "3.0.9")))
    }

    @Test
    fun `sources, javadoc and api jars are never picked by the fallback`() {
        val assets = listOf(
            asset("surf-core-paper-3.0.9-sources.jar"),
            asset("surf-core-paper-3.0.9-javadoc.jar"),
            asset("surf-core-paper-3.0.9-api.jar"),
            asset("surf-core-paper-3.0.9-shaded.jar"),
        )

        assertEquals("surf-core-paper-3.0.9-shaded.jar", selectedName(PluginAssetSelector.select(assets, "surf-core-paper", "v3.0.9")))
    }

    @Test
    fun `no matching asset reports the expected names`() {
        val result = PluginAssetSelector.select(listOf(asset("other-3.0.9.jar")), "surf-core-paper", "v3.0.9")

        assertEquals(
            AssetSelectionResult.Missing(listOf("surf-core-paper-3.0.9-all.jar", "surf-core-paper-v3.0.9-all.jar", "surf-core-paper-3.0.9.jar", "surf-core-paper-v3.0.9.jar")),
            result
        )
    }

    @Test
    fun `two fallback candidates are ambiguous`() {
        val assets = listOf(asset("surf-core-paper-3.0.9-shaded.jar"), asset("surf-core-paper-3.0.9-fat.jar"))

        assertEquals(
            AssetSelectionResult.Ambiguous(listOf("surf-core-paper-3.0.9-fat.jar", "surf-core-paper-3.0.9-shaded.jar")),
            PluginAssetSelector.select(assets, "surf-core-paper", "3.0.9")
        )
    }
}
