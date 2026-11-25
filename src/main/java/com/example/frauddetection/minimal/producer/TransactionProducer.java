package com.example.frauddetection.minimal.producer;

import com.example.frauddetection.minimal.data.TransactionGenerator;
import com.example.frauddetection.minimal.domain.LabeledTransaction;
import com.example.frauddetection.minimal.domain.Transaction;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Properties;
import java.util.Random;
import java.util.logging.Logger;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;

/**
 * Pretends to be a payment system: sends generated transactions to Kafka at
 * irregular intervals.
 */
public class TransactionProducer {

    private static final Logger log = Logger.getLogger(TransactionProducer.class.getName());

    static final String TOPIC = "transactions";

    /**
     * A different seed than the training data, so the live stream contains new
     * transactions.
     */
    static final long SEED = 7;

    /**
     * Sends transactions until the program is stopped.
     */
    public static void main(String[] args) throws Exception {
        Properties config = new Properties();
        config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:9092");
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());

        ObjectMapper json = new ObjectMapper();
        TransactionGenerator generator = new TransactionGenerator(SEED);
        Random random = new Random(SEED);

        try (KafkaProducer<String, String> producer = new KafkaProducer<>(config)) {
            while (true) {
                LabeledTransaction example = generator.next();
                Transaction transaction = example.transaction();
                String value = json.writeValueAsString(transaction);

                // key = transaction ID (decides the partition), value = the transaction as JSON
                producer.send(new ProducerRecord<>(TOPIC, transaction.transactionId(), value));
                log.info("sent " + transaction.transactionId()
                        + (example.fraud() ? " <- generated as fraud" : ""));

                // irregular pauses, like real payments: 0.1 to 1 second
                Thread.sleep(random.nextInt(100, 1000));
            }
        }
    }
}