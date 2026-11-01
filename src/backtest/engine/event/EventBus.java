package backtest.engine.event;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 이벤트 버스. 구독/발행 패턴.
 */
public class EventBus {

    @SuppressWarnings("rawtypes")
    private final List<ListenerEntry> listeners = new CopyOnWriteArrayList<>();

    /**
     * 특정 이벤트 타입에 리스너 등록.
     */
    @SuppressWarnings("unchecked")
    public <E extends BacktestEvent> void subscribe(Class<E> eventType, BacktestEventListener<E> listener) {
        listeners.add(new ListenerEntry(eventType, listener));
    }

    /**
     * 이벤트 발행. 해당 타입의 모든 리스너에 전달.
     */
    @SuppressWarnings("unchecked")
    public void publish(BacktestEvent event) {
        if (event == null) return;
        Class<?> type = event.getClass();
        for (ListenerEntry entry : listeners) {
            if (entry.eventType.isAssignableFrom(type)) {
                try {
                    @SuppressWarnings("unchecked")
                    BacktestEventListener<BacktestEvent> l = (BacktestEventListener<BacktestEvent>) entry.listener;
                    l.onEvent(event);
                } catch (Exception e) {
                    throw new RuntimeException("이벤트 핸들러 예외: " + entry.listener, e);
                }
            }
        }
    }

    public void clear() {
        listeners.clear();
    }

    private record ListenerEntry(Class<? extends BacktestEvent> eventType,
                                 BacktestEventListener<?> listener) {}

    @FunctionalInterface
    public interface BacktestEventListener<E extends BacktestEvent> {
        void onEvent(E event);
    }
}
