#!/bin/sh
# Compiles the Java sources and starts the server (macOS / Linux).
#   ./run.sh                                  start the web server
#   ./run.sh create-admin <username> <password>   add or reset a staff login
set -e
cd "$(dirname "$0")"

JAR=$(ls lib/mysql-connector-*.jar 2>/dev/null | head -n 1)
if [ -z "$JAR" ]; then
  echo "MySQL Connector/J jar not found in the lib folder. See README.md, step 3."
  exit 1
fi

mkdir -p out
javac -encoding UTF-8 -d out $(find src -name '*.java')
exec java -cp "out:$JAR" society.App "$@"
