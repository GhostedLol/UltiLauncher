package io.github.ghostedlol.ultilauncher.ui.shade

import io.github.ghostedlol.ultilauncher.ui.shade.ShadeStage.Closed
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeStage.Full
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeStage.Semi
import org.junit.Assert.assertEquals
import org.junit.Test

/** Where a pull on the shade ends up: closed, half way (notifications) or full. */
class ShadeSettleTest {
    private fun target(progress: Float, start: Float, velocity: Float, from: ShadeStage, semi: Boolean = true) =
        ShadeState.settleTarget(progress, start, velocity, from, semi)

    @Test fun shortPullFromClosedRestsHalfWay() = assertEquals(Semi, target(0.2f, 0f, 400f, Closed))

    @Test fun longPullFromClosedOpensFully() = assertEquals(Full, target(0.7f, 0f, 400f, Closed))

    @Test fun hardFlingOpensFully() = assertEquals(Full, target(0.3f, 0f, 3000f, Closed))

    @Test fun tinyPullStaysClosed() = assertEquals(Closed, target(0.02f, 0f, 0f, Closed))

    @Test fun pullWithoutNotificationsOpensFully() = assertEquals(Full, target(0.2f, 0f, 400f, Closed, semi = false))

    @Test fun pullDownFromHalfWayOpensFully() = assertEquals(Full, target(0.65f, 0.5f, 300f, Semi))

    @Test fun shortSwipeUpClosesFromHalfWay() = assertEquals(Closed, target(0.44f, 0.5f, -100f, Semi))

    @Test fun shortSwipeUpClosesFromFull() = assertEquals(Closed, target(0.9f, 1f, -100f, Full))

    @Test fun smallWobbleReturnsToStage() = assertEquals(Semi, target(0.49f, 0.5f, -50f, Semi))

    @Test fun upwardFlingCloses() = assertEquals(Closed, target(0.5f, 0.5f, -800f, Semi))
}
