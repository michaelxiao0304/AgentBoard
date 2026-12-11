package com.board;

import com.board.channel.ChannelAdapter;
import com.board.channel.ChannelService;
import com.board.domain.DomainException;
import com.board.domain.entity.ChannelMessage;
import com.board.domain.repository.ChannelMessageRepository;
import com.board.domain.repository.TaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class ChannelAdapterTest {

    @Autowired
    ChannelService channelService;
    @Autowired
    ChannelMessageRepository messageRepository;
    @Autowired
    TaskRepository taskRepository;
    @Autowired
    DatabaseCleaner cleaner;

    @BeforeEach
    void setUp() {
        cleaner.clean();
    }

    private ChannelAdapter.InboundMessage msg(String token) {
        return new ChannelAdapter.InboundMessage("ext-1", "user-1", "analyze this report", token);
    }

    @Test
    void wecomInboundCreatesTask() {
        ChannelMessage record = channelService.receive("wecom", msg("test-wecom-token"));

        assertEquals("LINKED", record.getStatus());
        assertNotNull(record.getTaskId());
        assertTrue(taskRepository.existsById(record.getTaskId()));
        assertEquals("CHANNEL", taskRepository.findById(record.getTaskId()).orElseThrow().getTaskType());
    }

    @Test
    void feishuAndWechatInboundCreateTasks() {
        ChannelMessage fs = channelService.receive("feishu", msg("test-feishu-token"));
        ChannelMessage wc = channelService.receive("wechat", msg("test-wechat-token"));

        assertNotNull(fs.getTaskId());
        assertNotNull(wc.getTaskId());
    }

    @Test
    void invalidSignatureRejected() {
        assertThrows(DomainException.class,
                () -> channelService.receive("wecom", msg("wrong-token")));
    }

    @Test
    void unsupportedChannelRejected() {
        assertThrows(DomainException.class,
                () -> channelService.receive("telegram", msg("x")));
    }

    @Test
    void emptyContentReturnsReceivedWithoutTask() {
        ChannelAdapter.InboundMessage empty =
                new ChannelAdapter.InboundMessage("ext-2", "user-2", "", "test-wecom-token");
        ChannelMessage record = channelService.receive("wecom", empty);

        assertEquals("RECEIVED", record.getStatus());
        assertNull(record.getTaskId());
    }
}
