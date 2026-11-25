package com.example.frauddetection.minimal.features;

import com.example.frauddetection.minimal.domain.Transaction;
import deepnetts.tensor.Tensor1D;
import java.util.List;

/**
 * Turns a transaction into the nine inputs of the fraud network, in the order
 * of FEATURE_NAMES. Amounts and the distance use a log scale, so very large
 * values stay in a range the network has seen.
 */
public class TransactionEncoder implements TensorEncoder<Transaction, Tensor1D> {

    /**
     * The network's inputs, in tensor order.
     */
    public static final List<String> FEATURE_NAMES = List.of("logAmount", "logCustomerAvgAmount", "hourOfDay",
            "logDistanceFromHomeKm", "transactionsLast24h", "failedAttemptsLast24h", "online", "newDevice", "foreign");

    @Override
    public Tensor1D encodeToTensor(Transaction t) {
        return new Tensor1D(
                log(t.amount()),
                log(t.customerAvgAmount()),
                t.hourOfDay(),
                log(t.distanceFromHomeKm()),
                t.transactionsLast24h(),
                t.failedAttemptsLast24h(),
                t.online() ? 1 : 0,
                t.newDevice() ? 1 : 0,
                t.foreign() ? 1 : 0);
    }

    /**
     * log(1 + value): grows slowly, so 100 and 100,000 end up close enough
     * for the network.
     */
    private static float log(double value) {
        return (float) Math.log1p(value);
    }
}