package com.example.frauddetection.minimal.scoring;

import com.example.frauddetection.minimal.domain.Transaction;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Properties;
import java.util.logging.Logger;
import java.util.List;
import java.time.Duration;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.common.serialization.StringDeserializer;
import com.example.frauddetection.minimal.model.FraudModel;
import com.example.frauddetection.minimal.domain.FraudScore;
import deepnetts.net.FeedForwardNetwork;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import com.fasterxml.jackson.core.JsonProcessingException;

public class FraudScoringService {

    private static final Logger log
            = Logger.getLogger(FraudScoringService.class.getName());

    static final String INPUT_TOPIC = "transactions";
    static final String OUTPUT_TOPIC = "fraud-scores";
    static final String GROUP_ID = "fraud-scoring-service";

    public static void main(String[] args) throws Exception {

        Properties consumerConfig = new Properties();
        consumerConfig.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:9092"); //broker address
        consumerConfig.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName()); //key: byte->string
        consumerConfig.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName()); //value: byte->string
        consumerConfig.put(ConsumerConfig.GROUP_ID_CONFIG, GROUP_ID); //consumer group, offset tracking
        consumerConfig.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");

        Properties producerConfig = new Properties();

        producerConfig.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:9092");
        producerConfig.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        producerConfig.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());

        ObjectMapper json = new ObjectMapper();

        FeedForwardNetwork network = FraudModel.load();
        log.info("Fraud detection model loaded");

        try (
            KafkaConsumer<String, String> consumer = new KafkaConsumer<>(consumerConfig); 
            KafkaProducer<String, String> producer = new KafkaProducer<>(producerConfig)) {

            consumer.subscribe(List.of(INPUT_TOPIC));

            log.info("Fraud scoring service started");

            while (true) {
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(1000));

                for (ConsumerRecord<String, String> record : records) {

                    Transaction transaction;
                    try {
                        transaction = json.readValue(record.value(), Transaction.class);
                    } catch (JsonProcessingException e) {
                        log.warning("Invalid transaction message: " + e.getMessage());
                        continue;
                    }

                    float score = FraudModel.fraudScore(network, transaction);
                    boolean flagged = score >= FraudModel.THRESHOLD;

                    FraudScore result = new FraudScore(transaction.transactionId(), score, flagged);

                    String value = json.writeValueAsString(result);
                    producer.send(new ProducerRecord<>(OUTPUT_TOPIC, result.transactionId(), value));

                    log.info(String.format(
                            "%s | Fraud score: %.6f | %s",
                            transaction.transactionId(),
                            score,
                            flagged ? "POTENTIAL FRAUD" : "NOT FLAGGED"
                    ));

                    log.info("Received " + transaction.transactionId()
                            + " | Partition: " + record.partition()
                            + " | Offset: " + record.offset());
                }
            }
        }
    }
}
