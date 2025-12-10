const express = require('express');
const bcrypt = require('bcryptjs');
const { pool } = require('../db');

const router = express.Router();

router.post('/register', async (req, res) => {
  try {
    const { username, password } = req.body;
    
    if (!username || !password) {
      return res.status(400).json({ error: 'Username and password required' });
    }
    
    if (password.length < 4) {
      return res.status(400).json({ error: 'Password must be at least 4 characters' });
    }
    
    const existing = await pool.query(
      'SELECT id FROM dealers WHERE LOWER(username) = LOWER($1)',
      [username]
    );
    
    if (existing.rows.length > 0) {
      return res.status(400).json({ error: 'Dealer already exists' });
    }
    
    const passwordHash = await bcrypt.hash(password, 10);
    
    const result = await pool.query(
      'INSERT INTO dealers (username, password_hash) VALUES ($1, $2) RETURNING id, username, created_at',
      [username.trim(), passwordHash]
    );
    
    res.json({ success: true, dealer: result.rows[0] });
  } catch (error) {
    console.error('Register error:', error);
    res.status(500).json({ error: 'Server error' });
  }
});

router.post('/login', async (req, res) => {
  try {
    const { username, password } = req.body;
    
    if (!username || !password) {
      return res.status(400).json({ error: 'Username and password required' });
    }
    
    const result = await pool.query(
      'SELECT id, username, password_hash FROM dealers WHERE LOWER(username) = LOWER($1)',
      [username]
    );
    
    if (result.rows.length === 0) {
      return res.status(401).json({ error: 'Dealer not found' });
    }
    
    const dealer = result.rows[0];
    const validPassword = await bcrypt.compare(password, dealer.password_hash);
    
    if (!validPassword) {
      return res.status(401).json({ error: 'Invalid password' });
    }
    
    res.json({ 
      success: true, 
      dealer: { 
        id: dealer.id, 
        username: dealer.username 
      } 
    });
  } catch (error) {
    console.error('Login error:', error);
    res.status(500).json({ error: 'Server error' });
  }
});

router.get('/list', async (req, res) => {
  try {
    const result = await pool.query(
      'SELECT id, username, created_at FROM dealers ORDER BY username'
    );
    res.json(result.rows);
  } catch (error) {
    console.error('List dealers error:', error);
    res.status(500).json({ error: 'Server error' });
  }
});

module.exports = router;
