package com.example.frauddetection.minimal.scoring;

import com.example.frauddetection.minimal.domain.FraudScore;
import com.example.frauddetection.minimal.domain.Transaction;
import com.example.frauddetection.minimal.model.FraudModel;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import deepnetts.core.DeepNetts;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.logging.Logger;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;

/**
 * Reads transactions from the "transactions" topic, scores each one with the
 * trained model and sends the result to the "fraud-scores" topic.
 */
public class FraudScoringService {

    private static final Logger log = Logger.getLogger(FraudScoringService.class.getName());

    static final String INPUT_TOPIC = "transactions";
    static final String OUTPUT_TOPIC = "fraud-scores";

    /**
     * Kafka remembers for each group how far it has read, so a restarted
     * service continues where it stopped.
     */
    static final String GROUP_ID = "fraud-scoring-service";

    /**
     * Scores transactions until the program is stopped.
     */
    public static void main(String[] args) throws Exception {

        DeepNetts.getInstance().setMaxThreads(1);

        Properties consumerConfig = new Properties();
        consumerConfig.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:9092");
        consumerConfig.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        consumerConfig.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        consumerConfig.put(ConsumerConfig.GROUP_ID_CONFIG, GROUP_ID);
        // on the very first start, when the group has no position yet, read the topic from the beginning
        consumerConfig.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");

        Properties producerConfig = new Properties();
        producerConfig.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:9092");
        producerConfig.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        producerConfig.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());

        ObjectMapper json = new ObjectMapper();
        FraudModel model = new FraudModel(FraudModel.MODEL_FILE);
        log.info("loaded the fraud model from " + FraudModel.MODEL_FILE);

        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(consumerConfig); KafkaProducer<String, String> producer = new KafkaProducer<>(producerConfig)) {
            consumer.subscribe(List.of(INPUT_TOPIC));
            log.info("fraud scoring service started, wai"
                    + "ting for transactions");

            while (true) {
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(1000));
                for (ConsumerRecord<String, String> record : records) {
                    String position = "partition " + record.partition() + ", offset " + record.offset();

                    Transaction transaction;
                    try {
                        transaction = json.readValue(record.value(), Transaction.class);
                    } catch (JsonProcessingException | IllegalArgumentException e) {
                        // not valid JSON, or a message without a value
                        log.warning("skipping unreadable message at " + position + ": " + e.getMessage());
                        continue;
                    }
                    if (transaction == null || transaction.hasMissingFields()) {
                        log.warning("skipping incomplete transaction at " + position + ": " + record.value());
                        continue;
                    }
                    if (transaction.hasInvalidValues()) {
                        log.warning("skipping invalid transaction at " + position + ": " + record.value());
                        continue;
                    }

                    FraudScore result = model.predict(transaction);
                    producer.send(new ProducerRecord<>(OUTPUT_TOPIC, result.transactionId(),
                            json.writeValueAsString(result)));

                    log.info(String.format(Locale.ROOT, "%s (%s): score %.4f, %s",
                            result.transactionId(), position, result.fraudScore(),
                            result.flagged() ? "FLAGGED AS FRAUD" : "not flagged"));
                }
            }
        }
    }
}
