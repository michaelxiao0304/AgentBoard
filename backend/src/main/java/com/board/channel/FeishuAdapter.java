package com.board.channel;

import com.board.domain.service.TaskService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class FeishuAdapter extends AbstractChannelAdapter {

    public FeishuAdapter(TaskService taskService,
                         @Value("${board.channel.feishu.token:}") String token) {
        super(taskService, token);
    }

    @Override
    public String channelType() {
        return "feishu";
    }

    @Override
    public boolean supports(String channelType) {
        return "feishu".equalsIgnoreCase(channelType);
    }
}
