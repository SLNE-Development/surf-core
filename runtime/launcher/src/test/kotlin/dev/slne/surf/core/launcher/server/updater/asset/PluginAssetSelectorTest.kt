package dev.slne.surf.core.launcher.server.updater.asset

import java.net.URI
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PluginAssetSelectorTest {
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
