package com.delivery.support.bot;

import com.delivery.config.SupportChatProperties;
import com.delivery.order.model.OrderType;
import com.delivery.support.model.QuickReply;
import com.delivery.support.model.SupportCategory;
import com.delivery.user.model.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Keyword / quick-reply driven first-line support bot. Answers the common questions (order status, cancellation,
 * refunds, late delivery, account) from live order data and hands the chat over to a human agent when asked,
 * when a human is needed (missing / damaged items) or when it repeatedly does not understand the user.
 */
@Component
@RequiredArgsConstructor
public class RuleBasedChatbot implements ChatbotEngine {

    /** Quick reply payloads understood by the bot (also accepted as typed text). */
    public static final String ORDER_STATUS = "ORDER_STATUS";
    public static final String CANCEL_ORDER = "CANCEL_ORDER";
    public static final String PAYMENT_REFUND = "PAYMENT_REFUND";
    public static final String DELIVERY_DELAY = "DELIVERY_DELAY";
    public static final String ITEM_ISSUE = "ITEM_ISSUE";
    public static final String ACCOUNT_HELP = "ACCOUNT_HELP";
    public static final String TALK_TO_AGENT = "TALK_TO_AGENT";
    public static final String RESOLVED = "RESOLVED";
    public static final String MAIN_MENU = "MAIN_MENU";

    private static final QuickReply Q_AGENT = QuickReply.of("Talk to an agent", TALK_TO_AGENT);
    private static final QuickReply Q_RESOLVED = QuickReply.of("That's all, thanks", RESOLVED);
    private static final QuickReply Q_MENU = QuickReply.of("Something else", MAIN_MENU);

    private static final Map<String, String> STATUS_TEXT = Map.ofEntries(
            Map.entry("PAYMENT_PENDING", "waiting for your online payment"),
            Map.entry("PLACED", "placed and waiting for the store / restaurant to accept it"),
            Map.entry("ACCEPTED", "accepted and being prepared"),
            Map.entry("READY", "ready and waiting for the delivery partner to pick it up"),
            Map.entry("PACKED", "packed and waiting for the delivery partner to pick it up"),
            Map.entry("OUT_FOR_DELIVERY", "out for delivery - the delivery partner is on the way"),
            Map.entry("DELIVERED", "delivered"),
            Map.entry("DELIVERY_FAILED", "marked as delivery failed"),
            Map.entry("CANCELLED", "cancelled"));

    private enum Intent {
        TALK_TO_AGENT, ITEM_ISSUE, CANCEL_ORDER, PAYMENT_REFUND, DELIVERY_DELAY, ORDER_STATUS, ACCOUNT_HELP,
        RESOLVED, GREETING, MAIN_MENU, UNKNOWN
    }

    /** Ordered: the first matching rule wins. */
    private static final List<Map.Entry<Intent, Pattern>> RULES = List.of(
            rule(Intent.TALK_TO_AGENT, "agent|human|real person|representative|executive|customer care|call me|talk to (someone|a person)|support team"),
            rule(Intent.ITEM_ISSUE, "missing|wrong item|wrong order|damaged|spilled|spilt|stale|expired|broken|leak|quality|cold food|not fresh|rotten|incorrect item"),
            rule(Intent.CANCEL_ORDER, "cancel"),
            rule(Intent.PAYMENT_REFUND, "refund|payment|paid|charged|debited|deducted|money|upi|card|wallet|payout|invoice|bill"),
            rule(Intent.DELIVERY_DELAY, "late|delay|not (yet )?(arrived|delivered|received)|taking (too )?long|still waiting|where is my"),
            rule(Intent.ORDER_STATUS, "status|track|where|order"),
            rule(Intent.ACCOUNT_HELP, "account|login|log in|sign in|password|otp|profile|email|phone number|address|delete my"),
            rule(Intent.RESOLVED, "thank|thanks|thx|resolved|that'?s all|bye|solved|no more"),
            rule(Intent.GREETING, "hi|hello|hey|hii+|namaste|good (morning|afternoon|evening)"),
            rule(Intent.MAIN_MENU, "menu|help|options|start over"));

    private final SupportChatProperties properties;

    @Override
    public BotReply greet(BotContext ctx) {
        String hello = "Hi " + firstName(ctx.userName()) + "! I'm " + properties.botName()
                + ", your virtual assistant. " + intro(ctx.role()) + " How can I help you today?";
        return BotReply.answer(hello, mainMenu(ctx.role()));
    }

    @Override
    public BotReply reply(BotContext ctx) {
        return switch (detect(ctx)) {
            case TALK_TO_AGENT -> BotReply.handoff(
                    "Sure! I'm connecting you to a support agent. Please stay in this chat - you'll be notified as soon as "
                            + "an agent joins. Feel free to describe your issue meanwhile.");
            case ITEM_ISSUE -> BotReply.handoff(
                    "I'm really sorry about that! Please share a photo of the item(s) and describe what was wrong. "
                            + "I'm connecting you to a support agent who can arrange a refund or replacement.");
            case CANCEL_ORDER -> cancel(ctx);
            case PAYMENT_REFUND -> payment(ctx);
            case DELIVERY_DELAY -> delay(ctx);
            case ORDER_STATUS -> status(ctx);
            case ACCOUNT_HELP -> BotReply.answer(account(ctx.role()), List.of(Q_RESOLVED, Q_AGENT, Q_MENU));
            case RESOLVED -> BotReply.resolve("Glad I could help! This chat is now marked as resolved. You can rate "
                    + "this chat, or just write again if you need anything else.", List.of());
            case GREETING -> greet(ctx);
            case MAIN_MENU -> BotReply.answer("Sure - what can I help you with?", mainMenu(ctx.role()));
            case UNKNOWN -> notUnderstood(ctx);
        };
    }

    // ---------------------------------------------------------------- intents

    private BotReply status(BotContext ctx) {
        Optional<OrderSnapshot> order = ctx.order().get();
        if (order.isEmpty()) {
            return noOrder(ctx);
        }
        OrderSnapshot o = order.get();
        String text = "Your " + kind(o) + " order " + o.orderNumber() + " is " + describe(o.status()) + ".";
        if ("OUT_FOR_DELIVERY".equals(o.status())) {
            text += " Open the order in the app to see the delivery partner's live location and ETA.";
        } else if ("PAYMENT_PENDING".equals(o.status())) {
            text += " Complete the payment from the order screen, otherwise the order is cancelled automatically.";
        }
        return BotReply.answer(text, List.of(Q_RESOLVED, QuickReply.of("It's delayed", DELIVERY_DELAY), Q_AGENT));
    }

    private BotReply delay(BotContext ctx) {
        Optional<OrderSnapshot> order = ctx.order().get();
        if (order.isEmpty()) {
            return noOrder(ctx);
        }
        OrderSnapshot o = order.get();
        if (o.finished()) {
            return BotReply.answer("Your " + kind(o) + " order " + o.orderNumber() + " is already "
                    + describe(o.status()) + ". If something is not right, an agent can look into it.",
                    List.of(Q_AGENT, Q_MENU));
        }
        return BotReply.answer("I'm sorry for the wait! Your " + kind(o) + " order " + o.orderNumber() + " is "
                + describe(o.status()) + ". You can follow it live in the app. If it's taking much longer than the "
                + "estimated time, a support agent can check with the store and the delivery partner.",
                List.of(Q_RESOLVED, Q_AGENT));
    }

    private BotReply cancel(BotContext ctx) {
        Optional<OrderSnapshot> order = ctx.order().get();
        if (order.isEmpty()) {
            return noOrder(ctx);
        }
        OrderSnapshot o = order.get();
        if (o.finished()) {
            return BotReply.answer("Order " + o.orderNumber() + " is already " + describe(o.status())
                    + " and can't be cancelled.", List.of(Q_AGENT, Q_MENU));
        }
        if (o.cancellable()) {
            String refund = "ONLINE".equals(o.paymentMethod()) && "PAID".equals(o.paymentStatus())
                    ? " Your online payment is refunded automatically to the original payment method (usually within "
                    + "5-7 working days)."
                    : "";
            return BotReply.answer("You can cancel order " + o.orderNumber() + " yourself: open Orders > "
                    + o.orderNumber() + " > Cancel order." + refund, List.of(Q_RESOLVED, Q_AGENT));
        }
        return BotReply.answer("Order " + o.orderNumber() + " is already " + describe(o.status())
                + ", so it can no longer be cancelled in the app. A support agent can check whether it can still be "
                + "stopped.", List.of(Q_AGENT, Q_MENU));
    }

    private BotReply payment(BotContext ctx) {
        if (ctx.role() == Role.DELIVERY_PERSON || ctx.role() == Role.DELIVERY_PARTNER
                || ctx.role() == Role.FOOD_VENDOR || ctx.role() == Role.FULFILMENT_CENTER) {
            return BotReply.answer("Your earnings and settlements are listed in the partner app under Earnings. "
                    + "For a missing or incorrect payout, a support agent can check the details with you.",
                    List.of(Q_AGENT, Q_RESOLVED));
        }
        StringBuilder text = new StringBuilder("Refunds for cancelled online orders are started automatically and "
                + "usually reach your original payment method within 5-7 working days. If money was debited but the "
                + "order failed, it is refunded automatically within the same time.");
        ctx.order().get().ifPresent(o -> {
            if ("REFUNDED".equals(o.paymentStatus())) {
                text.append(" Your order ").append(o.orderNumber()).append(" has already been refunded.");
            } else if ("REFUND_PENDING".equals(o.paymentStatus())) {
                text.append(" The refund for order ").append(o.orderNumber())
                        .append(" is being processed by our team.");
            } else if ("PAID".equals(o.paymentStatus())) {
                text.append(" Order ").append(o.orderNumber()).append(" is paid.");
            }
        });
        return BotReply.answer(text.toString(), List.of(Q_RESOLVED, Q_AGENT));
    }

    private BotReply noOrder(BotContext ctx) {
        if (ctx.role() != Role.CUSTOMER) {
            return BotReply.answer("I can't see order details for partner accounts. A support agent can help you "
                    + "with this order.", List.of(Q_AGENT, Q_MENU));
        }
        return BotReply.answer("I couldn't find any orders on your account yet. If you ordered with another account "
                + "or phone number, please sign in with it - or talk to an agent.", List.of(Q_AGENT, Q_MENU));
    }

    private BotReply notUnderstood(BotContext ctx) {
        int fallbacks = ctx.fallbackCount() + 1;
        if (fallbacks >= properties.maxBotFallbacks()) {
            if (properties.autoHandoffOnFallback()) {
                return BotReply.notUnderstood("I'm sorry, I couldn't understand that. Let me connect you to a "
                        + "support agent who can help.", List.of(), true);
            }
            List<QuickReply> replies = new ArrayList<>();
            replies.add(Q_AGENT);
            replies.addAll(mainMenu(ctx.role()));
            return BotReply.notUnderstood("I'm sorry, I still couldn't understand. Would you like to talk to a "
                    + "support agent?" + phoneHint(), replies.stream().distinct().toList(), false);
        }
        return BotReply.notUnderstood("Sorry, I didn't get that. Please pick one of the options below or describe "
                + "your issue in a few words.", mainMenu(ctx.role()), false);
    }

    // ---------------------------------------------------------------- helpers

    private Intent detect(BotContext ctx) {
        if (ctx.payload() != null && !ctx.payload().isBlank()) {
            try {
                return Intent.valueOf(ctx.payload().trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                // unknown payload: fall back to the text
            }
        }
        String text = ctx.text() == null ? "" : ctx.text().toLowerCase(Locale.ROOT).trim();
        if (text.isEmpty()) {
            // e.g. only an attachment was sent: photos are usually about item issues
            return ctx.category() == SupportCategory.ORDER_ISSUE ? Intent.ITEM_ISSUE : Intent.UNKNOWN;
        }
        for (Map.Entry<Intent, Pattern> rule : RULES) {
            if (rule.getValue().matcher(text).find()) {
                return rule.getKey();
            }
        }
        return Intent.UNKNOWN;
    }

    private static Map.Entry<Intent, Pattern> rule(Intent intent, String alternatives) {
        return Map.entry(intent, Pattern.compile("\\b(" + alternatives + ")\\b"));
    }

    private List<QuickReply> mainMenu(Role role) {
        if (role == Role.CUSTOMER) {
            return List.of(QuickReply.of("Track my order", ORDER_STATUS),
                    QuickReply.of("Cancel an order", CANCEL_ORDER),
                    QuickReply.of("Payment / refund", PAYMENT_REFUND),
                    QuickReply.of("Missing or wrong item", ITEM_ISSUE),
                    Q_AGENT);
        }
        return List.of(QuickReply.of("Account / documents", ACCOUNT_HELP),
                QuickReply.of("Payouts", PAYMENT_REFUND),
                Q_AGENT);
    }

    private static String intro(Role role) {
        return role == Role.CUSTOMER
                ? "I can help with your orders, deliveries, payments and refunds."
                : "I can help with your partner account, documents and payouts.";
    }

    private static String account(Role role) {
        if (role == Role.CUSTOMER) {
            return "You can update your name, email and saved addresses under Profile in the app. Forgot your "
                    + "password? Use 'Forgot password' on the sign-in screen. For anything else, an agent can help.";
        }
        return "Your onboarding status and documents are shown in the partner app under Profile. Once all documents "
                + "are verified an administrator activates the account. For anything else, an agent can help.";
    }

    private String phoneHint() {
        String phone = properties.supportPhone();
        return phone == null || phone.isBlank() ? "" : " For urgent issues you can also call us at " + phone + ".";
    }

    private static String describe(String status) {
        return STATUS_TEXT.getOrDefault(status, status.toLowerCase(Locale.ROOT).replace('_', ' '));
    }

    private static String kind(OrderSnapshot o) {
        return o.type() == OrderType.FOOD ? "food" : "grocery";
    }

    private static String firstName(String name) {
        if (name == null || name.isBlank()) {
            return "there";
        }
        String trimmed = name.trim();
        int space = trimmed.indexOf(' ');
        return space > 0 ? trimmed.substring(0, space) : trimmed;
    }
}

