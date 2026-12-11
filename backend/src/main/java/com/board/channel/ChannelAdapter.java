package com.board.channel;

import com.board.domain.entity.Task;
import java.util.Optional;

public interface ChannelAdapter {

    String channelType();

    InboundResult handle(InboundMessage message);

    void pushResult(Task task, String payload);

    boolean supports(String channelType);

    record InboundMessage(String externalId, String sender, String content, String signature) {}

    record InboundResult(boolean accepted, String taskId, String detail) {}
}
