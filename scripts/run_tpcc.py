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
    "pgPercentage": "50",
    "clearingHistories": "false",
}
URL = "http://localhost:4778/tpcc/run"

if __name__ == '__main__':
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    print("Running warm-up request...", end="")
    requests.post(URL, data=REQUEST_DATA_TEMPLATE)
    print("Done!")

    options = [
        ("mode", "Mode", ["TXN"]),  # "NO_TXN"
        ("concurrency", "Concurrency", [1]),  # 1, 4,, 12, 16
        ("pgPercentage", "PG %", [0]),  # 0, 100, 50
        ("remoteItemChance", "Remote Item Prob", [50]),  # 0, 100, 50
        ("warmUp", "Warm Up", [0]),
        ("duration", "Measure", [5]),
        ("coolDown", "Cool Down", [0]),
        ("clearHistories", "Clear", [False]),
        ("newOrderPercentage", "NO %", [50]),
        ("paymentPercentage", "PAY %", [50]),
        ("orderStatusPercentage", "OS %", [0]),
        ("deliveryPercentage", "DEL %", [0]),
        ("stockLevelPercentage", "SL %", [0]),
    ]

    run_benchmark_suits(URL, options)
