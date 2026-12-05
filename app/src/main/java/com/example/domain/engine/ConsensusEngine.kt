package com.example.domain.engine

import com.example.domain.model.ConsensusResult
import com.example.domain.model.ConsensusVote
import com.example.domain.model.LiveSessionState
import com.example.domain.model.SignalDirection
import com.example.domain.model.SignalStatus
import com.example.domain.model.SignalTier
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * V10 - one consistent answer from three independent engines:
 *   1) V8.1 ten-layer Next Candle engine
 *   2) AC Trader rule engine (checked first, before anything is shown)
 *   3) ML ensemble from the last ANALYZE (only if it is fresh)
 *
 * Rule: if any 2 of the available engines agree on the same side -> that side is the call
 * (confirmed). One engine alone, or a tie, is never shown as a trade (WAIT).
 * UP%/DOWN% and Cont / Rev Risk are all derived from the SAME final side, so they can never
 * contradict each other.
 */
object ConsensusEngine {

    /** Engine up% (neutral removed) at/above this = UP vote, at/below (100 - this) = DOWN vote. */
    private const val VOTE_EDGE = 53
    private const val ANALYSIS_FRESH_MS = 3 * 60 * 1000L

    private fun voteFromUpPct(source: String, up: Int): ConsensusVote {
        val dir = when {
            up >= VOTE_EDGE -> SignalDirection.UP
            up <= 100 - VOTE_EDGE -> SignalDirection.DOWN
            else -> SignalDirection.WAIT
        }
        return ConsensusVote(source, dir, up)
    }

    private fun normUp(up: Int?, down: Int?): Int? {
        val u = up ?: return null
        val d = down ?: return null
        if (u + d <= 0) return null
        return (100.0 * u / (u + d)).roundToInt().coerceIn(0, 100)
    }

    fun fromSession(s: LiveSessionState, nowMs: Long = System.currentTimeMillis()): ConsensusResult? {
        val next = s.nextCandleState
        val analysis = s.latestAnalysis
        val ac = s.acSignal

        val dataBad = s.signalStatus == SignalStatus.DATA_INVALID ||
            s.signalStatus == SignalStatus.INSUFFICIENT_DATA ||
            (analysis?.signalTier == SignalTier.DATA_ERROR && next == null)
        if (dataBad) return null

        val votes = ArrayList<ConsensusVote>(3)

        // 1) V8.1 Next Candle engine
        if (next != null) {
            normUp(next.upProbability, next.downProbability)?.let { votes.add(voteFromUpPct("V8.1", it)) }
        }

        // 2) AC Trader (WAIT == AVOID)
        if (ac != null) {
            votes.add(ConsensusVote("AC", ac.direction, ac.upPct.coerceIn(0, 100)))
        }

        // 3) ML ensemble from the latest ANALYZE (ignore if old or invalid)
        if (analysis != null && analysis.signalTier != SignalTier.DATA_ERROR &&
            nowMs - analysis.timestampMs <= ANALYSIS_FRESH_MS
        ) {
            val p = analysis.nextCandleProbability
            normUp(p.upProbability, p.downProbability)?.let { votes.add(voteFromUpPct("ML", it)) }
        }

        if (votes.isEmpty()) return null

        val upVotes = votes.count { it.direction == SignalDirection.UP }
        val downVotes = votes.count { it.direction == SignalDirection.DOWN }
        val total = votes.size
        val avgUp = votes.map { it.upPct }.average().roundToInt().coerceIn(0, 100)

        var direction = SignalDirection.WAIT
        var agree = max(upVotes, downVotes)
        var note: String

        val guardBlocked = next?.lossPreventionTriggered == true
        when {
            upVotes >= 2 && upVotes > downVotes -> {
                direction = SignalDirection.UP
                note = "$upVotes/$total UP"
            }
            downVotes >= 2 && downVotes > upVotes -> {
                direction = SignalDirection.DOWN
                note = "$downVotes/$total DOWN"
            }
            upVotes > 0 && downVotes > 0 -> {
                note = "Engines disagree ($upVotes UP / $downVotes DOWN) - WAIT"
            }
            agree == 1 -> {
                note = "Only 1/$total engine has a side - WAIT"
            }
            else -> {
                note = "No clear edge - WAIT"
            }
        }

        var confirmed = direction != SignalDirection.WAIT
        if (confirmed && guardBlocked) {
            confirmed = false
            direction = SignalDirection.WAIT
            note = next?.lossPreventionReason ?: "Loss prevention active - WAIT"
        }

        // One set of numbers, always consistent with the final side
        val up = when (direction) {
            SignalDirection.UP -> max(avgUp, 55)
            SignalDirection.DOWN -> min(avgUp, 45)
            SignalDirection.WAIT -> avgUp
        }.coerceIn(5, 95)
        val down = 100 - up
        val cont = if (direction == SignalDirection.DOWN) down else if (direction == SignalDirection.UP) up else max(up, down)
        val rev = 100 - cont

        return ConsensusResult(
            direction = direction,
            confirmed = confirmed,
            upPct = up,
            downPct = down,
            contPct = cont,
            revPct = rev,
            agree = if (confirmed) max(upVotes, downVotes) else agree,
            total = total,
            votes = votes,
            note = note
        )
    }
}
