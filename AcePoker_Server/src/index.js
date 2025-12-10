const express = require('express');
const cors = require('cors');
const { initDatabase } = require('./db');
const dealersRouter = require('./routes/dealers');
const tipsRouter = require('./routes/tips');
const handsRouter = require('./routes/hands');

const app = express();
const PORT = process.env.PORT || 3000;

app.use(cors());
app.use(express.json());

app.use('/api/dealers', dealersRouter);
app.use('/api/tips', tipsRouter);
app.use('/api/hands', handsRouter);

app.get('/api/health', (req, res) => {
  res.json({ status: 'ok', timestamp: new Date().toISOString() });
});

app.get('/', (req, res) => {
  res.json({ 
    name: 'AcePoker Server',
    version: '1.0.0',
    endpoints: {
      dealers: '/api/dealers (register, login, list)',
      tips: '/api/tips (add, dealer/:id, report, today-summary)',
      hands: '/api/hands (save, player/:name, detail/:id, stats/:name)',
      health: '/api/health'
    }
  });
});

async function start() {
  try {
    await initDatabase();
    app.listen(PORT, '0.0.0.0', () => {
      console.log(`AcePoker Server running on port ${PORT}`);
    });
  } catch (error) {
    console.error('Failed to start server:', error);
    process.exit(1);
  }
}

start();
