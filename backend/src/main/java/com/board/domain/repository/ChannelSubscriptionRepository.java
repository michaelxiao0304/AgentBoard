package com.board.domain.repository;

import com.board.domain.entity.ChannelSubscription;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ChannelSubscriptionRepository extends JpaRepository<ChannelSubscription, String> {

    List<ChannelSubscription> findByChannelType(String channelType);

    List<ChannelSubscription> findByAgentId(String agentId);
}
