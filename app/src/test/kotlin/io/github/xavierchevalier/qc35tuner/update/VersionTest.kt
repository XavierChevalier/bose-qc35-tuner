package io.github.xavierchevalier.qc35tuner.update

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class VersionTest {
    @Test
    fun `reads tags and plain versions`() {
        assertThat(Version.parse("v1.20.3")).isEqualTo(Version(1, 20, 3))
        assertThat(Version.parse("1.20.3").toString()).isEqualTo("1.20.3")
    }

    @Test
    fun `ignores what is not a final version`() {
        listOf("", "1.2", "v1.2.3-beta", "1.2.3.4", "1.2.99999999999").forEach { text ->
            assertThat(Version.parse(text)).isNull()
        }
    }

    @Test
    fun `compares numbers, not letters`() {
        assertThat(listOf("1.10.0", "2.0.0", "1.9.9", "1.9.10").mapNotNull(Version::parse).sorted().map { "$it" })
            .containsExactly("1.9.9", "1.9.10", "1.10.0", "2.0.0").inOrder()
    }
}
