package com.board.channel;

import com.board.domain.DomainException;
import com.board.domain.entity.ChannelMessage;
import com.board.domain.entity.Task;
import com.board.domain.service.TaskService;
import com.board.domain.repository.ChannelMessageRepository;
import com.board.infrastructure.config.IdGenerator;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class ChannelService {

    private final List<ChannelAdapter> adapters;
    private final TaskService taskService;
    private final ChannelMessageRepository messageRepository;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public ChannelService(List<ChannelAdapter> adapters, TaskService taskService,
                          ChannelMessageRepository messageRepository, IdGenerator idGenerator, Clock clock) {
        this.adapters = adapters;
        this.taskService = taskService;
        this.messageRepository = messageRepository;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    public ChannelAdapter adapter(String channelType) {
        return adapters.stream()
                .filter(a -> a.supports(channelType))
                .findFirst()
                .orElseThrow(() -> new DomainException("CHANNEL_UNSUPPORTED", "unsupported channel: " + channelType));
    }

    public ChannelMessage receive(String channelType, ChannelAdapter.InboundMessage message) {
        ChannelAdapter adapter = adapter(channelType);
        Instant now = clock.instant();
        ChannelMessage record = new ChannelMessage(idGenerator.next(), channelType,
                message.externalId(), message.sender(), message.content(), "RECEIVED", null, now);

        ChannelAdapter.InboundResult inbound = adapter.handle(message);
        if (inbound.accepted()) {
            record.linkTask(inbound.taskId());
        }
        return messageRepository.save(record);
    }

    public void pushResult(String channelType, Task task, String payload) {
        adapter(channelType).pushResult(task, payload);
    }
}
