package com.mapmate

import com.mapmate.ui.PolylineDecoder
import org.junit.Assert.assertEquals
import org.junit.Test

// verifies the standard google encoded polyline sample from the spec
class PolylineDecoderTest {

    // known sample: "_p~iF~ps|U_ulLnnqC_mqNvxq`@" decodes to these 3 points
    private val encoded = "_p~iF~ps|U_ulLnnqC_mqNvxq`@"
    private val expected = listOf(
        Pair(38.5, -120.2),
        Pair(40.7, -120.95),
        Pair(43.252, -126.453),
    )

    @Test
    fun decodesKnownSample() {
        val points = PolylineDecoder.decode(encoded)
        assertEquals("point count", expected.size, points.size)
        expected.forEachIndexed { i, (eLat, eLng) ->
            assertEquals("lat[$i]", eLat, points[i].first, 1e-3)
            assertEquals("lng[$i]", eLng, points[i].second, 1e-3)
        }
    }
}
