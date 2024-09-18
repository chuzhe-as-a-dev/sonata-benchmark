#!/usr/bin/env python3

from common import *

REQUEST_DATA_TEMPLATE = {
    "mode": "GLOBAL_TXN",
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
    mysql_druid_warm_up("http://localhost:4778/micro/run")

    options = [
        ("mode", "Mode", ["TICKET"]),  # "NO_TXN", "TICKET", "TXN"
        ("warmUp", "Warm Up", [0]),
        ("measure", "Measure", [30]),
        ("coolDown", "Cool Down", [7]),
        ("clearHistories", "Clear", [True]),
        ("warehouses", "WH #", [10]),
        ("newOrderPercentage", "NO %", [43]),
        ("paymentPercentage", "PAY %", [45]),
        ("orderStatusPercentage", "OS %", [4]),
        ("deliveryPercentage", "DEL %", [4]),
        ("stockLevelPercentage", "SL %", [4]),
        ("pgPercentage", "PG %", [50]),  # 0, 100, 50
        ("remoteItemChance", "Remote Item Prob", [1]),  # 0, 100, 50
        ("concurrency", "Concurrency", [10]),  # 1, 4,, 12, 16
    ]

    run_benchmark_suits(URL, options)
