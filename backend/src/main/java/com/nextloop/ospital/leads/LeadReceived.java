package com.nextloop.ospital.leads;

import java.util.UUID;

/**
 * Published when a website enquiry is stored. The notifications module listens and tells the admins
 * (inside the same transaction, as the PoC did).
 */
public record LeadReceived(UUID leadId, String name, String hospital, String phone) {}
