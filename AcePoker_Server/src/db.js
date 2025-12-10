const { Pool } = require('pg');

const pool = new Pool({
  connectionString: process.env.DATABASE_URL,
});

async function initDatabase() {
  const client = await pool.connect();
  try {
    await client.query(`
      CREATE TABLE IF NOT EXISTS dealers (
        id SERIAL PRIMARY KEY,
        username VARCHAR(100) UNIQUE NOT NULL,
        password_hash VARCHAR(255) NOT NULL,
        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
      );

      CREATE TABLE IF NOT EXISTS players (
        id SERIAL PRIMARY KEY,
        name VARCHAR(100) NOT NULL,
        device_id VARCHAR(255),
        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
      );

      CREATE TABLE IF NOT EXISTS tips (
        id SERIAL PRIMARY KEY,
        dealer_id INTEGER REFERENCES dealers(id),
        player_name VARCHAR(100) NOT NULL,
        amount INTEGER NOT NULL,
        approved BOOLEAN DEFAULT FALSE,
        session_date DATE DEFAULT CURRENT_DATE,
        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
      );

      CREATE TABLE IF NOT EXISTS hand_history (
        id SERIAL PRIMARY KEY,
        hand_id VARCHAR(100) NOT NULL,
        dealer_id INTEGER REFERENCES dealers(id),
        table_name VARCHAR(100),
        blinds VARCHAR(50),
        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
      );

      CREATE TABLE IF NOT EXISTS hand_players (
        id SERIAL PRIMARY KEY,
        hand_id VARCHAR(100) NOT NULL,
        player_name VARCHAR(100) NOT NULL,
        seat INTEGER NOT NULL,
        start_stack INTEGER NOT NULL,
        end_stack INTEGER NOT NULL,
        cards VARCHAR(20),
        is_winner BOOLEAN DEFAULT FALSE
      );

      CREATE TABLE IF NOT EXISTS hand_actions (
        id SERIAL PRIMARY KEY,
        hand_id VARCHAR(100) NOT NULL,
        action_order INTEGER NOT NULL,
        street VARCHAR(20) NOT NULL,
        player_name VARCHAR(100) NOT NULL,
        action_type VARCHAR(20) NOT NULL,
        amount INTEGER DEFAULT 0,
        pot_after INTEGER DEFAULT 0
      );

      CREATE TABLE IF NOT EXISTS hand_community_cards (
        id SERIAL PRIMARY KEY,
        hand_id VARCHAR(100) NOT NULL,
        street VARCHAR(20) NOT NULL,
        cards VARCHAR(50) NOT NULL
      );

      CREATE INDEX IF NOT EXISTS idx_tips_dealer ON tips(dealer_id);
      CREATE INDEX IF NOT EXISTS idx_tips_date ON tips(session_date);
      CREATE INDEX IF NOT EXISTS idx_hand_players ON hand_players(player_name);
      CREATE INDEX IF NOT EXISTS idx_hand_history_id ON hand_history(hand_id);
    `);
    console.log('Database tables initialized');
  } finally {
    client.release();
  }
}

module.exports = { pool, initDatabase };
