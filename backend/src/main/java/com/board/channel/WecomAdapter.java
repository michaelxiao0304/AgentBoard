package com.board.channel;

import com.board.domain.service.TaskService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class WecomAdapter extends AbstractChannelAdapter {

    public WecomAdapter(TaskService taskService,
                        @Value("${board.channel.wecom.token:}") String token) {
        super(taskService, token);
    }

    @Override
    public String channelType() {
        return "wecom";
    }

    @Override
    public boolean supports(String channelType) {
        return "wecom".equalsIgnoreCase(channelType);
    }
}
