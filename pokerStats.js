/**
 * Poker Statistics Library
 * Tracks player statistics for Texas Hold'em poker
 * @module pokerStats
 */

/**
 * PlayerStats class to store raw counters for a single player
 */
class PlayerStats {
  constructor() {
    this.hands_total = 0;
    this.vpip_count = 0;
    this.pfr_count = 0;
    this.call_preflop_count = 0;
    this.threebet_count = 0;
    this.threebet_face_count = 0;
    this.threebet_fold_count = 0;
    this.cbet_flop_count = 0;
    this.cbet_flop_face_count = 0;
    this.cbet_flop_fold_count = 0;
    this.cbet_flop_opportunity_count = 0;
    this.agg_actions_postflop = 0;
    this.passive_actions_postflop = 0;
    this.wtsd_count = 0;
    this.wmsd_count = 0;
    this.run_it_once_count = 0;
    this.run_it_twice_count = 0;
  }

  /**
   * Get derived statistics from raw counters
   * @returns {Object} Object containing all derived percentages
   */
  getDerivedStats() {
    return {
      vpipPercent: 100 * this.vpip_count / Math.max(1, this.hands_total),
      pfrPercent: 100 * this.pfr_count / Math.max(1, this.hands_total),
      callPreflopPercent: 100 * this.call_preflop_count / Math.max(1, this.hands_total),
      threebetPercent: 100 * this.threebet_count / Math.max(1, this.hands_total),
      foldTo3betPercent: 100 * this.threebet_fold_count / Math.max(1, this.threebet_face_count),
      cbetFlopPercent: 100 * this.cbet_flop_count / Math.max(1, this.cbet_flop_opportunity_count),
      foldToCbetFlopPercent: 100 * this.cbet_flop_fold_count / Math.max(1, this.cbet_flop_face_count),
      aggFactor: this.agg_actions_postflop / Math.max(1, this.passive_actions_postflop),
      wtsdPercent: 100 * this.wtsd_count / Math.max(1, this.hands_total),
      wmsdPercent: 100 * this.wmsd_count / Math.max(1, this.wtsd_count),
      runItTwicePercent: 100 * this.run_it_twice_count / Math.max(1, this.run_it_once_count + this.run_it_twice_count)
    };
  }

  /**
   * Get raw counters as an object
   * @returns {Object} Object containing all raw counters
   */
  getRawStats() {
    return {
      hands_total: this.hands_total,
      vpip_count: this.vpip_count,
      pfr_count: this.pfr_count,
      call_preflop_count: this.call_preflop_count,
      threebet_count: this.threebet_count,
      threebet_face_count: this.threebet_face_count,
      threebet_fold_count: this.threebet_fold_count,
      cbet_flop_count: this.cbet_flop_count,
      cbet_flop_face_count: this.cbet_flop_face_count,
      cbet_flop_fold_count: this.cbet_flop_fold_count,
      cbet_flop_opportunity_count: this.cbet_flop_opportunity_count,
      agg_actions_postflop: this.agg_actions_postflop,
      passive_actions_postflop: this.passive_actions_postflop,
      wtsd_count: this.wtsd_count,
      wmsd_count: this.wmsd_count,
      run_it_once_count: this.run_it_once_count,
      run_it_twice_count: this.run_it_twice_count
    };
  }
}

/**
 * Determine player tightness based on VPIP percentage
 * @param {number} vpipPercent - VPIP percentage (0-100)
 * @returns {'tight' | 'normal' | 'loose'} Tightness classification
 */
export function getTightness(vpipPercent) {
  if (vpipPercent < 18) return 'tight';
  if (vpipPercent > 28) return 'loose';
  return 'normal';
}

/**
 * Determine player aggression based on aggression factor and PFR/VPIP ratio
 * @param {number} aggFactor - Aggression factor
 * @param {number} vpipPercent - VPIP percentage
 * @param {number} pfrPercent - PFR percentage
 * @returns {'passive' | 'balanced' | 'aggressive'} Aggression classification
 */
export function getAggression(aggFactor, vpipPercent, pfrPercent) {
  const pfrToVpipRatio = vpipPercent > 0 ? pfrPercent / vpipPercent : 0;
  
  if (aggFactor < 1.2 && pfrToVpipRatio < 0.4) return 'passive';
  if (aggFactor > 2.5 || pfrToVpipRatio >= 0.6) return 'aggressive';
  return 'balanced';
}

/**
 * Get complete player profile including tightness, aggression, label, and description
 * @param {number} vpipPercent - VPIP percentage
 * @param {number} pfrPercent - PFR percentage
 * @param {number} aggFactor - Aggression factor
 * @returns {{ tightness: string, aggression: string, label: string, description: string }} Player profile
 */
export function getPlayerProfile(vpipPercent, pfrPercent, aggFactor) {
  const tightness = getTightness(vpipPercent);
  const aggression = getAggression(aggFactor, vpipPercent, pfrPercent);
  
  const profiles = {
    'tight_aggressive': { label: 'TAG', description: 'Tight-aggressive, disciplined player.' },
    'tight_passive': { label: 'Nit', description: 'Very tight, plays mostly strong hands.' },
    'tight_balanced': { label: 'Nit', description: 'Very tight, plays mostly strong hands.' },
    'loose_aggressive': { label: 'LAG', description: 'Loose-aggressive, puts a lot of pressure.' },
    'loose_passive': { label: 'Calling Station', description: 'Loose-passive, calls too much, rarely raises.' },
    'loose_balanced': { label: 'Calling Station', description: 'Loose-passive, calls too much, rarely raises.' },
    'normal_aggressive': { label: 'Semi-LAG', description: 'Plays a normal range but aggressively.' },
    'normal_passive': { label: 'Semi-passive', description: 'Plays a normal range but more often calls than attacks.' },
    'normal_balanced': { label: 'Semi-passive', description: 'Plays a normal range but more often calls than attacks.' }
  };
  
  const key = `${tightness}_${aggression}`;
  const profile = profiles[key] || { label: 'Unknown', description: 'Unknown player type.' };
  
  return {
    tightness,
    aggression,
    label: profile.label,
    description: profile.description
  };
}

const RANKS = '23456789TJQKA';
const SUITS = 'cdhs';

/**
 * Parse a card string into rank and suit indices
 * @param {string} card - Card string like "Ah", "Kd", "Ts", "9c"
 * @returns {{ rank: number, suit: number }} Rank (0-12) and suit (0-3) indices
 */
function parseCard(card) {
  const rank = RANKS.indexOf(card[0]);
  const suit = SUITS.indexOf(card[1]);
  return { rank, suit };
}

/**
 * Build a full 52-card deck
 * @returns {string[]} Array of 52 card strings
 */
function buildDeck() {
  const deck = [];
  for (const rank of RANKS) {
    for (const suit of SUITS) {
      deck.push(rank + suit);
    }
  }
  return deck;
}

/**
 * Evaluate a 7-card hand and return a numeric strength value
 * Higher value means stronger hand
 * @param {string[]} cards - Array of 7 card strings
 * @returns {number} Numeric hand strength
 */
export function evaluateHand(cards) {
  const parsed = cards.map(parseCard);
  const ranks = parsed.map(c => c.rank).sort((a, b) => b - a);
  const suits = parsed.map(c => c.suit);
  
  const rankCounts = new Array(13).fill(0);
  const suitCounts = new Array(4).fill(0);
  
  for (const { rank, suit } of parsed) {
    rankCounts[rank]++;
    suitCounts[suit]++;
  }
  
  const flushSuit = suitCounts.findIndex(c => c >= 5);
  const hasFlush = flushSuit !== -1;
  
  let flushRanks = [];
  if (hasFlush) {
    flushRanks = parsed
      .filter(c => c.suit === flushSuit)
      .map(c => c.rank)
      .sort((a, b) => b - a);
  }
  
  function findStraight(rankList) {
    const uniqueRanks = [...new Set(rankList)].sort((a, b) => b - a);
    
    if (uniqueRanks.includes(12)) {
      uniqueRanks.push(-1);
    }
    
    for (let i = 0; i <= uniqueRanks.length - 5; i++) {
      let consecutive = true;
      for (let j = 0; j < 4; j++) {
        if (uniqueRanks[i + j] - uniqueRanks[i + j + 1] !== 1) {
          consecutive = false;
          break;
        }
      }
      if (consecutive) {
        return uniqueRanks[i];
      }
    }
    return -1;
  }
  
  const straightFlushHigh = hasFlush ? findStraight(flushRanks) : -1;
  if (straightFlushHigh !== -1) {
    return 8 * 10000000 + straightFlushHigh;
  }
  
  const quads = rankCounts.findIndex(c => c === 4);
  if (quads !== -1) {
    const kicker = ranks.find(r => r !== quads);
    return 7 * 10000000 + quads * 100 + kicker;
  }
  
  const trips = [];
  const pairs = [];
  for (let r = 12; r >= 0; r--) {
    if (rankCounts[r] === 3) trips.push(r);
    if (rankCounts[r] === 2) pairs.push(r);
  }
  
  if (trips.length >= 1 && (trips.length >= 2 || pairs.length >= 1)) {
    const tripRank = trips[0];
    let pairRank = trips.length >= 2 ? trips[1] : pairs[0];
    return 6 * 10000000 + tripRank * 100 + pairRank;
  }
  
  if (hasFlush) {
    let value = 5 * 10000000;
    for (let i = 0; i < 5; i++) {
      value += flushRanks[i] * Math.pow(15, 4 - i);
    }
    return value;
  }
  
  const straightHigh = findStraight(ranks);
  if (straightHigh !== -1) {
    return 4 * 10000000 + straightHigh;
  }
  
  if (trips.length >= 1) {
    const tripRank = trips[0];
    const kickers = ranks.filter(r => r !== tripRank).slice(0, 2);
    return 3 * 10000000 + tripRank * 10000 + kickers[0] * 100 + kickers[1];
  }
  
  if (pairs.length >= 2) {
    const highPair = pairs[0];
    const lowPair = pairs[1];
    const kicker = ranks.find(r => r !== highPair && r !== lowPair);
    return 2 * 10000000 + highPair * 10000 + lowPair * 100 + kicker;
  }
  
  if (pairs.length === 1) {
    const pairRank = pairs[0];
    const kickers = ranks.filter(r => r !== pairRank).slice(0, 3);
    return 1 * 10000000 + pairRank * 100000 + kickers[0] * 1000 + kickers[1] * 15 + kickers[2];
  }
  
  let value = 0;
  const uniqueRanks = [...new Set(ranks)].slice(0, 5);
  for (let i = 0; i < 5; i++) {
    value += uniqueRanks[i] * Math.pow(15, 4 - i);
  }
  return value;
}

/**
 * Compute all-in outs for each player
 * @param {string[]} board - Current board cards (3 for flop, 4 for turn, 5 for river)
 * @param {Array<{ playerId: string, cards: string[] }>} players - Each player has 2 hole cards
 * @returns {Array<{ playerId: string, outsToWin: string[], outsToTie: string[] }>} Outs for each player
 */
export function computeAllInOuts(board, players) {
  const deck = buildDeck();
  const usedCards = new Set([...board, ...players.flatMap(p => p.cards)]);
  const remainingCards = deck.filter(c => !usedCards.has(c));
  
  const results = players.map(p => ({
    playerId: p.playerId,
    outsToWin: new Set(),
    outsToTie: new Set()
  }));
  
  if (board.length === 5) {
    return results.map(r => ({
      playerId: r.playerId,
      outsToWin: [],
      outsToTie: []
    }));
  }
  
  const cardsNeeded = 5 - board.length;
  
  function evaluateScenario(futureCards) {
    const finalBoard = [...board, ...futureCards];
    const strengths = players.map(p => ({
      playerId: p.playerId,
      strength: evaluateHand([...p.cards, ...finalBoard])
    }));
    
    const maxStrength = Math.max(...strengths.map(s => s.strength));
    const winners = strengths.filter(s => s.strength === maxStrength);
    
    return { strengths, maxStrength, winners };
  }
  
  if (cardsNeeded === 1) {
    for (const card of remainingCards) {
      const { winners } = evaluateScenario([card]);
      
      if (winners.length === 1) {
        const winnerResult = results.find(r => r.playerId === winners[0].playerId);
        if (winnerResult) winnerResult.outsToWin.add(card);
      } else {
        for (const winner of winners) {
          const result = results.find(r => r.playerId === winner.playerId);
          if (result) result.outsToTie.add(card);
        }
      }
    }
  } else if (cardsNeeded === 2) {
    for (let i = 0; i < remainingCards.length; i++) {
      for (let j = i + 1; j < remainingCards.length; j++) {
        const card1 = remainingCards[i];
        const card2 = remainingCards[j];
        const combo = `${card1}+${card2}`;
        
        const { winners } = evaluateScenario([card1, card2]);
        
        if (winners.length === 1) {
          const winnerResult = results.find(r => r.playerId === winners[0].playerId);
          if (winnerResult) winnerResult.outsToWin.add(combo);
        } else {
          for (const winner of winners) {
            const result = results.find(r => r.playerId === winner.playerId);
            if (result) result.outsToTie.add(combo);
          }
        }
      }
    }
  }
  
  return results.map(r => ({
    playerId: r.playerId,
    outsToWin: [...r.outsToWin],
    outsToTie: [...r.outsToTie]
  }));
}

/**
 * PokerStatsTracker class to manage stats for multiple players
 */
export class PokerStatsTracker {
  constructor() {
    this.players = new Map();
  }
  
  /**
   * Get or create a PlayerStats object for a player
   * @param {string} playerId - Player identifier
   * @returns {PlayerStats} PlayerStats object for the player
   */
  getOrCreatePlayer(playerId) {
    if (!this.players.has(playerId)) {
      this.players.set(playerId, new PlayerStats());
    }
    return this.players.get(playerId);
  }
  
  /**
   * Record a new hand for multiple players
   * @param {string[]} playersInHand - Array of player IDs in the hand
   */
  recordNewHand(playersInHand) {
    for (const playerId of playersInHand) {
      const stats = this.getOrCreatePlayer(playerId);
      stats.hands_total++;
    }
  }
  
  /**
   * Update preflop statistics for a player
   * @param {string} playerId - Player identifier
   * @param {Object} data - Preflop action data
   * @param {boolean} [data.voluntarilyPutInPot] - Did the player voluntarily put money in
   * @param {boolean} [data.raisedPreflop] - Did the player raise preflop
   * @param {boolean} [data.calledPreflop] - Did the player call preflop
   * @param {boolean} [data.made3bet] - Did the player 3-bet
   * @param {boolean} [data.faced3bet] - Did the player face a 3-bet
   * @param {boolean} [data.foldedTo3bet] - Did the player fold to a 3-bet
   */
  updatePreflop(playerId, data) {
    const stats = this.getOrCreatePlayer(playerId);
    
    if (data.voluntarilyPutInPot) stats.vpip_count++;
    if (data.raisedPreflop) stats.pfr_count++;
    if (data.calledPreflop) stats.call_preflop_count++;
    if (data.made3bet) stats.threebet_count++;
    if (data.faced3bet) stats.threebet_face_count++;
    if (data.foldedTo3bet) stats.threebet_fold_count++;
  }
  
  /**
   * Update postflop statistics for a player
   * @param {string} playerId - Player identifier
   * @param {Object} data - Postflop action data
   * @param {number} [data.aggActions] - Number of aggressive actions (bet/raise)
   * @param {number} [data.passiveActions] - Number of passive actions (call)
   * @param {boolean} [data.madeCbetFlop] - Did the player make a c-bet on the flop
   * @param {boolean} [data.hadCbetOpportunityFlop] - Did the player have an opportunity to c-bet
   * @param {boolean} [data.facedCbetFlop] - Did the player face a c-bet on the flop
   * @param {boolean} [data.foldedToCbetFlop] - Did the player fold to a c-bet
   * @param {boolean} [data.wentToShowdown] - Did the player go to showdown
   * @param {boolean} [data.wonAtShowdown] - Did the player win at showdown
   */
  updatePostflop(playerId, data) {
    const stats = this.getOrCreatePlayer(playerId);
    
    if (data.aggActions) stats.agg_actions_postflop += data.aggActions;
    if (data.passiveActions) stats.passive_actions_postflop += data.passiveActions;
    if (data.hadCbetOpportunityFlop) stats.cbet_flop_opportunity_count++;
    if (data.madeCbetFlop) stats.cbet_flop_count++;
    if (data.facedCbetFlop) stats.cbet_flop_face_count++;
    if (data.foldedToCbetFlop) stats.cbet_flop_fold_count++;
    if (data.wentToShowdown) stats.wtsd_count++;
    if (data.wonAtShowdown) stats.wmsd_count++;
  }
  
  /**
   * Record a run it once/twice choice for a player
   * @param {string} playerId - Player identifier
   * @param {'once' | 'twice'} option - The choice made
   */
  recordRunItChoice(playerId, option) {
    const stats = this.getOrCreatePlayer(playerId);
    
    if (option === 'once') {
      stats.run_it_once_count++;
    } else if (option === 'twice') {
      stats.run_it_twice_count++;
    }
  }
  
  /**
   * Get complete statistics for a player
   * @param {string} playerId - Player identifier
   * @returns {{ raw: Object, derived: Object, profile: Object } | null} Player statistics or null if not found
   */
  getPlayerStats(playerId) {
    const stats = this.players.get(playerId);
    if (!stats) return null;
    
    const raw = stats.getRawStats();
    const derived = stats.getDerivedStats();
    const profile = getPlayerProfile(derived.vpipPercent, derived.pfrPercent, derived.aggFactor);
    
    return { raw, derived, profile };
  }
  
  /**
   * Get all tracked player IDs
   * @returns {string[]} Array of player IDs
   */
  getAllPlayers() {
    return [...this.players.keys()];
  }
  
  /**
   * Convert tracker to JSON-serializable object
   * @returns {Object} JSON representation of all players
   */
  toJSON() {
    const result = {};
    for (const [playerId, stats] of this.players) {
      result[playerId] = stats.getRawStats();
    }
    return result;
  }
}

export { PlayerStats };
