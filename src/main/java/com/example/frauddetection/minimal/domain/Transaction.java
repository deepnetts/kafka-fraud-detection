package com.example.frauddetection.minimal.domain;

/**
 * One card payment, as it arrives on the "transactions" topic. The fields use
 * wrapper types, so a field missing in the JSON becomes null instead of a
 * silent 0 or false.
 */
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
        Boolean foreign) {

    /**
     * Returns true when at least one field is missing, so the model cannot
     * score this transaction.
     */
    public boolean hasMissingFields() {
        return transactionId == null
                || amount == null
                || customerAvgAmount == null
                || hourOfDay == null
                || distanceFromHomeKm == null
                || transactionsLast24h == null
                || failedAttemptsLast24h == null
                || online == null
                || newDevice == null
                || foreign == null;
    }
}