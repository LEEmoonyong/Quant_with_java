package backtest.engine.event;

import backtest.engine.log.AssetChangeLog;

/**
 * 자산 변화 시 발생.
 */
public record OnAssetChangeEvent(AssetChangeLog log) implements BacktestEvent {}
