/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class HenshinWifiAirTest {
    private fun reading(ssid: String, frequency: Int, rssi: Int, type: Int = 2, standard: Int = 4) =
        HenshinWifiReading(ssid, setOf(type), frequency, rssi, standard)

    @Test
    fun airOf_twoAccessPoints_hasBothBandsAndTheStrongestSignal() {
        val air =
            HenshinWifiNearby.airOf(
                "home",
                setOf(2, 4),
                listOf(
                    reading("home", 5785, -60, standard = 6),
                    reading("home", 2412, -40),
                    reading("home", 2462, -70),
                    reading("other", 5955, -20),
                ),
            )

        assertThat(air)
            .isEqualTo(HenshinWifiAir(listOf(HenshinWifiBand.GHZ_2_4, HenshinWifiBand.GHZ_5), -40, 6))
    }

    @Test
    fun airOf_sameNameWithOtherSecurity_isAnotherNetwork() {
        val readings = listOf(reading("cafe", 2412, -50, type = 0), reading("cafe", 5955, -60))

        assertThat(HenshinWifiNearby.airOf("cafe", setOf(0), readings)?.bands)
            .containsExactly(HenshinWifiBand.GHZ_2_4)
        assertThat(HenshinWifiNearby.airOf("cafe", setOf(2), readings)?.bands)
            .containsExactly(HenshinWifiBand.GHZ_6)
        assertThat(HenshinWifiNearby.airOf("cafe", setOf(3), readings)).isNull()
    }

    @Test
    fun band_coversTheEdgesOfEachBand() {
        assertThat(HenshinWifiBand.of(2484)).isEqualTo(HenshinWifiBand.GHZ_2_4)
        assertThat(HenshinWifiBand.of(5885)).isEqualTo(HenshinWifiBand.GHZ_5)
        assertThat(HenshinWifiBand.of(5955)).isEqualTo(HenshinWifiBand.GHZ_6)
        assertThat(HenshinWifiBand.of(60480)).isNull()
    }

    @Test
    fun nearest_staysUntilAnotherOneIsClearlyAhead() {
        assertThat(HenshinWifiNearby.nearest(null, mapOf("a" to -50, "b" to -48))).isEqualTo("b")
        assertThat(HenshinWifiNearby.nearest("a", mapOf("a" to -50, "b" to -46))).isEqualTo("a")
        assertThat(HenshinWifiNearby.nearest("a", mapOf("a" to -50, "b" to -45))).isEqualTo("b")
        assertThat(HenshinWifiNearby.nearest("gone", mapOf("a" to -50))).isEqualTo("a")
    }

    @Test
    fun nearest_onlyFarNetworks_isNone() {
        assertThat(HenshinWifiNearby.nearest(null, mapOf("a" to -81))).isNull()
        assertThat(HenshinWifiNearby.nearest("a", mapOf("a" to -85))).isNull()
        assertThat(HenshinWifiNearby.nearest("a", emptyMap())).isNull()
    }
}
