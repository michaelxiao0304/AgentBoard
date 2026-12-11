package com.board.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ConfigurationProperties(prefix = "board.cli")
public class CliProtocolProperties {

    private Map<String, CliProtocol> protocols = new LinkedHashMap<>();

    public Map<String, CliProtocol> protocols() {
        return protocols;
    }

    public Map<String, CliProtocol> getProtocols() {
        return protocols;
    }

    public void setProtocols(Map<String, CliProtocol> protocols) {
        this.protocols = protocols;
    }

    public static class CliProtocol {
        private String executable;
        private List<String> sendArgs = List.of();
        private List<String> statusArgs = List.of();
        private List<String> resultArgs = List.of();
        private List<String> messagesArgs = List.of();
        private String sessionPattern = "(?m)^Session:\\s*(\\S+)";
        private String conversationPattern = "(?m)^Conversation:\\s*(\\S+)";
        private String usage = "";

        public String executable() {
            return executable;
        }

        public String getExecutable() {
            return executable;
        }

        public void setExecutable(String executable) {
            this.executable = executable;
        }

        public List<String> sendArgs() {
            return sendArgs;
        }

        public List<String> getSendArgs() {
            return sendArgs;
        }

        public void setSendArgs(List<String> sendArgs) {
            this.sendArgs = sendArgs;
        }

        public List<String> statusArgs() {
            return statusArgs;
        }

        public List<String> getStatusArgs() {
            return statusArgs;
        }

        public void setStatusArgs(List<String> statusArgs) {
            this.statusArgs = statusArgs;
        }

        public List<String> resultArgs() {
            return resultArgs;
        }

        public List<String> getResultArgs() {
            return resultArgs;
        }

        public void setResultArgs(List<String> resultArgs) {
            this.resultArgs = resultArgs;
        }

        public List<String> messagesArgs() {
            return messagesArgs;
        }

        public List<String> getMessagesArgs() {
            return messagesArgs;
        }

        public void setMessagesArgs(List<String> messagesArgs) {
            this.messagesArgs = messagesArgs;
        }

        public String sessionPattern() {
            return sessionPattern;
        }

        public String getSessionPattern() {
            return sessionPattern;
        }

        public void setSessionPattern(String sessionPattern) {
            this.sessionPattern = sessionPattern;
        }

        public String conversationPattern() {
            return conversationPattern;
        }

        public String getConversationPattern() {
            return conversationPattern;
        }

        public void setConversationPattern(String conversationPattern) {
            this.conversationPattern = conversationPattern;
        }

        public String usage() {
            return usage;
        }

        public String getUsage() {
            return usage;
        }

        public void setUsage(String usage) {
            this.usage = usage;
        }
    }
}
