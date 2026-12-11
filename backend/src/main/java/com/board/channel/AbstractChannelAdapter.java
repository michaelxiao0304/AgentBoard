package com.board.channel;

import com.board.domain.DomainException;
import com.board.domain.entity.Task;
import com.board.domain.service.TaskService;

public abstract class AbstractChannelAdapter implements ChannelAdapter {

    protected final TaskService taskService;
    protected final String token;

    protected AbstractChannelAdapter(TaskService taskService, String token) {
        this.taskService = taskService;
        this.token = token;
    }

    protected void verifySignature(String signature) {
        if (token == null || token.isBlank()) {
            throw new DomainException("CHANNEL_NOT_CONFIGURED", "channel token not configured");
        }
        if (signature == null || !signature.equals(token)) {
            throw new DomainException("CHANNEL_SIGNATURE_INVALID", "invalid channel signature");
        }
    }

    @Override
    public InboundResult handle(InboundMessage message) {
        verifySignature(message.signature());
        if (message.content() == null || message.content().isBlank()) {
            return new InboundResult(false, null, "empty content");
        }
        Task task = taskService.create(message.content(), "CHANNEL", message.content(),
                null, null, channelType() + ":" + message.sender());
        return new InboundResult(true, task.getId(), "task created");
    }

    @Override
    public void pushResult(Task task, String payload) {
        if (token == null || token.isBlank()) {
            throw new DomainException("CHANNEL_NOT_CONFIGURED", "channel token not configured");
        }
    }
}
