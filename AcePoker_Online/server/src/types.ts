import { z } from 'zod';

export const SuitSchema = z.enum(['hearts', 'diamonds', 'clubs', 'spades']);
export const RankSchema = z.enum(['2', '3', '4', '5', '6', '7', '8', '9', '10', 'J', 'Q', 'K', 'A']);

export const CardSchema = z.object({
  suit: SuitSchema,
  rank: RankSchema,
});

export type Suit = z.infer<typeof SuitSchema>;
export type Rank = z.infer<typeof RankSchema>;
export type Card = z.infer<typeof CardSchema>;

export type PlayerAction = 'fold' | 'check' | 'call' | 'raise' | 'allin';

export interface Player {
  id: string;
  name: string;
  seat: number;
  stack: number;
  bet: number;
  frontChips: number;
  cards: Card[];
  folded: boolean;
  isAllIn: boolean;
  isConnected: boolean;
  lastAction?: PlayerAction;
  handDescription?: string;
  isWinner?: boolean;
}

export type GameStage = 'WAITING' | 'PREFLOP' | 'FLOP' | 'TURN' | 'RIVER' | 'SHOWDOWN';

export interface GameState {
  roomId: string;
  roomName: string;
  stage: GameStage;
  players: Player[];
  board: Card[];
  pot: number;
  currentBet: number;
  activeSeat: number;
  dealerSeat: number;
  smallBlind: number;
  bigBlind: number;
  handId: string;
  minRaise: number;
}

export interface Room {
  id: string;
  name: string;
  maxPlayers: number;
  smallBlind: number;
  bigBlind: number;
  buyIn: number;
  players: Map<string, Player>;
  gameState: GameState | null;
  createdAt: Date;
  createdBy: string;
}

export const JoinRoomSchema = z.object({
  type: z.literal('join_room'),
  roomId: z.string(),
  playerName: z.string().min(1).max(20),
  buyIn: z.number().optional(),
});

export const CreateRoomSchema = z.object({
  type: z.literal('create_room'),
  roomName: z.string().min(1).max(30),
  smallBlind: z.number().min(1).default(5),
  bigBlind: z.number().min(2).default(10),
  buyIn: z.number().min(100).default(1000),
  maxPlayers: z.number().min(2).max(9).default(6),
});

export const PlayerActionSchema = z.object({
  type: z.literal('action'),
  action: z.enum(['fold', 'check', 'call', 'raise', 'allin']),
  amount: z.number().optional(),
});

export const LeaveRoomSchema = z.object({
  type: z.literal('leave_room'),
});

export const GetRoomsSchema = z.object({
  type: z.literal('get_rooms'),
});

export const StartGameSchema = z.object({
  type: z.literal('start_game'),
});

export const ClientMessageSchema = z.discriminatedUnion('type', [
  JoinRoomSchema,
  CreateRoomSchema,
  PlayerActionSchema,
  LeaveRoomSchema,
  GetRoomsSchema,
  StartGameSchema,
]);

export type ClientMessage = z.infer<typeof ClientMessageSchema>;
