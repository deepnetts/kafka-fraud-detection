package com.example.frauddetection.minimal.model;

import com.example.frauddetection.minimal.data.TransactionGenerator;
import com.example.frauddetection.minimal.domain.FraudScore;
import com.example.frauddetection.minimal.domain.LabeledTransaction;
import com.example.frauddetection.minimal.domain.Transaction;
import com.example.frauddetection.minimal.features.TensorEncoder;
import com.example.frauddetection.minimal.features.TransactionEncoder;
import deepnetts.core.DeepNetts;
import deepnetts.data.DataSetItem;
import deepnetts.data.MLDataItem;
import deepnetts.data.TabularDataSet;
import deepnetts.data.norm.Standardizer;
import deepnetts.net.FeedForwardNetwork;
import deepnetts.net.layers.activation.ActivationType;
import deepnetts.net.loss.LossType;
import deepnetts.net.train.opt.OptimizerType;
import deepnetts.tensor.Tensor1D;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Generates data, trains the fraud network, saves it and evaluates the saved
 * model on examples it has never seen.
 */
public class FraudModelTrainer {

    /**
     * Number of generated examples for training and testing.
     */
    static final int EXAMPLES = 10_000;

    /**
     * The same seed always generates the same examples and the same starting
     * weights, so every run gives the same results.
     */
    static final long SEED = 42;

    /**
     * Number of inputs: one per feature.
     */
    static final int INPUTS = TransactionEncoder.FEATURE_NAMES.size();

    /**
     * Turns a transaction into the network's 9 inputs.
     */
    private final TensorEncoder<Transaction, Tensor1D> encoder = new TransactionEncoder();

    /**
     * Creates a trainer and runs it.
     */
    public static void main(String[] args) throws Exception {
        // the network is small, so one thread trains faster than several threads coordinating
        DeepNetts.getInstance().setMaxThreads(1);

        FraudModelTrainer trainer = new FraudModelTrainer();
        trainer.run();
    }

    /**
     * Generates data, trains the network, saves it, loads it back and tests it.
     */
    void run() throws Exception {
        List<LabeledTransaction> all = new TransactionGenerator(SEED).generate(EXAMPLES);
        int cut = all.size() * 3 / 4;
        List<LabeledTransaction> trainingExamples = all.subList(0, cut);
        List<LabeledTransaction> testExamples = all.subList(cut, all.size());

        System.out.println("train: " + trainingExamples.size() + " examples, " + countFraud(trainingExamples) + " fraud");
        System.out.println("test:  " + testExamples.size() + " examples, " + countFraud(testExamples) + " fraud");

        FeedForwardNetwork network = train(trainingExamples);
        System.out.println("training finished");

        // save is not static: it saves this network, including its scaler
        network.save(FraudModel.MODEL_FILE);
        System.out.println("saved to " + FraudModel.MODEL_FILE);

        FraudModel model = new FraudModel(FraudModel.MODEL_FILE);
        evaluate(model, testExamples);
    }

    /**
     * Encodes each example and turns its label into the two outputs the
     * network learns.
     */
    TabularDataSet<MLDataItem> toDataSet(List<LabeledTransaction> examples) {
        TabularDataSet<MLDataItem> data = new TabularDataSet<>(INPUTS, 2);

        // Deep Netts needs a name for every column: the 9 inputs, then the 2 outputs
        List<String> columns = new ArrayList<>(TransactionEncoder.FEATURE_NAMES);
        columns.add("legitimate");
        columns.add("fraud");
        data.setColumnNames(columns.toArray(new String[0]));

        for (LabeledTransaction example : examples) {
            Tensor1D input = encoder.encodeToTensor(example.transaction());
            Tensor1D target;
            if (example.fraud()) {
                target = new Tensor1D(0f, 1f);
            } else {
                target = new Tensor1D(1f, 0f);
            }
            data.add(new DataSetItem(input, target));
        }
        return data;
    }

    /**
     * Scales the inputs and trains a network with 9 inputs, 16 hidden neurons
     * and 2 outputs.
     */
    FeedForwardNetwork train(List<LabeledTransaction> examples) {
        TabularDataSet<MLDataItem> trainingSet = toDataSet(examples);

        // each input column gets average 0 and standard deviation 1, measured on the training data only
        Standardizer scaler = new Standardizer(trainingSet);
        scaler.apply(trainingSet);

        FeedForwardNetwork network = FeedForwardNetwork.builder()
                .addInputLayer(INPUTS)
                .addFullyConnectedLayer(16, ActivationType.RELU)
                .addOutputLayer(2, ActivationType.SOFTMAX)
                .lossFunction(LossType.CROSS_ENTROPY)
                .randomSeed(SEED)
                .build();

        network.getTrainer()
                .setOptimizer(OptimizerType.ADAM)
                .setLearningRate(0.001f)
                .setStopEpochs(30)        // stop after at most 30 passes over the data...
                .setStopError(0.01f);     // ...or earlier, once the error is this small

        network.train(trainingSet);

        // from now on the network scales every new input itself, in the same way
        network.setNormalizer(scaler);
        return network;
    }

    /**
     * Tests the saved model on examples it has never seen and prints how well
     * it catches fraud.
     */
    void evaluate(FraudModel model, List<LabeledTransaction> examples) {
        int truePositives = 0;
        int falsePositives = 0;
        int falseNegatives = 0;
        int trueNegatives = 0;

        for (LabeledTransaction example : examples) {
            FraudScore result = model.predict(example.transaction());
            boolean flagged = result.flagged();
            boolean fraud = example.fraud();
            if (flagged && fraud) {
                truePositives++;
            } else if (flagged && !fraud) {
                falsePositives++;
            } else if (!flagged && fraud) {
                falseNegatives++;
            } else {
                trueNegatives++;
            }
        }

        double recall = (double) truePositives / (truePositives + falseNegatives);
        double precision = (double) truePositives / (truePositives + falsePositives);

        System.out.println("                   flagged   not flagged");
        System.out.printf("really fraud       %7d   %11d%n", truePositives, falseNegatives);
        System.out.printf("really legitimate  %7d   %11d%n", falsePositives, trueNegatives);
        System.out.printf(Locale.ROOT, "recall:    %.2f  (share of frauds we caught)%n", recall);
        System.out.printf(Locale.ROOT, "precision: %.2f  (share of alarms that were real fraud)%n", precision);
    }

    /**
     * Counts the fraud examples in a list.
     */
    private int countFraud(List<LabeledTransaction> examples) {
        int counter = 0;
        for (LabeledTransaction example : examples) {
            if (example.fraud()) {
                counter++;
            }
        }
        return counter;
    }
}