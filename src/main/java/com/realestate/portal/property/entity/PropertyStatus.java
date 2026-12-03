package com.realestate.portal.property.entity;

/**
 * Property lifecycle states for Member 2 integration.
 * Only APPROVED properties accept investments.
 */
public enum PropertyStatus {
    DRAFT,
    PENDING_APPROVAL,
    APPROVED,
    REJECTED,
    SOLD
}
