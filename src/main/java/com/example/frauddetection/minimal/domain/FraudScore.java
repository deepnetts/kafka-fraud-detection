package com.example.frauddetection.minimal.domain;

/**
 * The model's verdict for one transaction, as it is sent to the
 * "fraud-scores" topic.
 *
 * @param transactionId the transaction this verdict belongs to
 * @param fraudScore the network's fraud output, from 0 to 1
 * @param flagged true when the score reaches the model's threshold
 */
public record FraudScore(String transactionId, float fraudScore, boolean flagged) {
}