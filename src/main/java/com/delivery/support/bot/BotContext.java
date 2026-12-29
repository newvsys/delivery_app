package com.delivery.support.bot;

import com.delivery.support.model.SupportCategory;
import com.delivery.user.model.Role;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Input of one chatbot turn.
 *
 * @param text          the user's message text (may be null when only a quick reply was tapped)
 * @param payload       payload of a tapped quick reply (takes precedence over the text)
 * @param order         the order linked to the conversation, or else the user's latest order; loaded lazily
 * @param fallbackCount consecutive messages the bot did not understand so far
 */
public record BotContext(UUID userId, Role role, String userName, String text, String payload,
                         SupportCategory category, Supplier<Optional<OrderSnapshot>> order, int fallbackCount) {
}

