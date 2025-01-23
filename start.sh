#!/bin/bash

# This script takes in a mandatory mode argument, xa or sonata, and an optional
# JVM heap size argument.

# Check if the mode argument is provided
if [ -z "$1" ]; then
  echo "Please provide a mode argument: xa or sonata"
  exit 1
fi

# Check if the mode argument is xa or sonata
if [ "$1" != "xa" ] && [ "$1" != "sonata" ]; then
  echo "The mode argument must be xa or sonata"
  exit 1
fi

# cd to the directory of the script
cd "$(dirname "$0")"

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

# Check if the JVM heap size argument is provided, if so, save it. Otherwise,
# use a default 8GB heap size and print a notice message.
if [ -z "$2" ]; then
  JVM_HEAP_SIZE="8g"
  echo "No JVM heap size argument provided, using the default 8GB heap size."
else
  JVM_HEAP_SIZE="$2"
fi

# Run the application with the provided mode and JVM heap size
if [ "$1" == "xa" ]; then
  MAVEN_OPTS="-Xmx$JVM_HEAP_SIZE" ./mvnw -f pom-xa.xml clean spring-boot:run | tee -a sonata.log
else
  MAVEN_OPTS="-Xmx$JVM_HEAP_SIZE" ./mvnw -f pom.xml clean spring-boot:run | tee -a sonata.log
fi
