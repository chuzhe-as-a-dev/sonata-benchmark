#!/bin/bash

# Change to the directory of the script
cd "$(dirname "$0")"

# Run the Ansible playbook
ansible-playbook book.yml