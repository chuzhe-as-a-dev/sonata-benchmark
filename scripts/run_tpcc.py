#!/usr/bin/env python3

import requests

from common import *

REQUEST_DATA_TEMPLATE = {
    "mode": "TXN",
    "warmUp": "PT0S",
    "measure": "PT1S",
    "coolDown": "PT0S",
    "concurrency": "1",
    # Must be 1 (we use this template to send an initial req to non-concurrently init Druid's MySqlUtils
    "pgPercentage": "50",
    "warehouses": "1",
    "clearingHistories": "false",
}
URL = "http://localhost:4778/tpcc/run"

if __name__ == '__main__':
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    mysql_druid_warm_up("http://localhost:4778/micro/benchmark")

    options = [
        ("mode", "Mode", ["TXN"]),  # "NO_TXN"
        ("concurrency", "Concurrency", [1]),  # 1, 4,, 12, 16
        ("pgPercentage", "PG %", [0]),  # 0, 100, 50
        ("remoteItemChance", "Remote Item Prob", [50]),  # 0, 100, 50
        ("warmUp", "Warm Up", [0]),
        ("measure", "Measure", [5]),
        ("coolDown", "Cool Down", [0]),
        ("clearHistories", "Clear", [False]),
        ("warehouses", "WH #", [10]),
        ("newOrderPercentage", "NO %", [50]),
        ("paymentPercentage", "PAY %", [50]),
        ("orderStatusPercentage", "OS %", [0]),
        ("deliveryPercentage", "DEL %", [0]),
        ("stockLevelPercentage", "SL %", [0]),
    ]

    run_benchmark_suits(URL, options)
