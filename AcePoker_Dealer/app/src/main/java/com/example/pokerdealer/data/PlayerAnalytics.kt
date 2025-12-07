package com.example.pokerdealer.data

enum class PlayerStyle {
    AGGRESSIVE,
    SOLID,
    CALM_PASSIVE
}

data class LuckPoint(
    val handIndex: Int,
    val cumulativeNetChips: Int
)

data class PlayerStats(
    val playerName: String,
    val seatNumber: Int,
    val totalHands: Int,
    val sessionNetChips: Int,
    val stacksCount: Int,
    val wrongDecisionsCount: Int,
    val wrongDecisionsPercentage: Double,
    val playerStyle: PlayerStyle,
    val vpip: Double,
    val pfr: Double,
    val aggressionFactor: Double,
    val bestWinningStreakText: String,
    val worstDownswingText: String,
    val luckTimeline: List<LuckPoint>
)

/**
 * PlayerAnalyticsCalculator - calculates player statistics for the analytics panel.
 * 
 * IMPORTANT: Current implementation uses MOCK/ESTIMATED data because PokerServer 
 * does not track hand history or player actions. When real hand tracking is added 
 * to PokerServer, this class should be updated to use actual data.
 * 
 * TODO: To implement real analytics:
 * 1. Add HandHistory class to track each hand's actions per player
 * 2. Track voluntary pot contributions, raises, calls, folds in PokerServer
 * 3. Pass hand history to calculateStats() instead of just stack values
 * 4. Calculate real VPIP = (hands where player voluntarily bet/called/raised preflop) / totalHands
 * 5. Calculate real PFR = (hands where player raised preflop) / totalHands
 * 6. Calculate real AF = (bets + raises) / calls on postflop streets
 */
class PlayerAnalyticsCalculator {
    companion object {
        private const val VPIP_AGGRESSIVE = 30.0
        private const val VPIP_SOLID_MIN = 20.0
        private const val PFR_AGGRESSIVE = 20.0
        private const val PFR_SOLID_MIN = 10.0
        private const val AF_AGGRESSIVE = 2.0
        private const val AF_SOLID_MIN = 1.0
    }

    /**
     * Calculates player statistics. Currently uses MOCK data based on stack changes.
     * Real implementation would require hand history from PokerServer.
     */
    fun calculateStats(playerName: String, seat: Int, currentStack: Int, initialStack: Int, stacksCount: Int = 1): PlayerStats {
        // NOTE: These are ESTIMATED values based on stack changes, not real tracking
        val netChips = currentStack - initialStack
        val totalHands = (Math.abs(netChips) / 50).coerceIn(5, 50) // Estimate based on stack change
        
        val timeline = generateMockTimeline(totalHands, netChips)
        val (bestStreak, worstDownswing) = findStreaks(timeline)
        
        val vpip = 25.0 + (netChips / 100.0).coerceIn(-10.0, 10.0)
        val pfr = vpip * 0.6
        val af = if (netChips > 0) 1.8 else 0.8
        
        return PlayerStats(
            playerName = playerName,
            seatNumber = seat,
            totalHands = totalHands,
            sessionNetChips = netChips,
            stacksCount = stacksCount,
            wrongDecisionsCount = (totalHands * 0.15).toInt(),
            wrongDecisionsPercentage = 15.0,
            playerStyle = classifyStyle(vpip, pfr, af),
            vpip = vpip,
            pfr = pfr,
            aggressionFactor = af,
            bestWinningStreakText = bestStreak,
            worstDownswingText = worstDownswing,
            luckTimeline = timeline
        )
    }
    
    private fun classifyStyle(vpip: Double, pfr: Double, af: Double): PlayerStyle {
        return when {
            vpip >= VPIP_AGGRESSIVE && pfr >= PFR_AGGRESSIVE && af >= AF_AGGRESSIVE -> PlayerStyle.AGGRESSIVE
            vpip >= VPIP_SOLID_MIN && pfr >= PFR_SOLID_MIN && af >= AF_SOLID_MIN -> PlayerStyle.SOLID
            else -> PlayerStyle.CALM_PASSIVE
        }
    }
    
    private fun generateMockTimeline(hands: Int, finalNet: Int): List<LuckPoint> {
        val points = mutableListOf<LuckPoint>()
        var cumulative = 0
        val avgChange = finalNet.toDouble() / hands
        for (i in 1..hands) {
            cumulative += (avgChange + (Math.random() - 0.5) * 100).toInt()
            points.add(LuckPoint(i, cumulative))
        }
        if (points.isNotEmpty()) {
            points[points.lastIndex] = LuckPoint(hands, finalNet)
        }
        return points
    }
    
    private fun findStreaks(timeline: List<LuckPoint>): Pair<String, String> {
        if (timeline.isEmpty()) return Pair("No data", "No data")
        
        var bestGain = 0
        var bestLength = 0
        var worstLoss = 0
        var worstLength = 0
        
        for (i in timeline.indices) {
            for (j in i until timeline.size) {
                val gain = timeline[j].cumulativeNetChips - (if (i > 0) timeline[i-1].cumulativeNetChips else 0)
                val length = j - i + 1
                if (gain > bestGain) { bestGain = gain; bestLength = length }
                if (gain < worstLoss) { worstLoss = gain; worstLength = length }
            }
        }
        
        return Pair(
            "+$bestGain over $bestLength hands",
            "$worstLoss over $worstLength hands"
        )
    }
}
