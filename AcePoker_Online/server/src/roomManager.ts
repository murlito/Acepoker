import { nanoid } from 'nanoid';
import type { Room, GameState, Player } from './types.js';
import { GameEngine } from './gameEngine.js';

interface RoomInfo {
  id: string;
  name: string;
  playerCount: number;
  maxPlayers: number;
  smallBlind: number;
  bigBlind: number;
  buyIn: number;
}

export class RoomManager {
  private rooms: Map<string, Room> = new Map();
  private engines: Map<string, GameEngine> = new Map();
  private playerRooms: Map<string, string> = new Map();

  createRoom(
    name: string,
    createdBy: string,
    smallBlind: number = 5,
    bigBlind: number = 10,
    buyIn: number = 1000,
    maxPlayers: number = 6
  ): Room {
    const id = nanoid(8);
    
    const room: Room = {
      id,
      name,
      maxPlayers,
      smallBlind,
      bigBlind,
      buyIn,
      players: new Map(),
      gameState: null,
      createdAt: new Date(),
      createdBy,
    };
    
    const engine = new GameEngine(id, name, smallBlind, bigBlind);
    
    this.rooms.set(id, room);
    this.engines.set(id, engine);
    
    return room;
  }

  getRooms(): RoomInfo[] {
    return Array.from(this.rooms.values()).map(room => ({
      id: room.id,
      name: room.name,
      playerCount: room.players.size,
      maxPlayers: room.maxPlayers,
      smallBlind: room.smallBlind,
      bigBlind: room.bigBlind,
      buyIn: room.buyIn,
    }));
  }

  getRoom(roomId: string): Room | undefined {
    return this.rooms.get(roomId);
  }

  getEngine(roomId: string): GameEngine | undefined {
    return this.engines.get(roomId);
  }

  joinRoom(roomId: string, playerId: string, playerName: string, buyIn?: number): Player | null {
    const room = this.rooms.get(roomId);
    const engine = this.engines.get(roomId);
    
    if (!room || !engine) return null;
    if (room.players.size >= room.maxPlayers) return null;
    
    if (this.playerRooms.has(playerId)) {
      const oldRoomId = this.playerRooms.get(playerId)!;
      this.leaveRoom(oldRoomId, playerId);
    }
    
    const actualBuyIn = buyIn || room.buyIn;
    const player = engine.addPlayer(playerId, playerName, actualBuyIn);
    
    if (player) {
      room.players.set(playerId, player);
      this.playerRooms.set(playerId, roomId);
    }
    
    return player;
  }

  leaveRoom(roomId: string, playerId: string): boolean {
    const room = this.rooms.get(roomId);
    const engine = this.engines.get(roomId);
    
    if (!room || !engine) return false;
    
    const success = engine.removePlayer(playerId);
    if (success) {
      room.players.delete(playerId);
      this.playerRooms.delete(playerId);
      
      if (room.players.size === 0) {
        this.rooms.delete(roomId);
        this.engines.delete(roomId);
      }
    }
    
    return success;
  }

  getPlayerRoom(playerId: string): string | undefined {
    return this.playerRooms.get(playerId);
  }

  startGame(roomId: string): boolean {
    const engine = this.engines.get(roomId);
    if (!engine) return false;
    return engine.startHand();
  }

  processAction(roomId: string, playerId: string, action: string, amount?: number): boolean {
    const engine = this.engines.get(roomId);
    if (!engine) return false;
    return engine.processAction(playerId, action as any, amount);
  }

  getGameState(roomId: string, playerId?: string): GameState | null {
    const engine = this.engines.get(roomId);
    if (!engine) return null;
    
    if (playerId) {
      return engine.getStateForPlayer(playerId);
    }
    return engine.getPublicState();
  }

  disconnectPlayer(playerId: string): void {
    const roomId = this.playerRooms.get(playerId);
    if (roomId) {
      this.leaveRoom(roomId, playerId);
    }
  }
}

export const roomManager = new RoomManager();
