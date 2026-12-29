package com.delivery.support.bot;

/**
 * Automated first-line support. The default implementation is rule based ({@link RuleBasedChatbot}); an
 * LLM / NLU backed engine can replace it by providing another {@code @Primary} bean of this type.
 */
public interface ChatbotEngine {

    /** Welcome message when a conversation starts without a first message. */
    BotReply greet(BotContext context);

    /** Answer to a user message / tapped quick reply. */
    BotReply reply(BotContext context);
}

