import axios from 'axios';

const api = axios.create({
  baseURL: '/api',
  headers: { 'Content-Type': 'application/json' }
});

export const getStrategies = () => api.get('/strategies');
export const runBacktest = (strategy, bars, config) =>
  api.post('/backtest', { strategy, bars, config });
export const runCompare = (strategies, bars, config) =>
  api.post('/backtest/compare', { strategies, bars, config });
