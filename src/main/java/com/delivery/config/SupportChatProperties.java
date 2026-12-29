package com.delivery.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Live support chat settings bound from {@code app.support.*}.
 *
 * @param botEnabled                  when false every new conversation goes straight to the human agent queue
 * @param botName                     display name of the chatbot in the chat
 * @param maxBotFallbacks             after this many messages the bot did not understand it offers / triggers a
 *                                    hand-over to a human agent
 * @param autoHandoffOnFallback       hand over automatically (true) or only offer the "Talk to an agent" button
 * @param defaultMaxConcurrentChats   chats an agent handles at once unless the agent changes it
 * @param maxOpenConversationsPerUser open (BOT / WAITING / ASSIGNED) conversations one user may have
 * @param inactivityAutoClose         bot / resolved conversations idle this long are closed automatically
 * @param autoCloseCron               schedule of the auto-close job ({@code -} disables it)
 * @param supportPhone                optional phone number the bot offers for urgent issues
 */
@ConfigurationProperties(prefix = "app.support")
public record SupportChatProperties(
        @DefaultValue("true") boolean botEnabled,
        @DefaultValue("Support Assistant") String botName,
        @DefaultValue("2") int maxBotFallbacks,
        @DefaultValue("false") boolean autoHandoffOnFallback,
        @DefaultValue("5") int defaultMaxConcurrentChats,
        @DefaultValue("3") int maxOpenConversationsPerUser,
        @DefaultValue("24h") Duration inactivityAutoClose,
        @DefaultValue("0 */10 * * * *") String autoCloseCron,
        String supportPhone) {
}

