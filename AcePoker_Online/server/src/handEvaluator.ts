import type { Card, Rank } from './types.js';

const RANK_VALUES: Record<Rank, number> = {
  '2': 2, '3': 3, '4': 4, '5': 5, '6': 6, '7': 7, '8': 8, '9': 9, '10': 10,
  'J': 11, 'Q': 12, 'K': 13, 'A': 14
};

export type HandRank = 
  | 'high_card'
  | 'pair'
  | 'two_pair'
  | 'three_of_a_kind'
  | 'straight'
  | 'flush'
  | 'full_house'
  | 'four_of_a_kind'
  | 'straight_flush'
  | 'royal_flush';

const HAND_RANKINGS: Record<HandRank, number> = {
  'high_card': 1,
  'pair': 2,
  'two_pair': 3,
  'three_of_a_kind': 4,
  'straight': 5,
  'flush': 6,
  'full_house': 7,
  'four_of_a_kind': 8,
  'straight_flush': 9,
  'royal_flush': 10,
};

export interface EvaluatedHand {
  rank: HandRank;
  rankValue: number;
  kickers: number[];
  description: string;
}

function getCombinations<T>(arr: T[], size: number): T[][] {
  if (size === 0) return [[]];
  if (arr.length === 0) return [];
  
  const [first, ...rest] = arr;
  const withFirst = getCombinations(rest, size - 1).map(combo => [first, ...combo]);
  const withoutFirst = getCombinations(rest, size);
  
  return [...withFirst, ...withoutFirst];
}

function isFlush(cards: Card[]): boolean {
  const suit = cards[0].suit;
  return cards.every(c => c.suit === suit);
}

function isStraight(values: number[]): boolean {
  const sorted = [...new Set(values)].sort((a, b) => b - a);
  if (sorted.length < 5) return false;
  
  for (let i = 0; i < sorted.length - 4; i++) {
    if (sorted[i] - sorted[i + 4] === 4) return true;
  }
  
  if (sorted.includes(14) && sorted.includes(2) && sorted.includes(3) && sorted.includes(4) && sorted.includes(5)) {
    return true;
  }
  
  return false;
}

function getStraightHighCard(values: number[]): number {
  const sorted = [...new Set(values)].sort((a, b) => b - a);
  
  for (let i = 0; i < sorted.length - 4; i++) {
    if (sorted[i] - sorted[i + 4] === 4) return sorted[i];
  }
  
  if (sorted.includes(14) && sorted.includes(2) && sorted.includes(3) && sorted.includes(4) && sorted.includes(5)) {
    return 5;
  }
  
  return 0;
}

function countRanks(values: number[]): Map<number, number> {
  const counts = new Map<number, number>();
  for (const v of values) {
    counts.set(v, (counts.get(v) || 0) + 1);
  }
  return counts;
}

function evaluate5Cards(cards: Card[]): EvaluatedHand {
  const values = cards.map(c => RANK_VALUES[c.rank]).sort((a, b) => b - a);
  const isFlushHand = isFlush(cards);
  const isStraightHand = isStraight(values);
  const counts = countRanks(values);
  
  const pairs: number[] = [];
  const threes: number[] = [];
  const fours: number[] = [];
  const singles: number[] = [];
  
  for (const [value, count] of counts) {
    if (count === 4) fours.push(value);
    else if (count === 3) threes.push(value);
    else if (count === 2) pairs.push(value);
    else singles.push(value);
  }
  
  pairs.sort((a, b) => b - a);
  threes.sort((a, b) => b - a);
  fours.sort((a, b) => b - a);
  singles.sort((a, b) => b - a);

  if (isFlushHand && isStraightHand) {
    const highCard = getStraightHighCard(values);
    if (highCard === 14) {
      return { rank: 'royal_flush', rankValue: 10, kickers: [14], description: 'Royal Flush' };
    }
    return { rank: 'straight_flush', rankValue: 9, kickers: [highCard], description: `Straight Flush, ${highCard} high` };
  }
  
  if (fours.length > 0) {
    return { rank: 'four_of_a_kind', rankValue: 8, kickers: [fours[0], singles[0] || 0], description: `Four of a Kind, ${fours[0]}s` };
  }
  
  if (threes.length > 0 && pairs.length > 0) {
    return { rank: 'full_house', rankValue: 7, kickers: [threes[0], pairs[0]], description: `Full House, ${threes[0]}s full of ${pairs[0]}s` };
  }
  
  if (isFlushHand) {
    return { rank: 'flush', rankValue: 6, kickers: values.slice(0, 5), description: `Flush, ${values[0]} high` };
  }
  
  if (isStraightHand) {
    const highCard = getStraightHighCard(values);
    return { rank: 'straight', rankValue: 5, kickers: [highCard], description: `Straight, ${highCard} high` };
  }
  
  if (threes.length > 0) {
    return { rank: 'three_of_a_kind', rankValue: 4, kickers: [threes[0], ...singles.slice(0, 2)], description: `Three of a Kind, ${threes[0]}s` };
  }
  
  if (pairs.length >= 2) {
    return { rank: 'two_pair', rankValue: 3, kickers: [pairs[0], pairs[1], singles[0] || 0], description: `Two Pair, ${pairs[0]}s and ${pairs[1]}s` };
  }
  
  if (pairs.length === 1) {
    return { rank: 'pair', rankValue: 2, kickers: [pairs[0], ...singles.slice(0, 3)], description: `Pair of ${pairs[0]}s` };
  }
  
  return { rank: 'high_card', rankValue: 1, kickers: values.slice(0, 5), description: `High Card ${values[0]}` };
}

export function evaluateHand(holeCards: Card[], board: Card[]): EvaluatedHand {
  const allCards = [...holeCards, ...board];
  
  if (allCards.length < 5) {
    return { rank: 'high_card', rankValue: 0, kickers: [], description: 'Not enough cards' };
  }
  
  const combinations = getCombinations(allCards, 5);
  let bestHand: EvaluatedHand | null = null;
  
  for (const combo of combinations) {
    const evaluated = evaluate5Cards(combo);
    
    if (!bestHand || compareHands(evaluated, bestHand) > 0) {
      bestHand = evaluated;
    }
  }
  
  return bestHand!;
}

export function compareHands(a: EvaluatedHand, b: EvaluatedHand): number {
  if (a.rankValue !== b.rankValue) {
    return a.rankValue - b.rankValue;
  }
  
  for (let i = 0; i < Math.max(a.kickers.length, b.kickers.length); i++) {
    const aKicker = a.kickers[i] || 0;
    const bKicker = b.kickers[i] || 0;
    if (aKicker !== bKicker) {
      return aKicker - bKicker;
    }
  }
  
  return 0;
}
