import { nanoid } from 'nanoid';
import type { GameState, Player, GameStage, Card, PlayerAction } from './types.js';
import { Deck } from './deck.js';
import { evaluateHand, compareHands } from './handEvaluator.js';

export class GameEngine {
  private deck: Deck = new Deck();
  private state: GameState;
  private actionTimeout: NodeJS.Timeout | null = null;

  constructor(
    roomId: string,
    roomName: string,
    smallBlind: number,
    bigBlind: number
  ) {
    this.state = {
      roomId,
      roomName,
      stage: 'WAITING',
      players: [],
      board: [],
      pot: 0,
      currentBet: 0,
      activeSeat: -1,
      dealerSeat: 0,
      smallBlind,
      bigBlind,
      handId: '',
      minRaise: bigBlind,
    };
  }

  getState(): GameState {
    return { ...this.state };
  }

  getPublicState(): GameState {
    return {
      ...this.state,
      players: this.state.players.map(p => ({
        ...p,
        cards: p.folded ? [] : (this.state.stage === 'SHOWDOWN' ? p.cards : []),
        handDescription: this.state.stage === 'SHOWDOWN' && !p.folded ? p.handDescription : undefined,
        isWinner: this.state.stage === 'SHOWDOWN' ? p.isWinner : false,
      })),
    };
  }

  getStateForPlayer(playerId: string): GameState {
    return {
      ...this.state,
      players: this.state.players.map(p => ({
        ...p,
        cards: p.id === playerId || (this.state.stage === 'SHOWDOWN' && !p.folded) ? p.cards : [],
        handDescription: this.state.stage === 'SHOWDOWN' && !p.folded ? p.handDescription : undefined,
        isWinner: this.state.stage === 'SHOWDOWN' ? p.isWinner : false,
      })),
    };
  }

  addPlayer(id: string, name: string, buyIn: number): Player | null {
    if (this.state.players.length >= 9) return null;
    
    const usedSeats = new Set(this.state.players.map(p => p.seat));
    let seat = 0;
    while (usedSeats.has(seat) && seat < 9) seat++;
    
    const player: Player = {
      id,
      name,
      seat,
      stack: buyIn,
      bet: 0,
      frontChips: 0,
      cards: [],
      folded: false,
      isAllIn: false,
      isConnected: true,
    };
    
    this.state.players.push(player);
    this.state.players.sort((a, b) => a.seat - b.seat);
    
    return player;
  }

  removePlayer(playerId: string): boolean {
    const index = this.state.players.findIndex(p => p.id === playerId);
    if (index === -1) return false;
    
    this.state.players.splice(index, 1);
    
    if (this.state.stage !== 'WAITING' && this.state.activeSeat !== -1) {
      const activePlayers = this.state.players.filter(p => !p.folded);
      if (activePlayers.length <= 1) {
        this.endHand();
      } else if (this.state.players.findIndex(p => p.seat === this.state.activeSeat) === -1) {
        this.nextPlayer();
      }
    }
    
    return true;
  }

  canStart(): boolean {
    return this.state.stage === 'WAITING' && this.state.players.length >= 2;
  }

  startHand(): boolean {
    if (!this.canStart()) return false;
    
    this.deck.reset();
    this.state.handId = nanoid(8);
    this.state.board = [];
    this.state.pot = 0;
    this.state.currentBet = 0;
    this.state.minRaise = this.state.bigBlind;
    
    for (const player of this.state.players) {
      player.cards = [];
      player.bet = 0;
      player.frontChips = 0;
      player.folded = false;
      player.isAllIn = false;
      player.lastAction = undefined;
    }
    
    this.moveDealer();
    
    for (const player of this.state.players) {
      player.cards = this.deck.deal(2);
    }
    
    this.postBlinds();
    
    this.state.stage = 'PREFLOP';
    this.setActivePlayer();
    
    return true;
  }

  private moveDealer(): void {
    const activePlayers = this.state.players.filter(p => p.stack > 0);
    if (activePlayers.length === 0) return;
    
    const currentIndex = activePlayers.findIndex(p => p.seat === this.state.dealerSeat);
    const nextIndex = (currentIndex + 1) % activePlayers.length;
    this.state.dealerSeat = activePlayers[nextIndex].seat;
  }

  private postBlinds(): void {
    const activePlayers = this.state.players.filter(p => p.stack > 0);
    if (activePlayers.length < 2) return;
    
    const dealerIndex = activePlayers.findIndex(p => p.seat === this.state.dealerSeat);
    
    let sbIndex: number, bbIndex: number;
    if (activePlayers.length === 2) {
      sbIndex = dealerIndex;
      bbIndex = (dealerIndex + 1) % activePlayers.length;
    } else {
      sbIndex = (dealerIndex + 1) % activePlayers.length;
      bbIndex = (dealerIndex + 2) % activePlayers.length;
    }
    
    const sbPlayer = activePlayers[sbIndex];
    const bbPlayer = activePlayers[bbIndex];
    
    const sbAmount = Math.min(this.state.smallBlind, sbPlayer.stack);
    sbPlayer.stack -= sbAmount;
    sbPlayer.bet = sbAmount;
    sbPlayer.frontChips = sbAmount;
    this.state.pot += sbAmount;
    
    const bbAmount = Math.min(this.state.bigBlind, bbPlayer.stack);
    bbPlayer.stack -= bbAmount;
    bbPlayer.bet = bbAmount;
    bbPlayer.frontChips = bbAmount;
    this.state.pot += bbAmount;
    
    this.state.currentBet = bbAmount;
  }

  private setActivePlayer(): void {
    const activePlayers = this.state.players.filter(p => !p.folded && p.stack > 0 && !p.isAllIn);
    
    if (activePlayers.length <= 1) {
      if (this.state.players.filter(p => !p.folded).length <= 1) {
        this.endHand();
        return;
      }
      this.dealNextStreet();
      return;
    }
    
    const dealerIndex = this.state.players.findIndex(p => p.seat === this.state.dealerSeat);
    let startIndex: number;
    
    if (this.state.stage === 'PREFLOP') {
      if (this.state.players.length === 2) {
        startIndex = dealerIndex;
      } else {
        startIndex = (dealerIndex + 3) % this.state.players.length;
      }
    } else {
      startIndex = (dealerIndex + 1) % this.state.players.length;
    }
    
    for (let i = 0; i < this.state.players.length; i++) {
      const index = (startIndex + i) % this.state.players.length;
      const player = this.state.players[index];
      if (!player.folded && player.stack > 0 && !player.isAllIn) {
        this.state.activeSeat = player.seat;
        return;
      }
    }
    
    this.state.activeSeat = -1;
  }

  private nextPlayer(): void {
    const currentIndex = this.state.players.findIndex(p => p.seat === this.state.activeSeat);
    
    for (let i = 1; i <= this.state.players.length; i++) {
      const index = (currentIndex + i) % this.state.players.length;
      const player = this.state.players[index];
      
      if (!player.folded && player.stack > 0 && !player.isAllIn) {
        if (player.bet < this.state.currentBet || this.bettingRoundComplete()) {
          if (!this.bettingRoundComplete()) {
            this.state.activeSeat = player.seat;
            return;
          }
        } else if (player.bet < this.state.currentBet) {
          this.state.activeSeat = player.seat;
          return;
        }
      }
    }
    
    if (this.bettingRoundComplete()) {
      this.dealNextStreet();
    }
  }

  private bettingRoundComplete(): boolean {
    const activePlayers = this.state.players.filter(p => !p.folded && !p.isAllIn);
    
    if (activePlayers.length === 0) return true;
    if (activePlayers.length === 1 && activePlayers[0].stack === 0) return true;
    
    const maxBet = this.state.currentBet;
    return activePlayers.every(p => p.bet === maxBet || p.stack === 0);
  }

  private dealNextStreet(): void {
    for (const player of this.state.players) {
      player.bet = 0;
    }
    this.state.currentBet = 0;
    this.state.minRaise = this.state.bigBlind;
    
    switch (this.state.stage) {
      case 'PREFLOP':
        this.state.board = this.deck.deal(3);
        this.state.stage = 'FLOP';
        break;
      case 'FLOP':
        this.state.board.push(...this.deck.deal(1));
        this.state.stage = 'TURN';
        break;
      case 'TURN':
        this.state.board.push(...this.deck.deal(1));
        this.state.stage = 'RIVER';
        break;
      case 'RIVER':
        this.showdown();
        return;
    }
    
    this.setActivePlayer();
  }

  private showdown(): void {
    this.state.stage = 'SHOWDOWN';
    this.state.activeSeat = -1;
    
    for (const player of this.state.players) {
      player.isWinner = false;
      player.handDescription = undefined;
    }
    
    const activePlayers = this.state.players.filter(p => !p.folded);
    
    if (activePlayers.length === 1) {
      activePlayers[0].stack += this.state.pot;
      activePlayers[0].isWinner = true;
    } else {
      const evaluated = activePlayers.map(p => ({
        player: p,
        hand: evaluateHand(p.cards, this.state.board),
      }));
      
      for (const e of evaluated) {
        e.player.handDescription = e.hand.description;
      }
      
      evaluated.sort((a, b) => compareHands(b.hand, a.hand));
      
      const winners: Player[] = [evaluated[0].player];
      for (let i = 1; i < evaluated.length; i++) {
        if (compareHands(evaluated[i].hand, evaluated[0].hand) === 0) {
          winners.push(evaluated[i].player);
        } else {
          break;
        }
      }
      
      const share = Math.floor(this.state.pot / winners.length);
      for (const winner of winners) {
        winner.stack += share;
        winner.isWinner = true;
      }
    }
    
    this.state.pot = 0;
    
    setTimeout(() => {
      if (this.state.players.filter(p => p.stack > 0).length >= 2) {
        this.state.stage = 'WAITING';
        for (const player of this.state.players) {
          player.isWinner = false;
          player.handDescription = undefined;
        }
      }
    }, 5000);
  }

  private endHand(): void {
    const activePlayers = this.state.players.filter(p => !p.folded);
    
    if (activePlayers.length === 1) {
      activePlayers[0].stack += this.state.pot;
    }
    
    this.state.pot = 0;
    this.state.stage = 'WAITING';
    this.state.activeSeat = -1;
    this.state.board = [];
    
    for (const player of this.state.players) {
      player.cards = [];
      player.bet = 0;
      player.frontChips = 0;
      player.folded = false;
      player.isAllIn = false;
    }
  }

  processAction(playerId: string, action: PlayerAction, amount?: number): boolean {
    const player = this.state.players.find(p => p.id === playerId);
    if (!player) return false;
    if (player.seat !== this.state.activeSeat) return false;
    if (player.folded || player.isAllIn) return false;
    
    switch (action) {
      case 'fold':
        player.folded = true;
        player.lastAction = 'fold';
        break;
        
      case 'check':
        if (player.bet < this.state.currentBet) return false;
        player.lastAction = 'check';
        break;
        
      case 'call': {
        const callAmount = Math.min(this.state.currentBet - player.bet, player.stack);
        player.stack -= callAmount;
        player.bet += callAmount;
        player.frontChips += callAmount;
        this.state.pot += callAmount;
        player.lastAction = 'call';
        if (player.stack === 0) player.isAllIn = true;
        break;
      }
        
      case 'raise': {
        if (amount === undefined) return false;
        const raiseAmount = amount;
        const totalBet = player.bet + raiseAmount;
        
        if (totalBet < this.state.currentBet + this.state.minRaise && raiseAmount < player.stack) {
          return false;
        }
        
        const actualRaise = Math.min(raiseAmount, player.stack);
        player.stack -= actualRaise;
        player.bet += actualRaise;
        player.frontChips += actualRaise;
        this.state.pot += actualRaise;
        
        if (player.bet > this.state.currentBet) {
          this.state.minRaise = player.bet - this.state.currentBet;
          this.state.currentBet = player.bet;
        }
        
        player.lastAction = 'raise';
        if (player.stack === 0) player.isAllIn = true;
        break;
      }
        
      case 'allin': {
        const allInAmount = player.stack;
        player.bet += allInAmount;
        player.frontChips += allInAmount;
        this.state.pot += allInAmount;
        player.stack = 0;
        player.isAllIn = true;
        
        if (player.bet > this.state.currentBet) {
          this.state.minRaise = Math.max(this.state.minRaise, player.bet - this.state.currentBet);
          this.state.currentBet = player.bet;
        }
        
        player.lastAction = 'allin';
        break;
      }
        
      default:
        return false;
    }
    
    const nonFolded = this.state.players.filter(p => !p.folded);
    if (nonFolded.length === 1) {
      this.endHand();
      return true;
    }
    
    this.nextPlayer();
    return true;
  }
}
