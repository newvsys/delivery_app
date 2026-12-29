package com.delivery.support.bot;

import com.delivery.support.model.QuickReply;

import java.util.List;

/**
 * Output of one chatbot turn.
 *
 * @param text         answer shown to the user
 * @param quickReplies suggested buttons
 * @param action       follow-up the conversation service performs
 * @param understood   false when the bot did not recognise the request (counts towards the hand-over threshold)
 */
public record BotReply(String text, List<QuickReply> quickReplies, Action action, boolean understood) {

    public enum Action {
        NONE,
        /** Queue the conversation for a human agent. */
        HANDOFF,
        /** The user's issue is solved; mark the conversation RESOLVED. */
        RESOLVE
    }

    public static BotReply answer(String text, List<QuickReply> quickReplies) {
        return new BotReply(text, quickReplies, Action.NONE, true);
    }

    public static BotReply handoff(String text) {
        return new BotReply(text, List.of(), Action.HANDOFF, true);
    }

    public static BotReply resolve(String text, List<QuickReply> quickReplies) {
        return new BotReply(text, quickReplies, Action.RESOLVE, true);
    }

    public static BotReply notUnderstood(String text, List<QuickReply> quickReplies, boolean handoff) {
        return new BotReply(text, quickReplies, handoff ? Action.HANDOFF : Action.NONE, false);
    }
}

