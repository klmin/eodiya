package com.klmin.eodiya.nearby.adapter.`in`.web

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import tools.jackson.module.kotlin.jacksonObjectMapper

class NearbyResponsesTest {

    @Test
    fun leavesOutWhatIsNotAvailable() {
        val mapper = jacksonObjectMapper()

        assertThat(mapper.writeValueAsString(PlaceListResponse(null))).isEqualTo("{}")
        assertThat(mapper.writeValueAsString(PlaceListResponse(emptyList()))).isEqualTo("""{"places":[]}""")
        assertThat(mapper.readTree(mapper.writeValueAsString(NearbyResponse(37.5, 127.0, 1, null, null))).propertyNames()).containsExactlyInAnyOrder("latitude", "longitude", "peopleCount")
    }
}
