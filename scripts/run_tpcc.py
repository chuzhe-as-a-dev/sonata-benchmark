#!/usr/bin/env python3

import common
import tpcc

URL = "http://localhost:4778/tpcc/run"

if __name__ == '__main__':
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    common.mysql_druid_warm_up("http://localhost:4778/micro/run")

    options = [
        ("mode", "Mode", ["TICKET"]),  # "GLOBAL_TXN", "TICKET", "EPOXY", "LOCAL_TXN", "NO_TXN"
        ("initDb", "Init", [False]),
        ("clearHistories", "Clear", [False]),
        ("warmUp", "Warm", [0]),
        ("measure", "Measure", [30]),
        ("coolDown", "Cool", [7]),

        ("warehouses", "WH#", [10]),
        ("partitions", "PT#", [2]),
        ("newOrderPercentage", "NO%", [45]),
        ("paymentPercentage", "PAY%", [43]),
        ("orderStatusPercentage", "OS%", [4]),
        ("deliveryPercentage", "DEL%", [4]),
        ("stockLevelPercentage", "SL%", [4]),
        ("pgPercentage", "PG%", [50]),  # 0, 100, 50
        ("remoteItemChance", "Remote Item Prob", [1]),  # 0, 100, 50

        ("concurrency", "Concurrency", [10]),  # 1, 4,, 12, 16
    ]

    common.run_benchmark_suits(URL, options, lambda: tpcc.init(2))
    # common.run_benchmark_suits(URL, options, lambda: restore(2))
    # common.run_benchmark_suits(URL, options, lambda: None)
