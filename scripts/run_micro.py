#!/usr/bin/env python3

from common import *

REQUEST_DATA_TEMPLATE = {
    "mode": "TXN",
    "warmUp": "PT0S",
    "measure": "PT1S",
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
    mysql_druid_warm_up("http://localhost:4778/micro/benchmark")

    options = [
        ("mode", "Mode", ["TXN"]),  # "NO_TXN"
        ("warmUp", "Warm Up", [0]),
        ("measure", "Duration", [20]),
        ("coolDown", "Cool Down", [5]),
        ("tableSize", "Table Size", [100000]),
        ("branchesPerTxn", "Branches", [1]),
        ("readsPerBranch", "Reads", [5]),
        ("writesPerBranch", "Writes", [5]),
        ("pgPercentage", "PG %", [0]),  # 0, 100, 50
        ("concurrency", "Concurrency", [1]),  # 1, 4,, 12, 16
    ]

    run_benchmark_suits(URL, options)
