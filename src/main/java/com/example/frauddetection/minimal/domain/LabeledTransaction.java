package com.example.frauddetection.minimal.domain;

/**
 * A transaction with its known outcome, used to train and evaluate the model.
 */
public record LabeledTransaction(Transaction transaction, boolean fraud) {
}