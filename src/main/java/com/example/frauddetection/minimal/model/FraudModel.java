package com.example.frauddetection.minimal.model;

import com.example.frauddetection.minimal.data.TransactionGenerator;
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
import deepnetts.util.FileIO;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The machine learning workflow: generate data, train, evaluate, save, load and
 * predict.
 */
public class FraudModel {

    /**
     * Number of generated examples for training and testing.
     */
    static final int EXAMPLES = 10_000;

    /**
     * The same seed always generates the same examples, so everyone gets the
     * same results.
     */
    static final long SEED = 42;

    /**
     * Turns a transaction into the network's 9 inputs.
     */
    static final TensorEncoder<Transaction, Tensor1D> ENCODER = new TransactionEncoder();

    /**
     * Number of inputs: one per feature.
     */
    static final int INPUTS = TransactionEncoder.FEATURE_NAMES.size();

    /**
     * Position of the fraud output: the network answers [legitimate, fraud].
     */
    static final int FRAUD = 1;

    /**
     * A transaction is flagged when its fraud score is at least this high.
     */
    public static final double THRESHOLD = 0.5;

    /**
     * The file the trained network is saved to, in the project folder.
     */
    static final String MODEL_FILE = "fraud-model.dnet";

    /**
     * Generates the data, trains the network, saves it, loads it back and tests
     * it.
     */
    public static void main(String[] args) throws Exception {
        // the network is tiny, so one thread trains much faster than several threads coordinating
        DeepNetts.getInstance().setMaxThreads(1);

        List<LabeledTransaction> all = new TransactionGenerator(SEED).generate(EXAMPLES);
        int cut = all.size() * 3 / 4;
        List<LabeledTransaction> trainingExamples = all.subList(0, cut);
        List<LabeledTransaction> testExamples = all.subList(cut, all.size());

        System.out.println("train: " + trainingExamples.size() + " examples, " + countFraud(trainingExamples) + " fraud");
        System.out.println("test:  " + testExamples.size() + " examples, " + countFraud(testExamples) + " fraud");

        FeedForwardNetwork network = train(trainingExamples);
        System.out.println("training finished");

        save(network);
        System.out.println("saved to " + MODEL_FILE);

        FeedForwardNetwork loaded = load();
        evaluate(loaded, testExamples);
    }

    /**
     * Encodes each example and turns its label into the two outputs the network
     * learns.
     */
    static TabularDataSet<MLDataItem> toDataSet(List<LabeledTransaction> examples) {
        TabularDataSet<MLDataItem> data = new TabularDataSet<>(INPUTS, 2);

        // Deep Netts needs a name for every column: the 9 inputs, then the 2 outputs
        List<String> columns = new ArrayList<>(TransactionEncoder.FEATURE_NAMES);
        columns.add("legitimate");
        columns.add("fraud");
        data.setColumnNames(columns.toArray(new String[0]));

        for (LabeledTransaction example : examples) {
            Tensor1D input = ENCODER.encodeToTensor(example.transaction());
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
     * Scales the inputs, then trains a network with 9 inputs, 16 hidden neurons
     * and 2 outputs.
     */
    static FeedForwardNetwork train(List<LabeledTransaction> examples) {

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
                .setStopEpochs(30) // stop after at most 30 passes over the data...
                .setStopError(0.01f);     // ...or earlier, once the error is this small

        network.train(trainingSet);

        // from now on the network scales every new input itself, in the same way
        network.setNormalizer(scaler);
        return network;
    }

    /**
     * Saves the trained network, including its scaler, to MODEL_FILE.
     */
    static void save(FeedForwardNetwork network) throws IOException {
        FileIO.writeToFile(network, MODEL_FILE);
    }

    /**
     * Loads a saved network, including its scaler.
     */
    public static FeedForwardNetwork load() throws IOException, ClassNotFoundException {
        return FileIO.createFromFile(MODEL_FILE, FeedForwardNetwork.class);
    }

    /**
     * Returns the network's fraud score for one transaction, from 0 to 1.
     */
    public static float fraudScore(FeedForwardNetwork network, Transaction transaction) {
        Tensor1D input = ENCODER.encodeToTensor(transaction);
        // the network scales the input itself (setNormalizer) and answers [legitimate, fraud]
        return network.predict(input).getValues()[FRAUD];
    }

    /**
     * Tests the network on examples it has never seen and prints how well it
     * catches fraud.
     */
    static void evaluate(FeedForwardNetwork network, List<LabeledTransaction> examples) {
        int truePositives = 0;
        int falsePositives = 0;
        int falseNegatives = 0;
        int trueNegatives = 0;

        for (LabeledTransaction example : examples) {
            boolean flagged = fraudScore(network, example.transaction()) >= THRESHOLD;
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
    static int countFraud(List<LabeledTransaction> examples) {
        int counter = 0;
        for (LabeledTransaction example : examples) {
            if (example.fraud()) {
                counter++;
            }
        }
        return counter;
    }
}
