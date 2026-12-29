package com.delivery.support;

import com.delivery.payment.gateway.PaymentGateway;
import com.delivery.storage.service.MediaStorage;
import com.delivery.verification.client.Msg91OtpClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Live support chat: chatbot first, hand-over to a human agent, replies, read receipts, resolve and rating. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SupportChatIntegrationTest {

    private static final String PASSWORD = "Str0ngPassw0rd";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private Msg91OtpClient msg91;

    @MockBean
    private MediaStorage mediaStorage;

    @MockBean
    private PaymentGateway gateway;

    @Test
    void chatbotHandsOverToHumanAgentWhoResolvesTheChat() throws Exception {
        String customer = register("chat-customer");
        String agent = registerAgent();

        // client config for web / Android / iOS
        call(get("/v1/support/config"), customer, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.webSocketPath").value("/api/ws"))
                .andExpect(jsonPath("$.subscriptions.events").value("/user/queue/support"));

        // start: the bot greets with quick replies
        JsonNode started = json(call(post("/v1/support/conversations"), customer,
                Map.of("channel", "ANDROID", "category", "ORDER_ISSUE", "subject", "Order help"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.conversation.status").value("BOT"))
                .andExpect(jsonPath("$.conversation.channel").value("ANDROID"))
                .andExpect(jsonPath("$.messages[0].senderType").value("BOT"))
                .andExpect(jsonPath("$.messages[0].quickReplies[0].payload").value("ORDER_STATUS")));
        String conversationId = started.get("conversation").get("id").asText();

        // tapping a quick reply: the bot answers from the (empty) order history
        call(post("/v1/support/conversations/" + conversationId + "/messages"), customer,
                Map.of("quickReplyPayload", "ORDER_STATUS"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.messages[0].senderType").value("USER"))
                .andExpect(jsonPath("$.messages[0].body").value("Track my order"))
                .andExpect(jsonPath("$.messages[1].senderType").value("BOT"))
                .andExpect(jsonPath("$.messages[1].body", startsWith("I couldn't find any orders")))
                .andExpect(jsonPath("$.conversation.status").value("BOT"));

        // empty message is rejected
        call(post("/v1/support/conversations/" + conversationId + "/messages"), customer, Map.of())
                .andExpect(status().isBadRequest());

        // agent goes online; the user asks for a human -> assigned immediately
        call(put("/v1/support/agent/me/status"), agent, Map.of("availability", "ONLINE", "maxConcurrentChats", 3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availability").value("ONLINE"));
        call(post("/v1/support/conversations/" + conversationId + "/messages"), customer,
                Map.of("body", "I want to talk to an agent"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.conversation.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.conversation.agent.name").value("Asha"))
                .andExpect(jsonPath("$.conversation.agent.userId").doesNotExist());

        // agent sees it in MINE with unread user messages and replies
        call(get("/v1/support/agent/conversations?scope=MINE"), agent, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", hasItem(conversationId)));
        call(post("/v1/support/agent/conversations/" + conversationId + "/messages"), agent,
                Map.of("body", "Hi Priya, how can I help?", "clientMessageId", "a-1"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.messages[0].senderType").value("AGENT"))
                .andExpect(jsonPath("$.messages[0].senderName").value("Asha"));

        // the customer catches up and sees the unread agent reply
        JsonNode detail = json(call(get("/v1/support/conversations/" + conversationId), customer, null)
                .andExpect(status().isOk()));
        assertTrue(detail.get("conversation").get("unreadCount").asInt() >= 1);
        long lastId = detail.get("conversation").get("lastMessageId").asLong();
        call(post("/v1/support/conversations/" + conversationId + "/read"), customer, Map.of())
                .andExpect(jsonPath("$.unreadCount").value(0));

        // idempotent send with clientMessageId
        long first = json(call(post("/v1/support/conversations/" + conversationId + "/messages"), customer,
                Map.of("body", "My order was late", "clientMessageId", "c-1"))).get("messages").get(0).get("id").asLong();
        long retry = json(call(post("/v1/support/conversations/" + conversationId + "/messages"), customer,
                Map.of("body", "My order was late", "clientMessageId", "c-1"))).get("messages").get(0).get("id").asLong();
        assertEquals(first, retry);
        call(get("/v1/support/conversations/" + conversationId + "/messages?afterId=" + lastId), customer, null)
                .andExpect(jsonPath("$.length()").value(1));

        // privacy: other users and non-agents
        String stranger = register("chat-stranger");
        call(get("/v1/support/conversations/" + conversationId), stranger, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SUPPORT_CONVERSATION_NOT_FOUND"));
        call(get("/v1/support/agent/conversations"), stranger, null).andExpect(status().isForbidden());

        // cannot rate an open chat; agent resolves; the customer rates
        call(post("/v1/support/conversations/" + conversationId + "/rating"), customer, Map.of("rating", 5))
                .andExpect(status().isConflict());
        call(post("/v1/support/agent/conversations/" + conversationId + "/resolve"), agent, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
        call(post("/v1/support/conversations/" + conversationId + "/rating"), customer,
                Map.of("rating", 5, "comment", "Quick help"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(5))
                .andExpect(jsonPath("$.canRate").value(false));

        // closing is final
        call(post("/v1/support/conversations/" + conversationId + "/close"), customer, null)
                .andExpect(jsonPath("$.status").value("CLOSED"));
        call(post("/v1/support/conversations/" + conversationId + "/messages"), customer, Map.of("body", "hello"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SUPPORT_CONVERSATION_CLOSED"));

        // admin dashboard
        call(get("/v1/admin/support/stats"), login("admin@test.local", "AdminPassword123"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onlineAgents").isNumber());

        call(put("/v1/support/agent/me/status"), agent, Map.of("availability", "OFFLINE"))
                .andExpect(jsonPath("$.availability").value("OFFLINE"));
    }

    @Test
    void requestAgentQueuesWhenNoAgentIsOnlineAndAgentCanClaim() throws Exception {
        String customer = register("queue-customer");
        String agent = registerAgent();
        call(put("/v1/support/agent/me/status"), agent, Map.of("availability", "AWAY"))
                .andExpect(status().isOk());

        String conversationId = json(call(post("/v1/support/conversations"), customer,
                Map.of("message", "My payment was debited twice", "requestAgent", true))
                .andExpect(status().isCreated())).get("conversation").get("id").asText();
        call(get("/v1/support/agent/conversations?scope=QUEUE"), agent, null)
                .andExpect(jsonPath("$.content[*].id", hasItem(conversationId)));

        call(post("/v1/support/agent/conversations/" + conversationId + "/claim"), agent, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.requester.email", startsWith("queue-customer")));
        call(post("/v1/support/agent/conversations/" + conversationId + "/close"), agent, null)
                .andExpect(jsonPath("$.status").value("CLOSED"));
    }

    // ---------------------------------------------------------------- helpers

    private String registerAgent() throws Exception {
        String email = "agent-" + UUID.randomUUID() + "@example.com";
        register(email, "Asha Nair");
        jdbc.update("update users set role = 'SUPPORT_AGENT' where email = ?", email);
        return login(email, PASSWORD);
    }

    private String register(String prefix) throws Exception {
        String email = prefix + "-" + UUID.randomUUID() + "@example.com";
        return register(email, "Priya Sharma");
    }

    private String register(String email, String name) throws Exception {
        return json(mvc.perform(post("/v1/auth/register")
                        .header("X-Client-Type", "ANDROID")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("fullName", name, "email", email,
                                "password", PASSWORD))))
                .andExpect(status().isCreated())).get("accessToken").asText();
    }

    private String login(String email, String password) throws Exception {
        return json(mvc.perform(post("/v1/auth/login")
                        .header("X-Client-Type", "IOS")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("identifier", email, "password", password))))
                .andExpect(status().isOk())).get("accessToken").asText();
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        return mvc.perform(request);
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}

