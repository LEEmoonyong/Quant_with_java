import { Routes, Route, Navigate } from 'react-router-dom';
import { AppLayout } from './components/ui/AppLayout';
import { CommandPalette } from './components/ui/CommandPalette';
import { HomePage } from './pages/HomePage';
import { StrategiesPage } from './pages/StrategiesPage';
import { StrategyBuilderPage } from './pages/StrategyBuilderPage';
import { BacktestPage } from './pages/BacktestPage';
import { ComparePage } from './pages/ComparePage';
import { SignalListPage } from './pages/SignalListPage';
import { SignalBuilderPage } from './pages/SignalBuilderPage';
import { SignalScannerPage } from './pages/SignalScannerPage';
import { ModelPage } from './pages/ModelPage';
import { ModelComparePage } from './pages/ModelComparePage';
import { PortfolioPage } from './pages/PortfolioPage';
import { TradingPage } from './pages/TradingPage';
import { ExecutionPage } from './pages/ExecutionPage';
import { DeskPage } from './pages/DeskPage';

export default function App() {
  return (
    <AppLayout>
      <CommandPalette />
      <Routes>
        <Route path="/" element={<HomePage />} />
        <Route path="/home" element={<Navigate to="/" replace />} />
        <Route path="/strategies" element={<StrategiesPage />} />
        <Route path="/builder" element={<StrategyBuilderPage />} />
        <Route path="/backtest" element={<BacktestPage />} />
        <Route path="/compare" element={<ComparePage />} />
        <Route path="/signals" element={<SignalListPage />} />
        <Route path="/signal-builder" element={<SignalBuilderPage />} />
        <Route path="/signal-scanner" element={<SignalScannerPage />} />
        <Route path="/model" element={<ModelPage />} />
        <Route path="/model-compare" element={<ModelComparePage />} />
        <Route path="/portfolio" element={<PortfolioPage />} />
        <Route path="/trading" element={<TradingPage />} />
        <Route path="/execution" element={<ExecutionPage />} />
        <Route path="/desk" element={<DeskPage />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </AppLayout>
  );
}
