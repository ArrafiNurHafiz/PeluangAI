package id.peluang

import org.junit.Assert.*
import org.junit.Test

class RouteTest {
    @Test fun pickupOrderImprovesDistanceWithoutMovingEndpoints() {
        val start = point("0, 0")!!
        val end = point("0, 3")!!
        val route = planRoute(start, listOf(point("0,2")!!, point("0,1")!!), end)
        assertEquals(listOf(1, 0), route.stops)
        assertEquals(333.6, route.km, 0.2)
        assertEquals(556.0, route.originalKm, 0.2)
    }

    @Test fun coordinateParsingAndCoincidentStops() {
        listOf("NaN,1", "-91,8", "0,181", "1,2,3", "", "0,").forEach { assertNull(point(it)) }
        val x = point("-7.81, 110.37")!!
        val route = planRoute(x, listOf(x, x), x)
        assertEquals(listOf(0, 1), route.stops)
        assertEquals(0.0, route.km, 0.0)
    }
}
