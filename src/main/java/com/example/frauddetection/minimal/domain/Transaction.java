package com.example.frauddetection.minimal.domain;

/** One card payment, as it arrives on the "transactions" topic. */
public record Transaction(
        String transactionId,
        Double amount,
        Double customerAvgAmount,
        Integer hourOfDay,
        Double distanceFromHomeKm,
        Integer transactionsLast24h,
        Integer failedAttemptsLast24h,
        Boolean online,
        Boolean newDevice,
        Boolean foreign) {}
