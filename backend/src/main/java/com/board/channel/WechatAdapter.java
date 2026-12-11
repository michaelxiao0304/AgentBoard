package com.board.channel;

import com.board.domain.service.TaskService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class WechatAdapter extends AbstractChannelAdapter {

    public WechatAdapter(TaskService taskService,
                         @Value("${board.channel.wechat.token:}") String token) {
        super(taskService, token);
    }

    @Override
    public String channelType() {
        return "wechat";
    }

    @Override
    public boolean supports(String channelType) {
        return "wechat".equalsIgnoreCase(channelType);
    }
}
