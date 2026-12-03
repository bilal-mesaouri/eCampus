# Docker

Add the PostgreSQL variables shown in `.env.example` to your ignored `.env` file,
preserving its existing values, and set a strong `JWT_SECRET`.
Build and start both applications, PostgreSQL, and Kafka with Docker Compose:

```sh
docker compose up --build
```

eCampus is available on port 8080 and the notification service on port 8081.
Kafka connects the applications over `kafka:29092`; host applications connect over
`localhost:9092` (bound only to loopback). Both applications wait for Kafka's
healthcheck. The notification service consumes lifecycle messages and logs them;
it has no email/push integration or notification HTTP endpoints yet.
See [README.md](README.md) for the event contract and running each application
separately without Docker.

Start only eCampus, its database, and Kafka:

```sh
docker compose up --build ecampus
```

Start only the notification service and Kafka:

```sh
docker compose up --build notifications
```

Compose interpolates the entire file even when starting only notifications, so it
still requires the root `.env` values. The notification application itself does not
require PostgreSQL or `JWT_SECRET`.

To start only the broker for host-run applications:

```sh
docker compose up -d kafka
```

The broker uses KRaft with a persistent cluster ID and a `kafka-data` volume.
This is a single-node, plaintext development setup, not a production cluster.
Production deployments need authenticated/encrypted listeners, multiple brokers,
and appropriate topic replication.

## Check messaging manually

After both services are running, publish a sample wire-contract message
(uses the default topic; substitute your configured `NOTIFICATIONS_TOPIC` if changed):

```sh
printf '%s\n' '{"learnerId":7,"learningObjectId":42,"type":"STARTING","date":"2026-11-12"}' |
  docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh \
    --bootstrap-server kafka:29092 --topic ecampus.notifications.v1
docker compose logs notifications
```

The notification log should contain
`Notify learner 7 : learning object 42 STARTING on 2026-11-12`.
This checks the broker-to-consumer path. Normal eCampus lifecycle events use
the same topic and notify only subscribed learners, as before.

To check invalid-message recovery, publish malformed JSON:

```sh
printf '%s\n' 'not-json' |
  docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh \
    --bootstrap-server kafka:29092 --topic ecampus.notifications.v1
docker compose exec -T kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server kafka:29092 --topic ecampus.notifications.v1.DLT \
  --from-beginning --max-messages 1 --timeout-ms 15000
```

After the retries, the dead-letter consumer should print `not-json` (or an older
failed record if the dead-letter topic already contains messages). Inspect and
correct dead-letter messages before manually republishing them; no automatic
replay is configured.

## Images and data

Both Dockerfiles use the repository root as the build context:

```sh
docker build -f services/ecampus-service/Dockerfile -t ecampus:local .
docker build -f services/notification-service/Dockerfile -t ecampus-notifications:local .
```

PostgreSQL and Kafka data are stored in the `postgres-data` and `kafka-data` Docker
volumes and survive container restarts. Stop the containers with
`docker compose down`. `docker compose down -v` deletes **both** the database and
Kafka messages/consumer offsets.

Running the app locally without a profile uses the `local` profile and an in-memory H2
database. Its data is reset when the app exits. To run outside Docker against PostgreSQL,
activate the `postgres` profile and set the `SPRING_DATASOURCE_URL`,
`SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD` environment variables.

Jenkins and GitHub Actions explicitly activate `postgres` and run `./mvnw -B clean verify`
against PostgreSQL. The Jenkins agent needs Java 21, a Unix shell, Docker CLI access, and
permission to use a Docker daemon. Jenkins builds images tagged `ecampus:<build-number>`
and `ecampus-notifications:<build-number>`; publishing to a registry is not configured.