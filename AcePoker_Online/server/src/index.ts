import Fastify from 'fastify';
import cors from '@fastify/cors';
import websocket from '@fastify/websocket';
import fastifyStatic from '@fastify/static';
import { WebSocket } from 'ws';
import { nanoid } from 'nanoid';
import { fileURLToPath } from 'url';
import { dirname, join } from 'path';
import { existsSync } from 'fs';
import { roomManager } from './roomManager.js';
import { ClientMessageSchema } from './types.js';

const __filename = fileURLToPath(import.meta.url);
const __dirname = dirname(__filename);

const fastify = Fastify({ logger: true });

interface ClientConnection {
  ws: WebSocket;
  playerId: string;
  playerName: string | null;
  roomId: string | null;
}

const clients: Map<string, ClientConnection> = new Map();

function broadcast(roomId: string, message: object, excludePlayerId?: string): void {
  const messageStr = JSON.stringify(message);
  
  for (const [, client] of clients) {
    if (client.roomId === roomId && client.playerId !== excludePlayerId) {
      if (client.ws.readyState === WebSocket.OPEN) {
        const state = roomManager.getGameState(roomId, client.playerId);
        client.ws.send(JSON.stringify({ ...message, state }));
      }
    }
  }
}

function sendToPlayer(playerId: string, message: object): void {
  const client = clients.get(playerId);
  if (client && client.ws.readyState === WebSocket.OPEN) {
    client.ws.send(JSON.stringify(message));
  }
}

async function start() {
  await fastify.register(cors, { origin: true });
  await fastify.register(websocket);
  
  const clientDistPath = join(__dirname, '../../client/dist');
  if (existsSync(clientDistPath)) {
    await fastify.register(fastifyStatic, {
      root: clientDistPath,
      prefix: '/',
    });
  }

  fastify.get('/health', async () => {
    return { status: 'ok', rooms: roomManager.getRooms().length };
  });

  fastify.get('/api/rooms', async () => {
    return { rooms: roomManager.getRooms() };
  });

  fastify.get('/ws', { websocket: true }, (connection, req) => {
    const socket = connection.socket;
    const playerId = nanoid(12);
    const client: ClientConnection = {
      ws: socket as unknown as WebSocket,
      playerId,
      playerName: null,
      roomId: null,
    };
    
    clients.set(playerId, client);
    console.log(`Client connected: ${playerId}`);
    
    socket.send(JSON.stringify({ type: 'connected', playerId }));

    socket.on('message', (data: Buffer) => {
      try {
        const raw = JSON.parse(data.toString());
        const parsed = ClientMessageSchema.safeParse(raw);
        
        if (!parsed.success) {
          socket.send(JSON.stringify({ type: 'error', message: 'Invalid message format' }));
          return;
        }
        
        const message = parsed.data;
        
        switch (message.type) {
          case 'get_rooms': {
            socket.send(JSON.stringify({ 
              type: 'rooms_list', 
              rooms: roomManager.getRooms() 
            }));
            break;
          }
          
          case 'create_room': {
            const room = roomManager.createRoom(
              message.roomName,
              playerId,
              message.smallBlind,
              message.bigBlind,
              message.buyIn,
              message.maxPlayers
            );
            
            socket.send(JSON.stringify({ 
              type: 'room_created', 
              roomId: room.id,
              room: {
                id: room.id,
                name: room.name,
                smallBlind: room.smallBlind,
                bigBlind: room.bigBlind,
                buyIn: room.buyIn,
                maxPlayers: room.maxPlayers,
              }
            }));
            break;
          }
          
          case 'join_room': {
            const player = roomManager.joinRoom(
              message.roomId, 
              playerId, 
              message.playerName,
              message.buyIn
            );
            
            if (player) {
              client.playerName = message.playerName;
              client.roomId = message.roomId;
              
              const state = roomManager.getGameState(message.roomId, playerId);
              
              socket.send(JSON.stringify({ 
                type: 'joined_room', 
                roomId: message.roomId,
                seat: player.seat,
                state
              }));
              
              broadcast(message.roomId, { 
                type: 'player_joined', 
                playerName: message.playerName,
                seat: player.seat
              }, playerId);
            } else {
              socket.send(JSON.stringify({ 
                type: 'error', 
                message: 'Could not join room' 
              }));
            }
            break;
          }
          
          case 'leave_room': {
            if (client.roomId) {
              const roomId = client.roomId;
              roomManager.leaveRoom(roomId, playerId);
              
              broadcast(roomId, { 
                type: 'player_left', 
                playerName: client.playerName 
              });
              
              client.roomId = null;
              socket.send(JSON.stringify({ type: 'left_room' }));
            }
            break;
          }
          
          case 'start_game': {
            if (client.roomId) {
              const success = roomManager.startGame(client.roomId);
              
              if (success) {
                for (const [, c] of clients) {
                  if (c.roomId === client.roomId && c.ws.readyState === WebSocket.OPEN) {
                    const state = roomManager.getGameState(client.roomId, c.playerId);
                    c.ws.send(JSON.stringify({ type: 'game_started', state }));
                  }
                }
              } else {
                socket.send(JSON.stringify({ 
                  type: 'error', 
                  message: 'Cannot start game (need at least 2 players)' 
                }));
              }
            }
            break;
          }
          
          case 'action': {
            if (client.roomId) {
              const success = roomManager.processAction(
                client.roomId,
                playerId,
                message.action,
                message.amount
              );
              
              if (success) {
                for (const [, c] of clients) {
                  if (c.roomId === client.roomId && c.ws.readyState === WebSocket.OPEN) {
                    const state = roomManager.getGameState(client.roomId, c.playerId);
                    c.ws.send(JSON.stringify({ 
                      type: 'game_state', 
                      state,
                      lastAction: {
                        playerId,
                        playerName: client.playerName,
                        action: message.action,
                        amount: message.amount,
                      }
                    }));
                  }
                }
              } else {
                socket.send(JSON.stringify({ 
                  type: 'error', 
                  message: 'Invalid action' 
                }));
              }
            }
            break;
          }
        }
      } catch (err) {
        console.error('Message error:', err);
        socket.send(JSON.stringify({ type: 'error', message: 'Server error' }));
      }
    });

    socket.on('close', () => {
      console.log(`Client disconnected: ${playerId}`);
      
      if (client.roomId) {
        const roomId = client.roomId;
        roomManager.disconnectPlayer(playerId);
        
        broadcast(roomId, { 
          type: 'player_left', 
          playerName: client.playerName 
        });
      }
      
      clients.delete(playerId);
    });
  });

  try {
    await fastify.listen({ port: 5000, host: '0.0.0.0' });
    console.log('AcePoker Online server running on port 5000');
  } catch (err) {
    fastify.log.error(err);
    process.exit(1);
  }
}

start();
