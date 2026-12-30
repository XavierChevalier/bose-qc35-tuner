package io.github.xavierchevalier.qc35tuner.headphones

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HeadphonesTest {

    @Test
    fun `recognises the names Bose gives to a QC35`() {
        listOf("Bose QC35 II", "Bose QC 35", "LE-Bose QC35 II", "Bose QuietComfort 35", "Emma's qc35").forEach {
            assertThat(Headphones("", it).looksLikeQc35).isTrue()
        }
        listOf("Bose QC45", "Bose NC 700", "Pixel Buds", "").forEach {
            assertThat(Headphones("", it).looksLikeQc35).isFalse()
        }
    }

    @Test
    fun `keeps the address out of its text form`() {
        assertThat(Headphones("04:52:C7:00:00:01", "Bose QC35 II").toString()).doesNotContain("04:52")
    }
}
