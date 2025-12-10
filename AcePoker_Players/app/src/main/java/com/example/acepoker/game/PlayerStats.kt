package com.example.acepoker.game

import android.util.Log

data class PlayerStatsData(
    var handsTotal: Int = 0,
    var vpipCount: Int = 0,
    var pfrCount: Int = 0,
    var callPreflopCount: Int = 0,
    var threebetCount: Int = 0,
    var threebetFaceCount: Int = 0,
    var threebetFoldCount: Int = 0,
    var cbetFlopCount: Int = 0,
    var cbetFlopFaceCount: Int = 0,
    var cbetFlopFoldCount: Int = 0,
    var cbetFlopOpportunityCount: Int = 0,
    var aggActionsPostflop: Int = 0,
    var passiveActionsPostflop: Int = 0,
    var wtsdCount: Int = 0,
    var wmsdCount: Int = 0,
    var runItOnceCount: Int = 0,
    var runItTwiceCount: Int = 0
) {
    val vpipPercent: Double get() = if (handsTotal > 0) 100.0 * vpipCount / handsTotal else 0.0
    val pfrPercent: Double get() = if (handsTotal > 0) 100.0 * pfrCount / handsTotal else 0.0
    val callPreflopPercent: Double get() = if (handsTotal > 0) 100.0 * callPreflopCount / handsTotal else 0.0
    val threebetPercent: Double get() = if (handsTotal > 0) 100.0 * threebetCount / handsTotal else 0.0
    val foldTo3betPercent: Double get() = 100.0 * threebetFoldCount / maxOf(1, threebetFaceCount)
    val cbetFlopPercent: Double get() = 100.0 * cbetFlopCount / maxOf(1, cbetFlopOpportunityCount)
    val foldToCbetFlopPercent: Double get() = 100.0 * cbetFlopFoldCount / maxOf(1, cbetFlopFaceCount)
    val aggFactor: Double get() = aggActionsPostflop.toDouble() / maxOf(1, passiveActionsPostflop)
    val wtsdPercent: Double get() = if (handsTotal > 0) 100.0 * wtsdCount / handsTotal else 0.0
    val wmsdPercent: Double get() = 100.0 * wmsdCount / maxOf(1, wtsdCount)
    val runItTwicePercent: Double get() = 100.0 * runItTwiceCount / maxOf(1, runItOnceCount + runItTwiceCount)
}

enum class Tightness { TIGHT, NORMAL, LOOSE }
enum class Aggression { PASSIVE, BALANCED, AGGRESSIVE }

data class PlayerProfile(
    val tightness: Tightness,
    val aggression: Aggression,
    val label: String,
    val description: String
)

object PlayerStatsClassifier {
    fun getTightness(vpipPercent: Double): Tightness = when {
        vpipPercent < 18 -> Tightness.TIGHT
        vpipPercent > 28 -> Tightness.LOOSE
        else -> Tightness.NORMAL
    }

    fun getAggression(aggFactor: Double, vpipPercent: Double, pfrPercent: Double): Aggression {
        val pfrToVpipRatio = if (vpipPercent > 0) pfrPercent / vpipPercent else 0.0
        return when {
            aggFactor < 1.2 && pfrToVpipRatio < 0.4 -> Aggression.PASSIVE
            aggFactor > 2.5 || pfrToVpipRatio >= 0.6 -> Aggression.AGGRESSIVE
            else -> Aggression.BALANCED
        }
    }

    fun getPlayerProfile(vpipPercent: Double, pfrPercent: Double, aggFactor: Double): PlayerProfile {
        val tightness = getTightness(vpipPercent)
        val aggression = getAggression(aggFactor, vpipPercent, pfrPercent)
        
        val (label, description) = when (tightness to aggression) {
            Tightness.TIGHT to Aggression.AGGRESSIVE -> "TAG" to "Tight-aggressive, disciplined player."
            Tightness.TIGHT to Aggression.PASSIVE -> "Nit" to "Very tight, plays mostly strong hands."
            Tightness.TIGHT to Aggression.BALANCED -> "Nit" to "Tight player, rarely enters pots."
            Tightness.LOOSE to Aggression.AGGRESSIVE -> "LAG" to "Loose-aggressive, puts a lot of pressure."
            Tightness.LOOSE to Aggression.PASSIVE -> "Calling Station" to "Loose-passive, calls too much."
            Tightness.LOOSE to Aggression.BALANCED -> "Fish" to "Loose player, plays too many hands."
            Tightness.NORMAL to Aggression.AGGRESSIVE -> "Semi-LAG" to "Plays normal range aggressively."
            Tightness.NORMAL to Aggression.PASSIVE -> "Semi-passive" to "Plays normal range but calls more."
            Tightness.NORMAL to Aggression.BALANCED -> "Regular" to "Standard solid player."
            else -> "Unknown" to "Not enough data"
        }
        
        return PlayerProfile(tightness, aggression, label, description)
    }
    
    fun getPlayerProfile(stats: PlayerStatsData): PlayerProfile {
        return getPlayerProfile(stats.vpipPercent, stats.pfrPercent, stats.aggFactor)
    }
}

class PlayerStatsTracker {
    private val TAG = "PlayerStatsTracker"
    private val players = mutableMapOf<String, PlayerStatsData>()
    
    private var currentHandId: Int = 0
    private var preflopRaiserSeat: Int = -1
    private var currentStage: String = "WAITING"
    private var playersInCurrentHand = mutableSetOf<String>()
    
    fun getOrCreatePlayer(playerId: String): PlayerStatsData {
        return players.getOrPut(playerId) { PlayerStatsData() }
    }
    
    fun recordNewHand(playersInHand: List<String>) {
        currentHandId++
        playersInCurrentHand.clear()
        playersInCurrentHand.addAll(playersInHand)
        preflopRaiserSeat = -1
        currentStage = "PREFLOP"
        
        for (playerId in playersInHand) {
            getOrCreatePlayer(playerId).handsTotal++
        }
        Log.d(TAG, "📊 New hand #$currentHandId recorded for ${playersInHand.size} players")
    }
    
    fun updatePreflop(
        playerId: String,
        voluntarilyPutInPot: Boolean = false,
        raisedPreflop: Boolean = false,
        calledPreflop: Boolean = false,
        made3bet: Boolean = false,
        faced3bet: Boolean = false,
        foldedTo3bet: Boolean = false
    ) {
        val stats = getOrCreatePlayer(playerId)
        
        if (voluntarilyPutInPot) stats.vpipCount++
        if (raisedPreflop) stats.pfrCount++
        if (calledPreflop) stats.callPreflopCount++
        if (made3bet) stats.threebetCount++
        if (faced3bet) stats.threebetFaceCount++
        if (foldedTo3bet) stats.threebetFoldCount++
        
        Log.d(TAG, "📊 Preflop stats updated for $playerId: VPIP=${stats.vpipPercent.toInt()}%, PFR=${stats.pfrPercent.toInt()}%")
    }
    
    fun updatePostflop(
        playerId: String,
        aggActions: Int = 0,
        passiveActions: Int = 0,
        madeCbetFlop: Boolean = false,
        hadCbetOpportunityFlop: Boolean = false,
        facedCbetFlop: Boolean = false,
        foldedToCbetFlop: Boolean = false,
        wentToShowdown: Boolean = false,
        wonAtShowdown: Boolean = false
    ) {
        val stats = getOrCreatePlayer(playerId)
        
        stats.aggActionsPostflop += aggActions
        stats.passiveActionsPostflop += passiveActions
        if (hadCbetOpportunityFlop) stats.cbetFlopOpportunityCount++
        if (madeCbetFlop) stats.cbetFlopCount++
        if (facedCbetFlop) stats.cbetFlopFaceCount++
        if (foldedToCbetFlop) stats.cbetFlopFoldCount++
        if (wentToShowdown) stats.wtsdCount++
        if (wonAtShowdown) stats.wmsdCount++
        
        Log.d(TAG, "📊 Postflop stats updated for $playerId: AF=${String.format("%.1f", stats.aggFactor)}, WTSD=${stats.wtsdPercent.toInt()}%")
    }
    
    fun recordRunItChoice(playerId: String, option: String) {
        val stats = getOrCreatePlayer(playerId)
        when (option.lowercase()) {
            "once" -> stats.runItOnceCount++
            "twice" -> stats.runItTwiceCount++
        }
    }
    
    fun recordAction(playerId: String, action: String, stage: String, amount: Int = 0) {
        val stats = getOrCreatePlayer(playerId)
        
        when (stage) {
            "PREFLOP" -> {
                when (action.uppercase()) {
                    "CALL" -> {
                        stats.vpipCount++
                        stats.callPreflopCount++
                    }
                    "RAISE", "BET" -> {
                        stats.vpipCount++
                        stats.pfrCount++
                    }
                    "3BET" -> {
                        stats.vpipCount++
                        stats.pfrCount++
                        stats.threebetCount++
                    }
                }
            }
            "FLOP", "TURN", "RIVER" -> {
                when (action.uppercase()) {
                    "BET", "RAISE" -> stats.aggActionsPostflop++
                    "CALL" -> stats.passiveActionsPostflop++
                }
            }
            "SHOWDOWN" -> {
                stats.wtsdCount++
            }
        }
        
        Log.d(TAG, "📊 Action recorded: $playerId $action on $stage")
    }
    
    fun recordShowdownResult(playerId: String, won: Boolean) {
        val stats = getOrCreatePlayer(playerId)
        stats.wtsdCount++
        if (won) stats.wmsdCount++
        Log.d(TAG, "📊 Showdown: $playerId ${if (won) "WON" else "LOST"}")
    }
    
    fun getPlayerStats(playerId: String): PlayerStatsData? = players[playerId]
    
    fun getPlayerProfile(playerId: String): PlayerProfile? {
        val stats = players[playerId] ?: return null
        return PlayerStatsClassifier.getPlayerProfile(stats)
    }
    
    fun getAllPlayers(): Map<String, PlayerStatsData> = players.toMap()
    
    fun getPlayerSummary(playerId: String): String {
        val stats = players[playerId] ?: return "No data"
        val profile = PlayerStatsClassifier.getPlayerProfile(stats)
        
        return buildString {
            append("${profile.label} (${stats.handsTotal} hands)\n")
            append("VPIP: ${stats.vpipPercent.toInt()}% | PFR: ${stats.pfrPercent.toInt()}%\n")
            append("AF: ${String.format("%.1f", stats.aggFactor)} | WTSD: ${stats.wtsdPercent.toInt()}%")
        }
    }
    
    fun clear() {
        players.clear()
        currentHandId = 0
    }
}
