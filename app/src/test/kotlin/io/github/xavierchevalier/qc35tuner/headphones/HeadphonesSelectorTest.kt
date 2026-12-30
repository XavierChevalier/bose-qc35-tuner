package io.github.xavierchevalier.qc35tuner.headphones

import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.FakeDirectory
import io.github.xavierchevalier.qc35tuner.FakeMemory
import io.github.xavierchevalier.qc35tuner.QC35
import io.github.xavierchevalier.qc35tuner.SPEAKER
import kotlinx.coroutines.test.runTest
import org.junit.Test

class HeadphonesSelectorTest {

    private val directory = FakeDirectory(listOf(QC35, SPEAKER))
    private val memory = FakeMemory()
    private val selector = HeadphonesSelector(directory, memory)

    @Test
    fun `picks the only QC35 without asking`() = runTest {
        assertThat(selector.current()).isEqualTo(QC35)
    }

    @Test
    fun `prefers what the user chose`() = runTest {
        memory.choose(SPEAKER.address)

        assertThat(selector.current()).isEqualTo(SPEAKER)
    }

    @Test
    fun `falls back when the chosen headphones are no longer paired`() = runTest {
        memory.choose("00:00:00:00:00:00")

        assertThat(selector.current()).isEqualTo(QC35)
    }

    @Test
    fun `does not guess between two QC35 or among unknown devices`() = runTest {
        directory.devices = listOf(QC35, QC35.copy(address = "04:52:C7:00:00:03"))
        assertThat(selector.current()).isNull()

        directory.devices = listOf(SPEAKER)
        assertThat(selector.current()).isNull()
    }
}
