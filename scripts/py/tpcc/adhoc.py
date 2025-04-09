#!/usr/bin/env python3

from py import common
from py.tpcc import utils

URL_PREFIX = "http://localhost:4778/tpcc"


if __name__ == "__main__":
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    utils.mysql_druid_warm_up("http://localhost:4778/micro/run")

    base_options = {
        "initDb": ("Init", [False]),
        "clearHistories": ("Clear", [True]),
        "warmUp":   ("Warm",    [30]),
        "measure":  ("Measure", [120]),
        "coolDown": ("Cool",    [10]),
        "newOrderPercentage":    ("NO%",  [45]),  # 45
        "paymentPercentage":     ("PAY%", [43]),  # 43
        "orderStatusPercentage": ("OS%",  [4]),  # 4
        "deliveryPercentage":    ("DEL%", [4]),  # 4
        "stockLevelPercentage":  ("SL%",  [4]),  # 4
        "pgPercentage": ("PG%", [50]),  # 0, 100, 50
        "remoteItemChance": ("Remote Item Prob", [1]),  # 0, 100, 50
    }

    variants = []

    # add sets here

    common.run_benchmark_sets(URL_PREFIX + "/run", base_options, variants, dry=True)
    common.run_benchmark_sets(URL_PREFIX + "/run", base_options, variants)
