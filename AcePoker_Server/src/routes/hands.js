const express = require('express');
const { v4: uuidv4 } = require('uuid');
const { pool } = require('../db');

const router = express.Router();

router.post('/save', async (req, res) => {
  try {
    const { dealer_id, table_name, blinds, players, actions, community_cards } = req.body;
    
    if (!dealer_id || !players || !actions) {
      return res.status(400).json({ error: 'dealer_id, players, actions required' });
    }
    
    const handId = uuidv4();
    
    await pool.query(
      'INSERT INTO hand_history (hand_id, dealer_id, table_name, blinds) VALUES ($1, $2, $3, $4)',
      [handId, dealer_id, table_name || 'Main Table', blinds || '1/2']
    );
    
    for (const player of players) {
      await pool.query(
        'INSERT INTO hand_players (hand_id, player_name, seat, start_stack, end_stack, cards, is_winner) VALUES ($1, $2, $3, $4, $5, $6, $7)',
        [handId, player.name, player.seat, player.start_stack, player.end_stack, player.cards || '', player.is_winner || false]
      );
    }
    
    let actionOrder = 0;
    for (const action of actions) {
      await pool.query(
        'INSERT INTO hand_actions (hand_id, action_order, street, player_name, action_type, amount, pot_after) VALUES ($1, $2, $3, $4, $5, $6, $7)',
        [handId, actionOrder++, action.street, action.player_name, action.action_type, action.amount || 0, action.pot_after || 0]
      );
    }
    
    if (community_cards) {
      for (const cc of community_cards) {
        await pool.query(
          'INSERT INTO hand_community_cards (hand_id, street, cards) VALUES ($1, $2, $3)',
          [handId, cc.street, cc.cards]
        );
      }
    }
    
    res.json({ success: true, hand_id: handId });
  } catch (error) {
    console.error('Save hand error:', error);
    res.status(500).json({ error: 'Server error' });
  }
});

router.get('/player/:playerName', async (req, res) => {
  try {
    const { playerName } = req.params;
    const { limit = 50, offset = 0 } = req.query;
    
    const result = await pool.query(`
      SELECT DISTINCT 
        h.hand_id, 
        h.table_name, 
        h.blinds, 
        h.created_at,
        hp.seat,
        hp.start_stack,
        hp.end_stack,
        hp.cards,
        hp.is_winner,
        (hp.end_stack - hp.start_stack) as profit
      FROM hand_history h
      JOIN hand_players hp ON h.hand_id = hp.hand_id
      WHERE LOWER(hp.player_name) = LOWER($1)
      ORDER BY h.created_at DESC
      LIMIT $2 OFFSET $3
    `, [playerName, limit, offset]);
    
    res.json(result.rows);
  } catch (error) {
    console.error('Get player hands error:', error);
    res.status(500).json({ error: 'Server error' });
  }
});

router.get('/detail/:handId', async (req, res) => {
  try {
    const { handId } = req.params;
    
    const handResult = await pool.query(
      'SELECT * FROM hand_history WHERE hand_id = $1',
      [handId]
    );
    
    if (handResult.rows.length === 0) {
      return res.status(404).json({ error: 'Hand not found' });
    }
    
    const playersResult = await pool.query(
      'SELECT * FROM hand_players WHERE hand_id = $1 ORDER BY seat',
      [handId]
    );
    
    const actionsResult = await pool.query(
      'SELECT * FROM hand_actions WHERE hand_id = $1 ORDER BY action_order',
      [handId]
    );
    
    const communityResult = await pool.query(
      'SELECT * FROM hand_community_cards WHERE hand_id = $1',
      [handId]
    );
    
    res.json({
      hand: handResult.rows[0],
      players: playersResult.rows,
      actions: actionsResult.rows,
      community_cards: communityResult.rows
    });
  } catch (error) {
    console.error('Get hand detail error:', error);
    res.status(500).json({ error: 'Server error' });
  }
});

router.get('/stats/:playerName', async (req, res) => {
  try {
    const { playerName } = req.params;
    
    const result = await pool.query(`
      SELECT 
        COUNT(*) as total_hands,
        SUM(CASE WHEN is_winner THEN 1 ELSE 0 END) as wins,
        SUM(end_stack - start_stack) as total_profit,
        AVG(end_stack - start_stack) as avg_profit
      FROM hand_players
      WHERE LOWER(player_name) = LOWER($1)
    `, [playerName]);
    
    res.json(result.rows[0] || { total_hands: 0, wins: 0, total_profit: 0, avg_profit: 0 });
  } catch (error) {
    console.error('Get player stats error:', error);
    res.status(500).json({ error: 'Server error' });
  }
});

module.exports = router;
