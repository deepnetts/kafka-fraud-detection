package com.example.frauddetection.minimal.model;

import com.example.frauddetection.minimal.domain.FraudScore;
import com.example.frauddetection.minimal.domain.Transaction;
import com.example.frauddetection.minimal.features.TensorEncoder;
import com.example.frauddetection.minimal.features.TransactionEncoder;
import deepnetts.net.FeedForwardNetwork;
import deepnetts.tensor.Tensor1D;
import java.io.IOException;

/**
 * A trained fraud network, loaded from a file, that scores transactions. The
 * training happens in FraudModelTrainer. A network keeps intermediate results
 * in its layers, so call predict from one thread at a time.
 */
public class FraudModel {

    /**
     * The file the trained network is saved to and loaded from, in the
     * project folder.
     */
    public static final String MODEL_FILE = "fraud-model.dnet";

    /**
     * A transaction is flagged when its fraud score is at least this high.
     */
    private static final double THRESHOLD = 0.5;

    /**
     * Position of the fraud output: the network answers [legitimate, fraud].
     */
    private static final int FRAUD = 1;

    private final FeedForwardNetwork network;
    private final TensorEncoder<Transaction, Tensor1D> encoder = new TransactionEncoder();

    /**
     * Loads a trained network, including the scaler it was trained with.
     */
    public FraudModel(String modelFile) throws IOException, ClassNotFoundException {
        // load is static: there is no network object yet, load creates it from the file
        this.network = FeedForwardNetwork.load(modelFile, FeedForwardNetwork.class);
    }

    /**
     * Scores one transaction. The network scales the inputs itself, with the
     * scaler saved in the model file.
     */
    public FraudScore predict(Transaction transaction) {
        Tensor1D input = encoder.encodeToTensor(transaction);
        float score = network.predict(input).getValues()[FRAUD];
        boolean flagged = score >= THRESHOLD;
        return new FraudScore(transaction.transactionId(), score, flagged);
    }
}