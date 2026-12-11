package com.board;

import com.board.domain.service.BroadcastService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
public class BroadcastCapture {

    private final List<BroadcastService.TaskBroadcast> events = new CopyOnWriteArrayList<>();

    @EventListener
    public void on(BroadcastService.TaskBroadcast event) {
        events.add(event);
    }

    public List<BroadcastService.TaskBroadcast> events() {
        return events;
    }

    public void clear() {
        events.clear();
    }
}
