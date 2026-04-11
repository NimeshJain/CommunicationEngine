
# NBFC Communication Engine — Local Setup Guide

Complete step-by-step guide to bring up the full stack locally: infrastructure, backend APIs, and Flutter dashboard.

---

## Prerequisites

| Tool | Version | Notes |
|------|---------|-------|
| Docker Desktop | Latest | Must be running before any step below |
| JDK | 21 or 25 | Set `JAVA_HOME` if multiple JDKs installed |
| Maven | 3.9+ | Or use the included `mvnw` wrapper |
| Flutter SDK | 3.x | Only needed for the mobile dashboard |

> **Windows users with JDK 25**: Spring Boot requires the JVM flag `-Djdk.net.unixdomain.tmpdir=C:/temp` to work around a Windows NIO socket bug. This is already pre-configured in `pom.xml`. Create the directory first:
> ```cmd
> mkdir C:\temp
> ```

---

## Step 1 — Start Infrastructure (Docker)

From the **project root directory**, start all infrastructure services:

```bash
docker compose -f docker-compose-infra.yml up -d
```

This starts:
| Service | Port | UI |
|---------|------|----|
| PostgreSQL 16 | 15432 | pgAdmin at http://localhost:5050 |
| pgAdmin 4 | 5050 | http://localhost:5050 |
| Redis 7.2 | 6379 | — |
| Kafka (3 brokers) | 9092, 9093, 9094 | Kafka UI at http://localhost:9000 |
| Zookeeper | 2181 | — |
| Kafka UI | 9000 | http://localhost:9000 |
| Cassandra 4.1 | 9042 | — |

Wait for all services to become healthy (~60 seconds for Cassandra):

```bash
docker compose -f docker-compose-infra.yml ps
```

All entries should show `healthy` or `running`. Cassandra takes the longest — wait until its status is `healthy` before starting the Java app.

---

## Step 2 — Access PostgreSQL via pgAdmin

pgAdmin starts automatically with the infrastructure. It is pre-configured to connect to the local PostgreSQL.

1. Open **http://localhost:5050** in your browser
2. Log in:
   - Email: `admin@nbfc.com`
   - Password: `admin`
3. In the left sidebar, click **Servers → NBFC Local PostgreSQL** — it connects automatically
4. Navigate to: **NBFC Local PostgreSQL → Databases → nbfc_campaigns → Schemas → public → Tables**
5. Right-click any table → **View/Edit Data → All Rows**

### Verify the schema loaded:

```bash
docker exec postgres psql -U nbfc_user -d nbfc_campaigns -c "\dt"
```

Expected output:
```
              List of relations
 Schema |        Name         | Type  | Owner
--------+---------------------+-------+----------
 public | campaigns           | table | nbfc_user
 public | dlt_templates       | table | nbfc_user
 public | notification_logs   | table | nbfc_user
 public | test_seed_customers | table | nbfc_user
(4 rows)
```

### If the tables are missing (init script didn't run):

The `init-db.sql` only runs on the first container start (when the volume is empty). If you had a previous version:

```bash
docker compose -f docker-compose-infra.yml down postgres pgadmin
docker volume rm communicationengine_postgres_data communicationengine_pgadmin_data
docker compose -f docker-compose-infra.yml up -d postgres pgadmin
```

Wait 20 seconds, then verify with `\dt` above.

---

## Step 3 — Start the Campaign Orchestrator API

### Option A: From the terminal (recommended)

Run from the **project root directory**:

**Windows:**
```cmd
.\mvnw.cmd -f java/nbfc-campaign-orchestrator/pom.xml spring-boot:run
```

**Mac / Linux:**
```bash
./mvnw -f java/nbfc-campaign-orchestrator/pom.xml spring-boot:run
```

### Option B: From Spring Tool Suite (STS)

1. Right-click `nbfc-campaign-orchestrator` project → **Run As → Spring Boot App**
2. Verify the Console shows `Started CampaignOrchestratorApplication on port 8081`

### Verify it started:

```bash
curl http://localhost:8081/actuator/health
```

Expected: `{"status":"UP",...}`

**Swagger UI**: http://localhost:8081/swagger-ui.html

---

## Step 4 — Configure the Customer Segment Adapter

The adapter controls where the eligible customer pool is fetched from. Edit `java/nbfc-campaign-orchestrator/src/main/resources/application.yml`:

```yaml
customer-segment:
  adapter: mock        # Change this value to switch sources
```

### Available adapters:

| Value | Source | Requires |
|-------|--------|---------|
| `mock` | 50 in-memory records (default) | Nothing |
| `postgresql` | PostgreSQL LMS database | JDBC config below |
| `mysql` | MySQL LMS database | JDBC config below |
| `oracle` | Oracle 12c+ LMS database | JDBC config below |
| `mongodb` | MongoDB customer collection | MongoDB config below + remove exclusion |
| `cassandra` | Apache Cassandra keyspace | Cassandra config below + remove exclusion |

### JDBC adapter config (postgresql / mysql / oracle):

```yaml
customer-segment:
  adapter: postgresql         # or mysql / oracle
  source:
    jdbc-url: jdbc:postgresql://your-lms-host:15432/lms_db
    username: lms_user
    password: lms_pass
    driver-class-name: org.postgresql.Driver   # com.mysql.cj.jdbc.Driver for MySQL
    table-name: loan_accounts
    column-mappings:          # map CustomerRecord fields to actual column names
      customerId:        customer_id
      mobile:            mobile_no
      email:             email_address
      activeLoanId:      loan_id
      emiAmount:         emi_amount
      nextDueDate:       next_due_date
      outstandingAmount: outstanding_principal
      currentDpd:        dpd_days
      smsConsent:        sms_opt_in
      whatsappConsent:   wa_opt_in
      emailConsent:      email_opt_in
      ivrConsent:        ivr_opt_in
      pushConsent:       push_opt_in
      isDnd:             is_dnd
      riskGrade:         risk_grade
      branchCode:        branch_code
      productType:       product_type
      loanStatus:        loan_status
      geography:         geography
```

### MongoDB adapter:

In addition to YAML config, remove `MongoAutoConfiguration`, `MongoDataAutoConfiguration`, and `MongoRepositoriesAutoConfiguration` from the `exclude` list in `CampaignOrchestratorApplication.java`.

```yaml
customer-segment:
  adapter: mongodb
  source:
    mongo-uri: mongodb://your-host:27017
    mongo-database: lms
    mongo-collection: customers
```

### Cassandra adapter:

Remove `CassandraAutoConfiguration`, `CassandraDataAutoConfiguration`, and `CassandraRepositoriesAutoConfiguration` from the `exclude` list in `CampaignOrchestratorApplication.java`.

```yaml
customer-segment:
  adapter: cassandra
spring:
  data:
    cassandra:
      contact-points: your-cassandra-host
      port: 9042
      keyspace-name: nbfc_customers
      local-datacenter: datacenter1
```

---

## Step 5 — Test the API

### Check active data source adapter:

```bash
curl http://localhost:8081/v1/admin/datasource-status
```

### Estimate eligible segment size:

```bash
curl "http://localhost:8081/v1/segments/estimate?loanStatus=ACTIVE&geography=SOUTH"
```

### Create a campaign:

```bash
curl -X POST http://localhost:8081/v1/campaigns \
  -H "Content-Type: application/json" \
  -d '{
    "touchpoint": "EMI_REMINDER_3D",
    "channels": ["sms", "whatsapp"],
    "segment_filters": {
      "loan_status": "ACTIVE",
      "geography": "SOUTH"
    },
    "execution": {
      "priority": "HIGH",
      "throttle_per_hour": 50000
    },
    "content": {
      "language": "English",
      "sender_id": "NBFCCO"
    },
    "meta": {
      "campaign_name": "March EMI Reminder",
      "dry_run": true,
      "initiated_by": "ops-team"
    }
  }'
```

Response: HTTP 202 with a `campaignId`. Use it to check status:

```bash
curl http://localhost:8081/v1/campaigns/{campaignId}
curl http://localhost:8081/v1/campaigns/{campaignId}/status
```

---

## Step 6 — Build and Run Tests

### Build (skipping tests):

```bash
.\mvnw.cmd -f java/nbfc-campaign-orchestrator/pom.xml clean package -DskipTests
```

### Run tests:

Tests use H2 in-memory database and mock beans — no external services required:

```bash
.\mvnw.cmd -f java/nbfc-campaign-orchestrator/pom.xml test
```

---

## Step 7 — Start the Notification Router

```bash
.\mvnw.cmd -f java/nbfc-notification-router/pom.xml spring-boot:run
```

Starts on port **8084**. Swagger: http://localhost:8084/swagger-ui.html

---

## Step 8 — Flutter Dashboard (Optional)

```bash
cd flutter
flutter pub get
flutter run
```

If running on a **physical device**, update `ApiService` base URL from `localhost:8081` to your machine's local IP address.

---

## Troubleshooting

### App won't start — "Unable to establish loopback connection" (Windows JDK 25)

Create `C:\temp`:
```cmd
mkdir C:\temp
```
This is needed for the Unix domain socket temp path fix in `pom.xml`.

### pgAdmin won't open at localhost:5050

Check if the container is running:
```bash
docker ps | grep pgadmin
```
If not running:
```bash
docker compose -f docker-compose-infra.yml up -d pgadmin
```
Wait 10 seconds, then try again. Always use port **5050**, not 5051.

### pgAdmin — "Unable to connect to server: failed to resolve host 'postgres'"

You are connecting from outside Docker. Change the host from `postgres` to `localhost` in the connection dialog.

### 500 error on POST /v1/campaigns

1. Check app logs in STS Console for the full stack trace — the `GlobalExceptionHandler` will return the actual error message in the response body now.
2. Verify PostgreSQL is running: `docker exec postgres psql -U nbfc_user -d nbfc_campaigns -c "SELECT 1;"`
3. Verify the `campaigns` table exists: `docker exec postgres psql -U nbfc_user -d nbfc_campaigns -c "\dt"`

### Kafka consumer not receiving messages

Check broker health:
```bash
docker compose -f docker-compose-infra.yml ps kafka-1 kafka-2 kafka-3
```
All three should be `healthy`. If not, wait 60 seconds after `docker compose up` before starting the Java apps.

### PostgreSQL table missing (init script didn't run)

The init script only runs on first volume creation. Recreate:
```bash
docker compose -f docker-compose-infra.yml down postgres pgadmin
docker volume rm communicationengine_postgres_data communicationengine_pgadmin_data
docker compose -f docker-compose-infra.yml up -d postgres pgadmin
```

---

## Teardown

Stop and remove all containers (preserves data volumes):
```bash
docker compose -f docker-compose-infra.yml down
```

Stop and remove everything including volumes (full reset):
```bash
docker compose -f docker-compose-infra.yml down -v
```
