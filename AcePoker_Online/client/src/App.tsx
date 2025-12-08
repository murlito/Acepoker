import { useState, useEffect, useCallback, useRef } from 'react';

interface Card {
  suit: string;
  rank: string;
}

interface Player {
  id: string;
  name: string;
  seat: number;
  stack: number;
  bet: number;
  frontChips: number;
  cards: Card[];
  folded: boolean;
  isAllIn: boolean;
  lastAction?: string;
  handDescription?: string;
  isWinner?: boolean;
}

interface GameState {
  roomId: string;
  roomName: string;
  stage: string;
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

interface RoomInfo {
  id: string;
  name: string;
  playerCount: number;
  maxPlayers: number;
  smallBlind: number;
  bigBlind: number;
  buyIn: number;
}

interface LastAction {
  playerName: string;
  action: string;
  amount?: number;
}

type Screen = 'name' | 'lobby' | 'game';

function CardComponent({ card, faceDown = false }: { card: Card | null; faceDown?: boolean }) {
  if (!card || faceDown) {
    return <div className="card card-back"></div>;
  }
  
  const suitSymbols: Record<string, string> = {
    hearts: '♥',
    diamonds: '♦',
    clubs: '♣',
    spades: '♠',
  };
  
  return (
    <div className={`card card-front ${card.suit}`}>
      {card.rank}{suitSymbols[card.suit] || '?'}
    </div>
  );
}

function PokerChip({ color, size = 32 }: { color: string; size?: number }) {
  const colors: Record<string, { main: string; edge: string; accent: string }> = {
    black: { main: '#2D2D2D', edge: '#1A1A1A', accent: '#FFD700' },
    green: { main: '#228B22', edge: '#1B5E20', accent: '#FFFFFF' },
    red: { main: '#DC143C', edge: '#B71C1C', accent: '#FFFFFF' },
    purple: { main: '#9400D3', edge: '#6A1B9A', accent: '#FFD700' },
    orange: { main: '#FF8C00', edge: '#E65100', accent: '#FFFFFF' },
  };
  const c = colors[color] || colors.green;
  
  return (
    <svg width={size} height={size} viewBox="0 0 36 36">
      <ellipse cx="18" cy="20" rx="15" ry="12" fill="rgba(0,0,0,0.4)" />
      <circle cx="18" cy="18" r="17" fill={c.edge} />
      <circle cx="18" cy="18" r="15" fill={c.main} />
      <circle cx="18" cy="18" r="15" fill="url(#chipGrad)" />
      <circle cx="18" cy="18" r="12" fill="none" stroke={c.accent} strokeWidth="2" strokeDasharray="4 4" />
      <circle cx="18" cy="18" r="8" fill="none" stroke={c.accent} strokeWidth="1.5" />
      <defs>
        <radialGradient id="chipGrad" cx="30%" cy="30%">
          <stop offset="0%" stopColor="rgba(255,255,255,0.3)" />
          <stop offset="100%" stopColor="rgba(0,0,0,0.2)" />
        </radialGradient>
      </defs>
    </svg>
  );
}

function ChipStack({ amount }: { amount: number }) {
  if (amount <= 0) return null;
  
  const denominations = [
    { value: 1000, color: 'orange' },
    { value: 500, color: 'purple' },
    { value: 100, color: 'black' },
    { value: 25, color: 'green' },
    { value: 5, color: 'red' },
  ];
  
  const stacks: { color: string; count: number }[] = [];
  let remaining = amount;
  
  for (const denom of denominations) {
    if (remaining >= denom.value) {
      const count = Math.floor(remaining / denom.value);
      stacks.push({ color: denom.color, count: Math.min(count, 5) });
      remaining %= denom.value;
    }
  }
  
  if (stacks.length === 0) {
    stacks.push({ color: 'green', count: 1 });
  }
  
  return (
    <div className="chip-stack-container">
      <div className="chip-stacks">
        {stacks.map((stack, stackIndex) => (
          <div key={stackIndex} className="single-stack">
            {Array.from({ length: stack.count }).map((_, chipIndex) => (
              <div 
                key={chipIndex} 
                className="stacked-chip"
                style={{ bottom: `${chipIndex * 5}px` }}
              >
                <PokerChip color={stack.color} size={28} />
              </div>
            ))}
          </div>
        ))}
      </div>
      <div className="chip-amount-label">${amount}</div>
    </div>
  );
}

function PotChips({ amount }: { amount: number }) {
  if (amount <= 0) return null;
  
  return (
    <div className="pot-chips">
      <div className="pot-chip-stack">
        {['black', 'green', 'red', 'purple'].map((color, i) => (
          <div key={i} className="stacked-chip" style={{ bottom: `${i * 5}px` }}>
            <PokerChip color={color} size={24} />
          </div>
        ))}
      </div>
    </div>
  );
}

function PlayerSeat({ 
  player, 
  position, 
  isActive, 
  isDealer,
  isMe,
  isShowdown
}: { 
  player: Player; 
  position: { top: string; left: string }; 
  isActive: boolean;
  isDealer: boolean;
  isMe: boolean;
  isShowdown: boolean;
}) {
  const showCards = isMe || isShowdown;
  
  return (
    <div 
      className={`player-seat ${isActive ? 'active' : ''} ${player.folded ? 'folded' : ''} ${player.isWinner ? 'winner' : ''}`}
      style={{ top: position.top, left: position.left }}
    >
      <div className="player-avatar" style={isMe ? { borderColor: '#4caf50' } : {}}>
        {player.name.charAt(0).toUpperCase()}
      </div>
      <div className="player-name">{player.name}</div>
      <div className="player-stack">${player.stack}</div>
      {player.bet > 0 && <div className="player-bet">Bet: ${player.bet}</div>}
      {player.lastAction && <div className="last-action">{player.lastAction}</div>}
      <div className="player-cards">
        {player.cards.length > 0 && showCards ? (
          player.cards.map((card, i) => (
            <CardComponent key={i} card={card} />
          ))
        ) : player.folded ? null : (
          <>
            <CardComponent card={null} faceDown />
            <CardComponent card={null} faceDown />
          </>
        )}
      </div>
      {isShowdown && player.handDescription && !player.folded && (
        <div className={`hand-description ${player.isWinner ? 'winner-hand' : ''}`}>
          {player.handDescription}
        </div>
      )}
      {player.isWinner && <div className="winner-badge">WINNER!</div>}
      {isDealer && <div className="dealer-button">D</div>}
    </div>
  );
}

export default function App() {
  const [screen, setScreen] = useState<Screen>('name');
  const [playerName, setPlayerName] = useState('');
  const [playerId, setPlayerId] = useState<string | null>(null);
  const [rooms, setRooms] = useState<RoomInfo[]>([]);
  const [gameState, setGameState] = useState<GameState | null>(null);
  const [mySeat, setMySeat] = useState<number>(-1);
  const [connected, setConnected] = useState(false);
  const [lastAction, setLastAction] = useState<LastAction | null>(null);
  const [raiseAmount, setRaiseAmount] = useState(0);
  
  const [newRoomName, setNewRoomName] = useState('');
  const [newRoomBlind, setNewRoomBlind] = useState(10);
  const [newRoomBuyIn, setNewRoomBuyIn] = useState(1000);
  
  const wsRef = useRef<WebSocket | null>(null);

  const connect = useCallback(() => {
    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    const wsUrl = `${protocol}//${window.location.host}/ws`;
    
    const ws = new WebSocket(wsUrl);
    wsRef.current = ws;
    
    ws.onopen = () => {
      console.log('Connected to server');
      setConnected(true);
    };
    
    ws.onclose = () => {
      console.log('Disconnected from server');
      setConnected(false);
      setTimeout(connect, 3000);
    };
    
    ws.onerror = (err) => {
      console.error('WebSocket error:', err);
    };
    
    ws.onmessage = (event) => {
      try {
        const msg = JSON.parse(event.data);
        console.log('Received:', msg);
        
        switch (msg.type) {
          case 'connected':
            setPlayerId(msg.playerId);
            break;
            
          case 'rooms_list':
            setRooms(msg.rooms);
            break;
            
          case 'room_created':
            ws.send(JSON.stringify({ type: 'get_rooms' }));
            break;
            
          case 'joined_room':
            setMySeat(msg.seat);
            setGameState(msg.state);
            setScreen('game');
            break;
            
          case 'left_room':
            setGameState(null);
            setMySeat(-1);
            setScreen('lobby');
            ws.send(JSON.stringify({ type: 'get_rooms' }));
            break;
            
          case 'player_joined':
          case 'player_left':
            if (msg.state) setGameState(msg.state);
            break;
            
          case 'game_started':
          case 'game_state':
            setGameState(msg.state);
            if (msg.lastAction) {
              setLastAction(msg.lastAction);
              setTimeout(() => setLastAction(null), 3000);
            }
            break;
            
          case 'error':
            alert(msg.message);
            break;
        }
      } catch (err) {
        console.error('Parse error:', err);
      }
    };
  }, []);

  useEffect(() => {
    connect();
    return () => {
      wsRef.current?.close();
    };
  }, [connect]);

  const send = (msg: object) => {
    if (wsRef.current?.readyState === WebSocket.OPEN) {
      wsRef.current.send(JSON.stringify(msg));
    }
  };

  const enterLobby = () => {
    if (playerName.trim()) {
      setScreen('lobby');
      send({ type: 'get_rooms' });
    }
  };

  const createRoom = () => {
    if (newRoomName.trim()) {
      send({
        type: 'create_room',
        roomName: newRoomName,
        smallBlind: Math.floor(newRoomBlind / 2),
        bigBlind: newRoomBlind,
        buyIn: newRoomBuyIn,
        maxPlayers: 6,
      });
      setNewRoomName('');
    }
  };

  const joinRoom = (roomId: string) => {
    send({
      type: 'join_room',
      roomId,
      playerName,
    });
  };

  const leaveRoom = () => {
    send({ type: 'leave_room' });
  };

  const startGame = () => {
    send({ type: 'start_game' });
  };

  const doAction = (action: string, amount?: number) => {
    send({ type: 'action', action, amount });
  };

  const seatPositions: Record<number, { top: string; left: string }> = {
    0: { top: '85%', left: '50%' },
    1: { top: '70%', left: '15%' },
    2: { top: '30%', left: '10%' },
    3: { top: '5%', left: '35%' },
    4: { top: '5%', left: '65%' },
    5: { top: '30%', left: '90%' },
    6: { top: '70%', left: '85%' },
  };

  const betPositions: Record<number, { top: string; left: string }> = {
    0: { top: '60%', left: '50%' },
    1: { top: '55%', left: '30%' },
    2: { top: '40%', left: '25%' },
    3: { top: '30%', left: '42%' },
    4: { top: '30%', left: '58%' },
    5: { top: '40%', left: '75%' },
    6: { top: '55%', left: '70%' },
    7: { top: '65%', left: '72%' },
    8: { top: '65%', left: '28%' },
  };

  const myPlayer = gameState?.players.find(p => p.seat === mySeat);
  const isMyTurn = gameState?.activeSeat === mySeat && !myPlayer?.folded;
  const canCheck = isMyTurn && myPlayer && myPlayer.bet >= (gameState?.currentBet || 0);
  const callAmount = isMyTurn && myPlayer ? (gameState?.currentBet || 0) - myPlayer.bet : 0;

  if (screen === 'name') {
    return (
      <div className="app">
        <div className="header">
          <h1>AcePoker Online</h1>
        </div>
        <div className="lobby">
          <div className="join-form">
            <h2>Welcome to AcePoker</h2>
            <input
              type="text"
              placeholder="Enter your name"
              value={playerName}
              onChange={(e) => setPlayerName(e.target.value)}
              onKeyPress={(e) => e.key === 'Enter' && enterLobby()}
              maxLength={20}
            />
            <button className="btn btn-primary" onClick={enterLobby} disabled={!playerName.trim()}>
              Enter Lobby
            </button>
          </div>
        </div>
        <div className="status-bar">
          <span className={connected ? 'status-connected' : 'status-disconnected'}>
            {connected ? 'Connected' : 'Connecting...'}
          </span>
        </div>
      </div>
    );
  }

  if (screen === 'lobby') {
    return (
      <div className="app">
        <div className="header">
          <h1>AcePoker Online</h1>
          <span>Playing as: {playerName}</span>
        </div>
        <div className="lobby">
          <div className="create-room">
            <h3>Create New Room</h3>
            <div className="form-row">
              <div className="form-group">
                <label>Room Name</label>
                <input
                  type="text"
                  placeholder="Room name"
                  value={newRoomName}
                  onChange={(e) => setNewRoomName(e.target.value)}
                  style={{ width: '200px' }}
                />
              </div>
              <div className="form-group">
                <label>Big Blind</label>
                <input
                  type="number"
                  value={newRoomBlind}
                  onChange={(e) => setNewRoomBlind(Number(e.target.value))}
                  min={2}
                />
              </div>
              <div className="form-group">
                <label>Buy-in</label>
                <input
                  type="number"
                  value={newRoomBuyIn}
                  onChange={(e) => setNewRoomBuyIn(Number(e.target.value))}
                  min={100}
                />
              </div>
              <div className="form-group" style={{ justifyContent: 'flex-end' }}>
                <button className="btn btn-primary" onClick={createRoom} disabled={!newRoomName.trim()}>
                  Create Room
                </button>
              </div>
            </div>
          </div>
          
          <h2>Available Rooms</h2>
          <button className="btn btn-secondary" onClick={() => send({ type: 'get_rooms' })} style={{ marginBottom: '1rem' }}>
            Refresh
          </button>
          
          {rooms.length === 0 ? (
            <div className="empty-rooms">
              <p>No rooms available. Create one!</p>
            </div>
          ) : (
            <div className="rooms-grid">
              {rooms.map((room) => (
                <div key={room.id} className="room-card" onClick={() => joinRoom(room.id)}>
                  <h4>{room.name}</h4>
                  <div className="info">
                    Blinds: ${room.smallBlind}/${room.bigBlind} | Buy-in: ${room.buyIn}
                  </div>
                  <div className="players">
                    <span>{room.playerCount}/{room.maxPlayers} players</span>
                    <button className="btn btn-primary" style={{ marginLeft: 'auto', padding: '0.5rem 1rem' }}>
                      Join
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
        <div className="status-bar">
          <span className={connected ? 'status-connected' : 'status-disconnected'}>
            {connected ? 'Connected' : 'Disconnected'}
          </span>
        </div>
      </div>
    );
  }

  return (
    <div className="app">
      <div className="header">
        <h1>{gameState?.roomName || 'AcePoker'}</h1>
        <button className="btn btn-danger" onClick={leaveRoom}>Leave</button>
      </div>
      
      <div className="game-info">
        <span>Blinds: ${gameState?.smallBlind}/${gameState?.bigBlind}</span>
        <span>Stage: {gameState?.stage}</span>
        {lastAction && (
          <span className="last-action">
            {lastAction.playerName}: {lastAction.action} {lastAction.amount ? `$${lastAction.amount}` : ''}
          </span>
        )}
      </div>
      
      <div className="poker-table">
        <div className="table-container">
          <div className="table-felt">
            <div className="pot">
              {(gameState?.pot || 0) > 0 && <PotChips amount={gameState?.pot || 0} />}
              <div className="pot-amount">Pot: ${gameState?.pot || 0}</div>
              <div className="community-cards">
                {gameState?.board.map((card, i) => (
                  <CardComponent key={i} card={card} />
                ))}
              </div>
            </div>
            
            {gameState?.players.map((player) => (
              <PlayerSeat
                key={player.seat}
                player={player}
                position={seatPositions[player.seat] || { top: '50%', left: '50%' }}
                isActive={gameState.activeSeat === player.seat}
                isDealer={gameState.dealerSeat === player.seat}
                isMe={player.seat === mySeat}
                isShowdown={gameState.stage === 'SHOWDOWN'}
              />
            ))}
            
            {/* Test chip - always visible */}
            <div className="player-bet-chips" style={{ top: '50%', left: '30%' }}>
              <ChipStack amount={150} />
            </div>
            
            {gameState?.players.map((player) => {
              const chips = player.frontChips || 0;
              if (chips <= 0) return null;
              return (
                <div
                  key={`bet-${player.seat}`}
                  className="player-bet-chips"
                  style={{
                    top: betPositions[player.seat]?.top || '50%',
                    left: betPositions[player.seat]?.left || '50%',
                  }}
                >
                  <ChipStack amount={chips} />
                </div>
              );
            })}
            
            {gameState?.stage === 'WAITING' && (
              <div className="waiting-overlay">
                <h3>Waiting for players...</h3>
                <p>{gameState.players.length} player(s) at the table</p>
                {gameState.players.length >= 2 && (
                  <button className="btn btn-success" onClick={startGame} style={{ marginTop: '1rem' }}>
                    Start Game
                  </button>
                )}
              </div>
            )}
          </div>
        </div>
      </div>
      
      {isMyTurn && gameState?.stage !== 'WAITING' && (
        <div className="actions">
          <button className="btn btn-danger action-btn" onClick={() => doAction('fold')}>
            Fold
          </button>
          
          {canCheck ? (
            <button className="btn btn-secondary action-btn" onClick={() => doAction('check')}>
              Check
            </button>
          ) : (
            <button className="btn btn-secondary action-btn" onClick={() => doAction('call')}>
              Call ${callAmount}
            </button>
          )}
          
          <div className="raise-input">
            <input
              type="number"
              value={raiseAmount}
              onChange={(e) => setRaiseAmount(Number(e.target.value))}
              min={gameState?.minRaise || 0}
              max={myPlayer?.stack || 0}
            />
            <button 
              className="btn btn-primary action-btn" 
              onClick={() => doAction('raise', raiseAmount)}
              disabled={raiseAmount < (gameState?.minRaise || 0)}
            >
              Raise
            </button>
          </div>
          
          <button className="btn btn-warning action-btn" onClick={() => doAction('allin')}>
            All-In
          </button>
        </div>
      )}
      
      <div className="status-bar">
        <span>My Stack: ${myPlayer?.stack || 0}</span>
        <span className={connected ? 'status-connected' : 'status-disconnected'}>
          {connected ? 'Connected' : 'Disconnected'}
        </span>
      </div>
    </div>
  );
}
