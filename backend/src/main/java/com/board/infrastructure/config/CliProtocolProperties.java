package com.board.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ConfigurationProperties(prefix = "board.cli")
public record CliProtocolProperties(Map<String, CliProtocol> protocols) {

    public CliProtocolProperties {
        protocols = protocols == null ? new LinkedHashMap<>() : protocols;
    }

    public record CliProtocol(String executable, List<String> sendArgs, List<String> statusArgs,
                              List<String> resultArgs, List<String> messagesArgs,
                              String sessionPattern, String conversationPattern, String usage) {

        public CliProtocol {
            sendArgs = sendArgs == null ? List.of() : sendArgs;
            statusArgs = statusArgs == null ? List.of() : statusArgs;
            resultArgs = resultArgs == null ? List.of() : resultArgs;
            messagesArgs = messagesArgs == null ? List.of() : messagesArgs;
            sessionPattern = sessionPattern == null ? "(?m)^Session:\\s*(\\S+)" : sessionPattern;
            conversationPattern = conversationPattern == null ? "(?m)^Conversation:\\s*(\\S+)" : conversationPattern;
            usage = usage == null ? "" : usage;
        }
    }
}
