# Real-Time Fraud Detection with Kafka and Deep Netts

**From a payment event to a fraud score - entirely in Java.**

What if every incoming payment could be evaluated for fraud as it happens, without calling an external AI service?

This example combines Apache Kafka for event streaming with Deep Netts for local neural network inference. A synthetic payment stream is scored in real time, and the predictions are published to a second Kafka topic for downstream applications.

Whether you are new to Kafka or already building Java applications, this demo provides a small, runnable starting point for integrating machine learning into event-driven systems.

- **Java-native inference:** load a trained model once and reuse it for every transaction.
- **Event-driven processing:** independent producer and scoring applications communicate through Kafka.
- **Flexible setup:** run Kafka directly on your machine or with Docker.

## How it works

![Architecture showing the transaction producer, Kafka topics, scoring service and Deep Netts model](docs/images/architecture.svg)

1. The **Transaction Producer** generates synthetic payment events and publishes them to `transactions`.
2. The **Fraud Scoring Service** consumes events, encodes their features and evaluates them using the trained Deep Netts model.
3. Each prediction is published to `fraud-scores`, where another application or a console consumer can read it.

The two Java applications run independently. Kafka buffers events between them, while the scoring service performs inference sequentially using a single model instance.

## Prerequisites

- JDK 25
- Maven
- Apache Kafka 4.3.2 (local installation or Docker)
- Docker with Docker Compose, only if using the Docker setup
- A Java IDE such as NetBeans (optional)

The example uses Deep Netts 4.0.5 and the Kafka Java client 4.3.2. Maven manages the Java dependencies.

## Quick start

Clone the repository and switch to the branch containing this example. Open a terminal in the Maven project directory (the directory containing `pom.xml` and `fraud-model.dnet`).

```bash
mvn clean compile
```

### 1. Start Kafka

Choose **one** of the following options. Both expose Kafka at `localhost:9092` and require no changes to the Java application. Do not run both brokers on the same port simultaneously.

#### Option A - Docker

From the project directory:

```bash
docker compose up -d
```

Check that the broker is running:

```bash
docker compose ps
```

#### Option B - Local Kafka installation (without Docker)

Download the Kafka 4.3.2 binary distribution (`kafka_2.13-4.3.2.tgz`) from the [Apache Kafka downloads page](https://kafka.apache.org/downloads/) and extract it. Open a terminal in the extracted Kafka directory.

**Windows (PowerShell)**

Initialize the KRaft storage on the first run only:

```powershell
.\bin\windows\kafka-storage.bat random-uuid
.\bin\windows\kafka-storage.bat format --standalone -t YOUR_CLUSTER_ID -c .\config\server.properties
```

Replace `YOUR_CLUSTER_ID` with the UUID printed by the first command.

Start Kafka:

```powershell
$env:KAFKA_HEAP_OPTS="-Xms512M -Xmx1G"
.\bin\windows\kafka-server-start.bat .\config\server.properties
```

The heap setting also avoids the `wmic` dependency encountered on newer Windows installations. Keep this terminal open while running the demo.

**Linux / macOS**

```bash
KAFKA_CLUSTER_ID="$(bin/kafka-storage.sh random-uuid)"
bin/kafka-storage.sh format --standalone -t "$KAFKA_CLUSTER_ID" -c config/server.properties
bin/kafka-server-start.sh config/server.properties
```

On subsequent starts, skip UUID generation and storage formatting. For more details, see the [official Kafka quickstart](https://kafka.apache.org/43/getting-started/quickstart/).

### 2. Prepare the Kafka topics

The demo uses two topics:

| Topic | Purpose |
| --- | --- |
| `transactions` | Incoming payment transactions |
| `fraud-scores` | Model predictions and fraud flags |

With Kafka's default automatic topic creation enabled, both topics are created as needed. A single partition per topic is sufficient for this example. See [Optional: multiple partitions](#optional-multiple-partitions) for explicit topic creation and scaling.

### 3. Prepare the fraud detection model

The repository includes a trained model, `fraud-model.dnet`, so retraining is not required to run the demo.

To train and evaluate a new model, run the `FraudModelTrainer` main class from your IDE. This generates synthetic training and test data, trains the neural network, saves the model and evaluates it on the held-out test set.

Run the trainer from the project directory so the saved model is available to the scoring service.

### 4. Run the application

Open the Maven project in your Java IDE and run the following main classes as separate applications, in this order:

| Order | Main class | Purpose |
| --- | --- | --- |
| 1 | `FraudScoringService` | Loads the model and starts consuming transactions |
| 2 | `TransactionProducer` | Starts generating and publishing transactions |

In NetBeans, open each class and select **Run File** (`Shift+F6`). Keep both applications running. Their working directory should be the project directory containing `fraud-model.dnet`.

The scoring service logs transaction IDs, partitions, offsets, fraud scores and classification results.

### 5. View the results

Open another terminal and start a Kafka console consumer to inspect the `fraud-scores` topic.

**Docker**

```bash
docker exec -it kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic fraud-scores --from-beginning
```

**Local Kafka — Windows (from the Kafka directory)**

```powershell
.\bin\windows\kafka-console-consumer.bat --bootstrap-server localhost:9092 --topic fraud-scores --from-beginning
```

**Local Kafka — Linux / macOS (from the Kafka directory)**

```bash
bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic fraud-scores --from-beginning
```

Example output from a demo run:

```json
{"transactionId":"tx-236","fraudScore":6.272459E-6,"flagged":false}
{"transactionId":"tx-237","fraudScore":0.99986625,"flagged":true}
{"transactionId":"tx-238","fraudScore":6.3954525E-5,"flagged":false}
```

Each result contains the original transaction ID, a fraud score between 0 and 1, and a flag indicating whether the score meets the classification threshold (0.5). A flagged transaction represents suspected fraud, not confirmed fraud.

### 6. Stop the demo

Stop the transaction producer, then the scoring service and console consumer. For a local Kafka installation, stop the broker with `Ctrl+C`. For Docker, run:

```bash
docker compose stop
```

Kafka retains messages according to its storage and retention configuration. Restarting the scoring service with the same consumer group normally resumes from committed offsets.

## Fraud detection model

The model is a feedforward neural network trained on synthetic payment transactions.

![Fully connected neural network with nine inputs, sixteen ReLU hidden neurons and two Softmax outputs](docs/images/neural-network.svg)

The two output neurons represent legitimate and fraudulent transactions. The fraud output is compared with a threshold of 0.5 to determine whether a transaction should be flagged.

| Parameter | Value |
| --- | --- |
| Dataset | 10,000 synthetic transactions |
| Training / test split | 75% / 25% |
| Optimizer | Adam |
| Learning rate | 0.001 |
| Maximum epochs | 30 |
| Classification threshold | 0.5 |

Input features include transaction amount, average customer transaction amount, time of day, distance from home, recent transaction activity, failed attempts, online payment, new device and foreign transaction indicators. Selected numerical features are log-transformed, and the model uses a normalizer fitted on the training data.

The trainer reports classification metrics on the held-out synthetic test set. These metrics demonstrate the example's behavior on generated data, not real-world fraud detection performance.

## Project structure

```text
.
├── README.md
├── docs/images/      # Architecture and model diagrams
├── docker-compose.yml
├── fraud-model.dnet
├── pom.xml
└── src/main/java/com/example/frauddetection/minimal/
    ├── data/          # Synthetic transaction generation
    ├── domain/        # Transaction, LabeledTransaction, FraudScore
    ├── features/      # Transaction-to-tensor encoding
    ├── model/         # Model training and inference
    ├── producer/      # Kafka transaction producer
    └── scoring/       # Kafka-based fraud scoring service
```

## Optional: multiple partitions

A single partition keeps the demo simple. Multiple partitions allow horizontal scaling by running additional scoring service instances with the same consumer group ID (`fraud-scoring-service`). Kafka distributes partitions among the consumers.

For example, to explicitly create the topics with three partitions before starting the Java applications, use the following commands for Docker:

```bash
docker exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --topic transactions --partitions 3 --replication-factor 1
docker exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --topic fraud-scores --partitions 3 --replication-factor 1
```

For local Kafka, replace the `docker exec kafka /opt/kafka/bin/kafka-topics.sh` prefix with `bin/kafka-topics.sh` (Linux/macOS) or `.\bin\windows\kafka-topics.bat` (Windows).

If the topics already exist, use `--alter` instead of `--create` and omit `--replication-factor 1` to increase the partition count. Existing records are not redistributed.

Multiple partitions alone do not parallelize inference: a single scoring service still processes transactions sequentially. Ordering is guaranteed within each partition, not across partitions.

## Scope and limitations

This example is a minimal proof of concept focused on integrating Java-native neural network inference with Kafka. It uses synthetic data and a single local broker. Production deployment would require additional validation, delivery and offset management, monitoring, security, fault tolerance and performance testing.
