package com.example.frauddetection.minimal.data;

import com.example.frauddetection.minimal.domain.LabeledTransaction;
import com.example.frauddetection.minimal.domain.Transaction;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Generates random card transactions. About 3% are fraud, and fraud follows different
 * distributions than legitimate payments, with some overlap.
 */
public class TransactionGenerator {

    /** Share of generated transactions that are fraud. */
    static final double FRAUD_RATE = 0.03;

    private final Random random;
    private long counter = 0;

    /** The same seed always produces the same transactions. */
    public TransactionGenerator(long seed) {
        this.random = new Random(seed);
    }

    /** One random transaction with its true outcome. */
    public LabeledTransaction next() {
        boolean fraud = chance(FRAUD_RATE);
        Transaction transaction = fraud ? fraudulent() : legitimate();
        return new LabeledTransaction(transaction, fraud);
    }

    /** Many transactions at once, for training and testing. */
    public List<LabeledTransaction> generate(int count) {
        List<LabeledTransaction> transactions = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            transactions.add(next());
        }
        return transactions;
    }

    private Transaction legitimate() {
        double average = between(20.0, 150.0);
        return new Transaction(
                nextId(),
                average * between(0.3, 2.0),                                        // amount: close to the usual
                average,                                                            // customerAvgAmount
                chance(0.95) ? between(7, 22) : between(0, 6),                      // hourOfDay: mostly daytime
                chance(0.8) ? between(0.0, 20.0) : between(20.0, 500.0),            // distanceFromHomeKm: mostly near home
                between(0, 5),                                                      // transactionsLast24h: a few payments
                chance(0.9) ? 0 : 1,                                                // failedAttemptsLast24h: rarely a mistyped PIN
                chance(0.3),                                                        // online
                chance(0.05),                                                       // newDevice: a new phone is rare
                chance(0.08)                                                        // foreign: trips, foreign shops
        );
    }

    private Transaction fraudulent() {
        double average = between(20.0, 150.0);
        return new Transaction(
                nextId(),
                average * (chance(0.70) ? between(3.0, 20.0) : between(0.3, 2.0)),  // amount: often far above the usual
                average,                                                            // customerAvgAmount: the real owner's history
                chance(0.6) ? between(0, 5) : between(0, 23),                       // hourOfDay: often at night
                chance(0.5) ? between(100.0, 3000.0) : between(0.0, 50.0),          // distanceFromHomeKm: often far away
                between(3, 15),                                                     // transactionsLast24h: many payments
                chance(0.6) ? between(1, 4) : 0,                                    // failedAttemptsLast24h: guessing, testing the card
                chance(0.75),                                                       // online: easier with only the card number
                chance(0.7),                                                        // newDevice: usually the thief's own device
                chance(0.35)                                                        // foreign
        );
    }

    private String nextId() {
        counter++;
        return "tx-" + counter;
    }

    /** True with the given probability, e.g. 0.30 → true in 30% of cases. */
    private boolean chance(double probability) {
        return random.nextDouble() < probability;
    }

    /** A random decimal number between min and max. */
    private double between(double min, double max) {
        return min + random.nextDouble() * (max - min);
    }

    /** A random whole number from min to max, both included. */
    private int between(int min, int max) {
        return min + random.nextInt(max - min + 1);
    }

    /** Prints one transaction, one feature per line. */
    private static void print(LabeledTransaction example) {
        Transaction t = example.transaction();
        System.out.println("transactionId:          " + t.transactionId());
        System.out.printf("amount:                 %.2f EUR%n", t.amount());
        System.out.printf("customerAvgAmount:      %.2f EUR%n", t.customerAvgAmount());
        System.out.println("hourOfDay:              " + t.hourOfDay());
        System.out.printf("distanceFromHomeKm:     %.1f km%n", t.distanceFromHomeKm());
        System.out.println("transactionsLast24h:    " + t.transactionsLast24h());
        System.out.println("failedAttemptsLast24h:  " + t.failedAttemptsLast24h());
        System.out.println("online:                 " + t.online());
        System.out.println("newDevice:              " + t.newDevice());
        System.out.println("foreign:                " + t.foreign());
        System.out.println("FRAUD:                  " + example.fraud());
        System.out.println();
    }
    
        /** Temporary: show a generated transaction as JSON. */
    public static void main(String[] args) throws Exception {
        ObjectMapper json = new ObjectMapper();
        TransactionGenerator generator = new TransactionGenerator(42);
        for (int i = 0; i < 3; i++) {
            Transaction transaction = generator.next().transaction();
            System.out.println(json.writeValueAsString(transaction));
        }
    }
}