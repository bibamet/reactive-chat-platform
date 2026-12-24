#!/bin/sh
set -eu

: "${BOOTSTRAP_SERVERS:?BOOTSTRAP_SERVERS is required}"
echo "Waiting for Kafka..."
cub kafka-ready -b "${BOOTSTRAP_SERVERS}" 1 60

echo "Creating topics..."
kafka-topics --bootstrap-server "${BOOTSTRAP_SERVERS}" --create --if-not-exists \
  --topic chat-messages \
  --partitions 10 \
  --replication-factor 1

kafka-topics --bootstrap-server "${BOOTSTRAP_SERVERS}" --create --if-not-exists \
  --topic chat-messages.DLT \
  --partitions 10 \
  --replication-factor 1

kafka-topics --bootstrap-server "${BOOTSTRAP_SERVERS}" --list

echo "Done."
