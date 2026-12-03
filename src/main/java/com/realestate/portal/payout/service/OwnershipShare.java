package com.realestate.portal.payout.service;

/** One investor's persisted units in a property. Built from Member 3's Holding rows, never from client input. */
public record OwnershipShare(Long investorId, long units) {
}
