#!/usr/bin/env python

import requests


def send_post_request(url, data):
    response = requests.post(url, data=data)
    return response


# Example usage
url = "http://localhost:8080/micro/benchmark/mysql-only"
data = {
    "mode": "TXN",
    "warmUp": "pt0s",
    "duration": "pt3s",
    "coolDown": "pt0s",
    "concurrency": "1",
    "branchesPerTxn": "10",
    "readsPerBranch": "1",
    "writesPerBranch": "1",
}

response = send_post_request(url, data)
print("Status:", response.status_code)
print(response.text)
