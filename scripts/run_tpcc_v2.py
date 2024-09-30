#!/usr/bin/env python3

import common
import tpcc

URL = "http://localhost:4778/tpcc/run"

if __name__ == '__main__':
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    common.mysql_druid_warm_up("http://localhost:4778/micro/run")

    base_options = {
        "mode": ("Mode", ["EPOXY"]),  # "GLOBAL_TXN", "TICKET", "EPOXY", "LOCAL_TXN", "NO_TXN"
        "initDb": ("Init", [True]),
        "clearHistories": ("Clear", [True]),
        "warmUp": ("Warm", [0]),
        "measure": ("Measure", [10]),
        "coolDown": ("Cool", [5]),

        "warehouses": ("WH#", [2]),
        "partitions": ("PT#", [2]),
        "newOrderPercentage": ("NO%", [45]),
        "paymentPercentage": ("PAY%", [43]),
        "orderStatusPercentage": ("OS%", [4]),
        "deliveryPercentage": ("DEL%", [4]),
        "stockLevelPercentage": ("SL%", [4]),
        "pgPercentage": ("PG%", [50]),  # 0, 100, 50
        "remoteItemChance": ("Remote Item Prob", [10]),  # 0, 100, 50

        "concurrency": ("Concurrency", [2, 4, 8, 12, 16, 20, 24, 32, 40]),  # 1, 4,, 12, 16
    }

    variants = [
        ({
             "warehouses": ("WH#", [2]),
             "concurrency": ("Concurrency", [2, 4]),#, 8, 12, 16, 20, 24, 32, 48, 64, 80]),
         }, lambda: tpcc.init(2)),
        ({
             "warehouses": ("WH#", [4]),
             "concurrency": ("Concurrency", [4, 8]),#, 12, 16, 20, 24, 32, 48, 64, 80]),
         }, lambda: tpcc.init(4)),
        ({
             "warehouses": ("WH#", [10]),
             "concurrency": ("Concurrency", [10, 20, 30, 40, 50, 60, 70, 80]),
         }, lambda: tpcc.init(10)),
        ({
             "warehouses": ("WH#", [40]),
             "concurrency": ("Concurrency", [10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120]),
         }, lambda: tpcc.init(40))
    ]

    common.run_benchmark_suits_v2(URL, base_options, variants)
