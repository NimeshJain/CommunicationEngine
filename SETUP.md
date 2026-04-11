# NBFC Communication Engine: Local Setup Guide

This guide provides step-by-step instructions for bringing up the entire Communication Engine stack locally for development and testing. 

The stack consists of three layers:
1. **Infrastructure**: Dockerized databases (PostgreSQL, Cassandra, Redis) and message brokers (Kafka).
2. **Backend**: Java 21 / Spring Boot APIs (`nbfc-campaign-orchestrator`).
3. **Frontend**: Flutter Admin Dashboard.

---

## 1. Starting Local Infrastructure (Docker Compose)

The repository includes a comprehensive `docker-compose-infra.yml` file that orchestrates all necessary infrastructure components. This includes:
- **PostgreSQL 16**: Primary LMS & application database
- **pgAdmin 4**: Web UI for monitoring PostgreSQL (available at `http://localhost:5050`)
- **Redis 7.2**: Used for caching and Resilience4j circuit breakers
- **Kafka Cluster**: 3-broker cluster with Zookeeper, configured for outbound events
- **Kafka UI**: Web console for Kafka (available at `http://localhost:9000`)
- **Cassandra 4.1**: Notification Logs database

To bring up the entire infrastructure stack in detached mode, run the following from the root directory:

```bash
docker-compose -f docker-compose-infra.yml up -d
```

> **Note on Cassandra Initialization:** 
> Because the application is configured with `schema-action: CREATE_IF_NOT_EXISTS`, Spring Data Cassandra will automatically initialize the `nbfc_customers` keyspace and tables when it connects if they don't already exist. Ensure the Cassandra container is fully marked as `healthy` before starting the Java app.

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

When you are finished testing, you can stop and remove all infrastructure containers and their associated networks with the following command:

```bash
docker-compose -f docker-compose-infra.yml down
```
