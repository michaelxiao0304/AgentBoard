package com.board.domain.service;

import com.board.domain.entity.ChannelSubscription;
import com.board.domain.entity.Task;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class BroadcastService {

    public record TaskBroadcast(String taskId, String taskType, String channelType, String agentId) {}

    private final SubscriptionService subscriptionService;
    private final ApplicationEventPublisher eventPublisher;

    public BroadcastService(SubscriptionService subscriptionService,
                            ApplicationEventPublisher eventPublisher) {
        this.subscriptionService = subscriptionService;
        this.eventPublisher = eventPublisher;
    }

    public int broadcast(Task task) {
        List<ChannelSubscription> subscribers = subscriptionService.subscribersFor(task.getTaskType());
        for (ChannelSubscription sub : subscribers) {
            eventPublisher.publishEvent(new TaskBroadcast(
                    task.getId(), task.getTaskType(), sub.getChannelType(), sub.getAgentId()));
        }
        return subscribers.size();
    }
}
