#!/bin/bash

# This script takes in a mandatory mode argument, xa or sonata, and an optional
# JVM heap size argument.

# Initialize variables
MODE=""
JVM_HEAP_SIZE="8g"  # Default heap size
BACKGROUND=false

# Parse arguments
while [[ "$#" -gt 0 ]]; do
  case $1 in
    -m|--mode)
      MODE="$2"
      shift
      ;;
    -j|--jvm-heap-size)
      JVM_HEAP_SIZE="$2"
      shift
      ;;
    -b|--background)
      BACKGROUND=true
      ;;
    *)
      echo "Unknown parameter passed: $1"
      exit 1
      ;;
  esac
  shift
done

# Check if the mode argument is provided
if [ -z "$MODE" ]; then
  echo "Please provide a mode argument: xa or sonata"
  exit 1
fi

# Check if the mode argument is xa or sonata
if [ "$MODE" != "xa" ] && [ "$MODE" != "sonata" ]; then
  echo "The mode argument must be xa or sonata"
  exit 1
fi

# cd to the directory of the script
cd "$(dirname "$0")"

# Kill the running server, if any
pid=$(ps -eo pid,cmd -u $(whoami) | grep SonataServer | grep -v grep | awk '{print $1}')
if [ -n "$pid" ]; then
    kill -15 $pid
    sleep 2  # Wait for the process to shut down gracefully
    if kill -0 $pid 2>/dev/null; then
        echo "Process did not terminate. Forcing shutdown..."
        kill -9 $pid
        # Spin-wait for the server to shut down
        while [ -n "$pid" ]; do
            pid=$(ps -eo pid,cmd -u $(whoami) | grep SonataServer | grep -v grep | awk '{print $1}')
        done
        echo "Process terminated forcefully."
    else
        echo "Process terminated gracefully."
    fi
fi

POM_FILE="pom.xml"
if [ "$MODE" == "xa" ]; then
  POM_FILE="pom-xa.xml"
fi

# If background flag is set, we make sure the process is detached from the terminal
if [ "$BACKGROUND" = true ]; then
  MAVEN_OPTS="-Xmx$JVM_HEAP_SIZE" nohup ./mvnw -f $POM_FILE clean spring-boot:run > sonata.log 2>&1 &
  echo "Sonata server started in the background. Check sonata.log for logs."
else
  MAVEN_OPTS="-Xmx$JVM_HEAP_SIZE" ./mvnw -f $POM_FILE clean spring-boot:run | tee -a sonata.log
fi
