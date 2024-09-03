#!/usr/bin/env python3
import requests

from common import *

REQUEST_DATA_TEMPLATE = {
    "mode": "TXN",
    "warmUp": "PT0S",
    "duration": "PT1S",
    "coolDown": "PT0S",
    "concurrency": "1",
    # Must be 1 (we use this template to send an initial req to non-concurrently init Druid's MySqlUtils
    "pgPercentage": "0",
    "tableSize": "100000",
    "branchesPerTxn": "1",
    "readsPerBranch": "1",
    "writesPerBranch": "1",
}
URL = "http://localhost:4778/micro/benchmark"

if __name__ == '__main__':
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    print("Running warm-up request...", end="")
    requests.post(URL, data=REQUEST_DATA_TEMPLATE)
    print("Done!")

    options = [
        ("mode", "Mode", ["NO_TXN"]),  # "NO_TXN"
        ("pgPercentage", "PG %", [100]),  # 0, 100, 50
        ("concurrency", "Concurrency", [8]),  # 1, 4,, 12, 16
        ("branchesPerTxn", "Branches", [1]),
        ("readsPerBranch", "Reads", [5]),
        ("writesPerBranch", "Writes", [5]),
        ("warmUp", "Warm Up", [0]),
        ("duration", "Duration", [1]),
        ("coolDown", "CoolDown", [0]),
    ]

    run_benchmark_suits(URL, options)
