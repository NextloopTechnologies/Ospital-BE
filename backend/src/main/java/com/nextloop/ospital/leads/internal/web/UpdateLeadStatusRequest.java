package com.nextloop.ospital.leads.internal.web;

import com.nextloop.ospital.leads.internal.persistence.LeadStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateLeadStatusRequest(
    @NotNull(
            message =
                "status must be one of the following values: NEW, CONTACTED, CONVERTED, CLOSED")
        LeadStatus status) {}
