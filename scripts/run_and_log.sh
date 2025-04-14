#!/bin/bash

# Check if a script name was provided
if [ -z "$1" ]; then
    echo "Usage: $0 <python_script>"
    exit 1
fi

# Get the Python script name from the first argument
PYTHON_SCRIPT="$1"

# Define the log file name
LOG_FILE="$PYTHON_SCRIPT.log"

# Run the Python script with unbuffered output, directing both stdout and stderr to tee and the log file
python3 -u -m "$PYTHON_SCRIPT" 2>&1 | tee -a "$LOG_FILE"
