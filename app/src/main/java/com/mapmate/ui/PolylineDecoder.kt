package com.mapmate.ui

// standard google encoded polyline algorithm (precision 1e5)
// returns list of (lat, lng) pairs
object PolylineDecoder {
    fun decode(encoded: String): List<Pair<Double, Double>> {
        val result = mutableListOf<Pair<Double, Double>>()
        var index = 0
        var lat = 0
        var lng = 0

        while (index < encoded.length) {
            // decode one varint chunk -> lat delta
            var shift = 0
            var b: Int
            var result1 = 0
            do {
                b = encoded[index++].code - 63
                result1 = result1 or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            // undo the zigzag encoding: odd means negative
            val dLat = if (result1 and 1 != 0) (result1 shr 1).inv() else result1 shr 1
            lat += dLat

            // decode one varint chunk -> lng delta
            shift = 0
            result1 = 0
            do {
                b = encoded[index++].code - 63
                result1 = result1 or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dLng = if (result1 and 1 != 0) (result1 shr 1).inv() else result1 shr 1
            lng += dLng

            result.add(Pair(lat / 1e5, lng / 1e5))
        }

        return result
    }
}
