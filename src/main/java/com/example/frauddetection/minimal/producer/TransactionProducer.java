package com.example.frauddetection.minimal.producer;

import com.example.frauddetection.minimal.data.TransactionGenerator;
import com.example.frauddetection.minimal.domain.LabeledTransaction;
import com.example.frauddetection.minimal.domain.Transaction;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import java.util.Properties;
import java.util.Random;
import java.util.logging.Logger;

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
                LabeledTransaction example = generator.next();   ///vreme, distribucija broja transakcija u odnosu na vreme
                Transaction transaction = example.transaction();
                String value = json.writeValueAsString(transaction);
                
                producer.send(new ProducerRecord<>(TOPIC, transaction.transactionId(), value));
                log.info("sent " + transaction.transactionId()
                            + (example.fraud() ? " <- generated as fraud" : ""));

                Thread.sleep(random.nextInt(100, 1000));
            }

        }
    }
}
