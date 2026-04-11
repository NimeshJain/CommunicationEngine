# NBFC Communication Engine: Local Setup Guide

This guide provides step-by-step instructions for bringing up the entire Communication Engine stack locally for development and testing. 

The stack consists of three layers:
1. **Infrastructure**: Dockerized databases (PostgreSQL, Cassandra, Redis) and message brokers (Kafka).
2. **Backend**: Java 21 / Spring Boot APIs (`nbfc-campaign-orchestrator`).
3. **Frontend**: Flutter Admin Dashboard.

---

## 1. Starting Local Infrastructure (Docker)

To run the backend locally, you need the supporting components running. You can run these via individual Docker commands. We recommend running these in detached mode (`-d`).

### PostgreSQL (LMS Database & Application State)
Runs the primary relational database.
```bash
docker run -d \
  --name nbfc-postgres \
  -e POSTGRES_USER=nbfc_user \
  -e POSTGRES_PASSWORD=nbfc_pass \
  -e POSTGRES_DB=nbfc_campaigns \
  -p 5432:5432 \
  postgres:15-alpine
```

### Redis (Caching & Circuit Breaker State)
Runs Redis for caching segments and Resilience4j circuit breaker state.
```bash
docker run -d \
  --name nbfc-redis \
  -p 6379:6379 \
  redis:7-alpine
```

### Apache Kafka (Message Broker)
Runs a single-node Kafka instance using KRaft mode (no Zookeeper required). Used for outbound notification dispatch and campaign status updates.
```bash
docker run -d \
  --name nbfc-kafka \
  -p 9092:9092 \
  -e KAFKA_CFG_NODE_ID=0 \
  -e KAFKA_CFG_PROCESS_ROLES=controller,broker \
  -e KAFKA_CFG_LISTENERS=PLAINTEXT://:9092,CONTROLLER://:9093 \
  -e KAFKA_CFG_LISTENER_SECURITY_PROTOCOL_MAP=CONTROLLER:PLAINTEXT,PLAINTEXT:PLAINTEXT \
  -e KAFKA_CFG_CONTROLLER_QUORUM_VOTERS=0@localhost:9093 \
  -e KAFKA_CFG_CONTROLLER_LISTENER_NAMES=CONTROLLER \
  bitnami/kafka:3.5
```

### Apache Cassandra (Notification Logs)
Runs Cassandra for high-volume, rapid-write notification logging.
```bash
docker run -d \
  --name nbfc-cassandra \
  -p 9042:9042 \
  cassandra:4.1
```

> **Note on Cassandra Initialization:** 
> Because the application is configured with `schema-action: CREATE_IF_NOT_EXISTS`, Spring Data Cassandra will automatically initialize the `nbfc_customers` keyspace and tables when it connects if they don't already exist. However, you may need to ensure the container is fully healthy before starting the Java app.

---

## 2. Running the Java Backend APIs

The backend handles campaign orchestration, segment filtering via multi-source data adapters, and dispatches to Kafka.

### Prerequisites
- Java JDK 21
- Maven (or use the included wrapper `mvnw`)

### Configuration
The application leverages multi-source data adapters. By default, it runs with the `mock` adapter for easy local testing. Look at `application.yml` under the `customer-segment:` block to switch this to `postgresql`, `mongodb`, `oracle`, etc.

### Starting the Server
Navigate to the backend directory and run the Spring Boot application:

```bash
cd java/nbfc-campaign-orchestrator
./mvnw spring-boot:run
```

The server will start on port `8081`. 

### Key API Endpoints
- **Swagger Documentation:** `http://localhost:8081/swagger-ui.html`
- **Data Source Status:** `GET http://localhost:8081/v1/admin/datasource-status`
- **Segment Estimate:** `GET http://localhost:8081/v1/segments/estimate`

---

## 3. Running the Flutter Dashboard

The Flutter application provides the admin UI for configuring campaigns, testing data source connectivity, and setting up communication channels (IVR, SMS, WhatsApp, Email).

### Prerequisites
- Flutter SDK 
- A connected device or running simulator/emulator (or you can run it as a Web/Desktop app)

### Starting the App
Navigate to the Flutter directory, fetch dependencies, and run:

```bash
cd flutter
flutter pub get
flutter run
```

If you are running the flutter app on a physical device, ensure the `ApiService` is pointing to the IP address of your local machine running the Java backend rather than `localhost:8081`.

---

## Teardown

When you are finished testing, you can stop and remove all infrastructure containers with the following commands:

```bash
docker stop nbfc-postgres nbfc-redis nbfc-kafka nbfc-cassandra
docker rm nbfc-postgres nbfc-redis nbfc-kafka nbfc-cassandra
```
