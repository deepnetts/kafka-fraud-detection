package com.example.frauddetection.minimal.domain;

/**
 * The result of evaluating a transaction for fraud.
 */
public record FraudScore (
        String transactionId,
        float fraudScore,
        boolean flagged
        ){}
