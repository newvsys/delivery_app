package com.delivery.support.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.support.dto.SupportStatsResponse;
import com.delivery.support.service.SupportAgentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Support desk overview for administrators. Grant the SUPPORT_AGENT role with
 * {@code PATCH /v1/admin/users/{userId}/role}.
 */
@RestController
@RequestMapping("/v1/admin/support")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Admin support desk", description = "Support chat statistics")
public class AdminSupportController {

    private final SupportAgentService agentService;

    @Operation(summary = "Conversations by status, queue length, online agents and satisfaction rating")
    @GetMapping("/stats")
    public SupportStatsResponse stats() {
        return agentService.stats();
    }
}

