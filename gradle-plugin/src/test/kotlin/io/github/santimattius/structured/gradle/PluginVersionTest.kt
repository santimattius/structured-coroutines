package io.github.santimattius.structured.gradle

import kotlin.test.Test
import kotlin.test.assertEquals

class PluginVersionTest {
    @Test
    fun `plugin and compiler versions come from their respective projects`() {
        assertEquals(System.getProperty("structuredCoroutines.version"), StructuredCoroutinesGradlePlugin.VERSION)
        assertEquals(
            System.getProperty("structuredCoroutines.compilerVersion"),
            StructuredCoroutinesGradlePlugin().getPluginArtifact().version,
        )
    }
}
