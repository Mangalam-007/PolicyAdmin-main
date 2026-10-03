#!/usr/bin/env bash
set -e
cd "$(dirname "$0")/../backend"
echo "Starting PolicyAdmin backend on http://localhost:8080 ..."
mvn spring-boot:run
