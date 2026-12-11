package com.board.domain.service;

import com.board.domain.DomainException;
import com.board.domain.entity.ChannelSubscription;
import com.board.domain.repository.ChannelSubscriptionRepository;
import com.board.infrastructure.config.IdGenerator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;

@Service
public class SubscriptionService {

    private final ChannelSubscriptionRepository subscriptionRepository;
    private final AgentService agentService;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public SubscriptionService(ChannelSubscriptionRepository subscriptionRepository,
                               AgentService agentService, IdGenerator idGenerator, Clock clock) {
        this.subscriptionRepository = subscriptionRepository;
        this.agentService = agentService;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    @Transactional
    public ChannelSubscription subscribe(String channelType, String agentId, List<String> taskTypes) {
        agentService.find(agentId);
        ChannelSubscription subscription = new ChannelSubscription(
                idGenerator.next(), channelType, agentId,
                taskTypes == null || taskTypes.isEmpty() ? "*" : String.join(",", taskTypes),
                clock.instant());
        return subscriptionRepository.save(subscription);
    }

    @Transactional
    public void unsubscribe(String subscriptionId) {
        if (!subscriptionRepository.existsById(subscriptionId)) {
            throw new DomainException("SUBSCRIPTION_NOT_FOUND", "subscription not found: " + subscriptionId);
        }
        subscriptionRepository.deleteById(subscriptionId);
    }

    public List<ChannelSubscription> subscribersFor(String taskType) {
        return subscriptionRepository.findAll().stream()
                .filter(sub -> matches(sub.getTaskTypes(), taskType))
                .toList();
    }

    private boolean matches(String pattern, String taskType) {
        if (pattern == null || pattern.isBlank() || "*".equals(pattern)) {
            return true;
        }
        return Arrays.stream(pattern.split(","))
                .map(String::trim)
                .anyMatch(taskType::equals);
    }
}
