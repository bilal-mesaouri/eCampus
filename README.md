# eCampus monorepo

Two independent Spring Boot applications share a Maven parent and wrapper:

```text
pom.xml
mvnw
services/
  ecampus-service/
    pom.xml
    Dockerfile
    src/
  notification-service/
    pom.xml
    Dockerfile
    src/
```

- **eCampus:** the application on port 8080; publishes subscribed learners'
  lifecycle notifications to Kafka.
- **Notifications:** consumes Kafka notifications on a persistent consumer group
  and logs them, preserving the previous placeholder delivery behavior. Runs on
  port 8081; email/push delivery, persistence, and HTTP endpoints are not implemented.
- **Kafka:** a single-node KRaft broker (no ZooKeeper) connecting the services.

## Run separately

Start the broker first (Compose requires the root `.env` values documented in
[DOCKER.md](DOCKER.md)):

```sh
docker compose up -d kafka
```

Use Java 21 and run these commands from the repository root in separate terminals:

```sh
./mvnw -pl services/ecampus-service spring-boot:run
```

```sh
./mvnw -pl services/notification-service spring-boot:run
```

eCampus requires a strong `JWT_SECRET` environment variable or an ignored
`services/ecampus-service/src/main/resources/application-local.properties` with
local configuration. Maven does not automatically load the root `.env` file.
Without an explicit profile, eCampus uses the local profile and in-memory H2.
The notification service requires a running Kafka broker, but neither JWT
configuration nor a database.

The root Maven reactor includes both services. Each service also has its own POM
and executable JAR, and neither depends on the other application.
See [DOCKER.md](DOCKER.md) for container startup and CI details.

## Kafka notification flow

```text
LearningObjectLifecycleEvent
  -> EnrolledLearnersNotifier (existing enrollment filtering)
  -> KafkaNotificationService
  -> ecampus.notifications.v1
  -> notification-service consumer group
  -> NotificationListener (log-only delivery)
```

Each record is keyed by learner ID and has this JSON value:

```json
{
  "learnerId": 7,
  "learningObjectId": 42,
  "type": "STARTING",
  "date": "2026-11-12"
}
```

`type` is `STARTING`, `ENDING`, or `RESCHEDULED`; `date` is an ISO local date.
Only notification data is sent, never user entities or password hashes. The
services have independent Java records for this wire contract; keep their fields
and event types compatible. Java class/type headers are not used.

Both services default to `localhost:9092`. Override `KAFKA_BOOTSTRAP_SERVERS` for
another broker and `NOTIFICATIONS_TOPIC` to change the topic in **both** services.
Compose sets the internal broker address to `kafka:29092`.

The notification service creates the main topic and `<topic>.DLT` at startup,
each with one partition and one replica. The development broker also allows
topic auto-creation so eCampus can publish before the consumer starts. For a
managed broker with auto-creation disabled, provision these topics before publishing.
The producer waits for broker acknowledgement with idempotent Kafka retries;
send failures propagate to the existing async listener's error logging.
The consumer commits each record after successful handling, retries processing
twice at one-second intervals, and publishes exhausted failures to `<topic>.DLT`.
A failed dead-letter publish is retried rather than acknowledged as handled.

Consumption is at-least-once, so duplicates are possible. Records published while
the notification service is stopped remain available within Kafka's retention
period. There is no transactional outbox: an eCampus crash or send failure after a
database commit can still lose a notification. Production delivery needs an
outbox/recovery strategy and an idempotent delivery implementation.

## Tests

Run all tests with Java 21 (or through the Maven Docker image when the machine only has an older JDK):

```sh
docker run --rm --network host -v /var/run/docker.sock:/var/run/docker.sock \
  -v "$PWD":/app -v "$HOME/.m2":/root/.m2 -w /app maven:3.9-eclipse-temurin-21 mvn test
```

`NotificationKafkaIntegrationTest` starts a real Kafka broker with Testcontainers, so it
needs Docker: the socket mount and host network above let it start the broker from inside
the Maven container. Without Docker access the class is reported as skipped, not failed.
CI runs it, since both the GitHub Actions runner and the Jenkins agent have Docker.
The test logging configuration (`logback-test.xml`) keeps third-party logs at WARN.

### End-to-end test

```sh
e2e/run.sh                 # about 1-3 minutes, mostly image builds and startup
E2E_KEEP=true e2e/run.sh   # keep the stack afterwards, to debug
```

The script starts the whole system in its own Compose project (`ecampus-e2e`, eCampus on
port 18080), so it runs next to the dev stack without touching its data. Through the HTTP
API it logs in as the bootstrap admin, registers a learner, creates a program, enrolls the
learner and changes the program's dates, then waits for the notification service to log
the `RESCHEDULED` notification. Everything is removed at the end, pass or fail; on failure
it prints the last logs of both services and exits with code 1.
It needs Docker, `curl` and the root `.env` file; `jq` is used from its Docker image when
it isn't installed. Host ports can be changed with `ECAMPUS_HOST_PORT`,
`NOTIFICATIONS_HOST_PORT` and `KAFKA_HOST_PORT` (defaults 8080/8081/9092 for the dev stack).

## Git

Both services belong to the existing repository; do not initialize nested Git
repositories. Source files, module POMs, Dockerfiles, and shared configuration
can be committed together. Service `target/` directories, `.env`, and local
application configuration remain ignored.

After reviewing the changes:

```sh
git add -A
git diff --cached --stat
git commit -m "Restructure as a multi-service Maven monorepo"
git push
```

Before committing, review the staged diff and ensure it contains no credentials.
