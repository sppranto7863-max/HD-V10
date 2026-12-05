package com.example

import com.example.domain.engine.ConsensusEngine
import com.example.domain.model.AcTraderResult
import com.example.domain.model.LiveSessionState
import com.example.domain.model.NextCandleAnalysisState
import com.example.domain.model.SignalDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsensusEngineTest {

    private fun ac(dir: SignalDirection, up: Int) =
        AcTraderResult(dir, 70, "1m", "MEDIUM", emptyList(), up, 100 - up)

    private fun next(up: Int, down: Int, guard: Boolean = false) =
        NextCandleAnalysisState(
            upProbability = up,
            downProbability = down,
            neutralProbability = 100 - up - down,
            lossPreventionTriggered = guard
        )

    @Test
    fun twoEnginesUp_isUpAndConfirmed() {
        val s = LiveSessionState(nextCandleState = next(62, 30), acSignal = ac(SignalDirection.UP, 64))
        val c = ConsensusEngine.fromSession(s)!!
        assertEquals(SignalDirection.UP, c.direction)
        assertTrue(c.confirmed)
        assertTrue(c.upPct > c.downPct)
        assertEquals(100, c.upPct + c.downPct)
        assertEquals(c.upPct, c.contPct) // Cont follows the same side
    }

    @Test
    fun disagreement_isWait() {
        val s = LiveSessionState(nextCandleState = next(70, 20), acSignal = ac(SignalDirection.DOWN, 30))
        val c = ConsensusEngine.fromSession(s)!!
        assertEquals(SignalDirection.WAIT, c.direction)
        assertFalse(c.confirmed)
    }

    @Test
    fun lossGuard_blocksConfirmedCall() {
        val s = LiveSessionState(nextCandleState = next(70, 20, guard = true), acSignal = ac(SignalDirection.UP, 70))
        val c = ConsensusEngine.fromSession(s)!!
        assertEquals(SignalDirection.WAIT, c.direction)
        assertFalse(c.confirmed)
    }

    @Test
    fun twoEnginesDown_isDown() {
        val s = LiveSessionState(nextCandleState = next(25, 65), acSignal = ac(SignalDirection.DOWN, 30))
        val c = ConsensusEngine.fromSession(s)!!
        assertEquals(SignalDirection.DOWN, c.direction)
        assertEquals(c.downPct, c.contPct)
    }
}
