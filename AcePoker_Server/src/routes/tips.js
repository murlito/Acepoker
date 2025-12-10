const express = require('express');
const { pool } = require('../db');

const router = express.Router();

router.post('/add', async (req, res) => {
  try {
    const { dealer_id, player_name, amount, approved } = req.body;
    
    if (!dealer_id || !player_name || !amount) {
      return res.status(400).json({ error: 'dealer_id, player_name, amount required' });
    }
    
    const result = await pool.query(
      'INSERT INTO tips (dealer_id, player_name, amount, approved) VALUES ($1, $2, $3, $4) RETURNING *',
      [dealer_id, player_name, amount, approved || false]
    );
    
    res.json({ success: true, tip: result.rows[0] });
  } catch (error) {
    console.error('Add tip error:', error);
    res.status(500).json({ error: 'Server error' });
  }
});

router.get('/dealer/:dealerId', async (req, res) => {
  try {
    const { dealerId } = req.params;
    const { date } = req.query;
    
    let query = `
      SELECT t.*, d.username as dealer_name 
      FROM tips t 
      JOIN dealers d ON t.dealer_id = d.id 
      WHERE t.dealer_id = $1
    `;
    const params = [dealerId];
    
    if (date) {
      query += ' AND t.session_date = $2';
      params.push(date);
    }
    
    query += ' ORDER BY t.created_at DESC';
    
    const result = await pool.query(query, params);
    res.json(result.rows);
  } catch (error) {
    console.error('Get tips error:', error);
    res.status(500).json({ error: 'Server error' });
  }
});

router.get('/report', async (req, res) => {
  try {
    const { date, dealer_id } = req.query;
    
    let query = `
      SELECT 
        d.id as dealer_id,
        d.username as dealer_name,
        t.session_date,
        COUNT(t.id) as tip_count,
        SUM(t.amount) as total_amount,
        SUM(CASE WHEN t.approved THEN t.amount ELSE 0 END) as approved_amount
      FROM dealers d
      LEFT JOIN tips t ON d.id = t.dealer_id
    `;
    
    const params = [];
    const conditions = [];
    
    if (date) {
      params.push(date);
      conditions.push(`t.session_date = $${params.length}`);
    }
    
    if (dealer_id) {
      params.push(dealer_id);
      conditions.push(`d.id = $${params.length}`);
    }
    
    if (conditions.length > 0) {
      query += ' WHERE ' + conditions.join(' AND ');
    }
    
    query += ' GROUP BY d.id, d.username, t.session_date ORDER BY t.session_date DESC, d.username';
    
    const result = await pool.query(query, params);
    res.json(result.rows);
  } catch (error) {
    console.error('Tips report error:', error);
    res.status(500).json({ error: 'Server error' });
  }
});

router.get('/today-summary', async (req, res) => {
  try {
    const result = await pool.query(`
      SELECT 
        d.username as dealer_name,
        COUNT(t.id) as tip_count,
        COALESCE(SUM(t.amount), 0) as total_amount
      FROM dealers d
      LEFT JOIN tips t ON d.id = t.dealer_id AND t.session_date = CURRENT_DATE
      GROUP BY d.id, d.username
      HAVING COUNT(t.id) > 0
      ORDER BY total_amount DESC
    `);
    res.json(result.rows);
  } catch (error) {
    console.error('Today summary error:', error);
    res.status(500).json({ error: 'Server error' });
  }
});

module.exports = router;
