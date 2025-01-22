#!/usr/bin/env python3

import common
import requests


@common.retry_once
def restore(warehouses: int):
    print("Restoring DB... ", end="")
    response = requests.post("http://localhost:4778/tpcc/restore", data={"warehouses": str(warehouses)})
    if response.status_code != 200:
        print("Restore failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


@common.retry_once
def init(warehouses: int, clear_histories: bool = True):
    print("Initializing DB... ", end="")
    response = requests.post("http://localhost:4778/tpcc/init",
                             data={"warehouses": str(warehouses), "clearHistories": str(clear_histories)})
    if response.status_code != 200:
        print("Restore failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


@common.retry_once
def reset_and_dump(warehouses: int):
    print("Resetting and dumping DB... ", end="")
    response = requests.post("http://localhost:4778/tpcc/reset-and-dump", data={"warehouses": str(warehouses)})
    if response.status_code != 200:
        print("Restore failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


URL = "http://localhost:4778/tpcc/run"

if __name__ == "__main__":
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    common.mysql_druid_warm_up("http://localhost:4778/micro/run")

    base_options = {
        "mode": ("Mode", ["EPOXY"]),  # GLOBAL_TXN, TICKET, EPOXY, LOCAL_TXN, NO_TXN
        "initDb": ("Init", [False]),
        "clearHistories": ("Clear", [True]),
        "warmUp": ("Warm", [30]),
        "measure": ("Measure", [120]),
        "coolDown": ("Cool", [10]),
        "warehouses": ("WH#", [2]),
        "partitions": ("PT#", [2]),
        "newOrderPercentage": ("NO%", [45]),  # 45
        "paymentPercentage": ("PAY%", [43]),  # 43
        "orderStatusPercentage": ("OS%", [4]),  # 4
        "deliveryPercentage": ("DEL%", [4]),  # 4
        "stockLevelPercentage": ("SL%", [4]),  # 4
        "pgPercentage": ("PG%", [50]),  # 0, 100, 50
        "remoteItemChance": ("Remote Item Prob", [1]),  # 0, 100, 50
        "concurrency": ("Concurrency", [2, 4, 8, 12, 16, 20, 24, 32, 40]),
    }

    wh_2 = [2, 4, 6, 8, 10, 12, 16, 20, 24, 32, 48, 64, 80]
    wh_4 = wh_2
    wh_10 = [2, 4, 6, 8, 10, 12, 16, 20, 30, 40, 50, 60, 70, 80]
    wh_40 = [2, 4, 6, 8, 10, 12, 16, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120]
    all_modes = ["LOCAL_TXN", "EPOXY", "GLOBAL_TXN", "TICKET"]

    variants = []

    # WH=10, PT=0, Sonata
    config = {
        "mode": ("Mode", ["GLOBAL_TXN"]),
        "warehouses": ("WH#", [10, 10, 10, 10]),
        "partitions": ("PT#", [0]),
        "concurrency": ("Concurrency", wh_10),
    }
    variants.append((config, lambda: restore(10)))

    # WH=40, PT=0, Sonata
    config = {
        "mode": ("Mode", ["GLOBAL_TXN"]),
        "warehouses": ("WH#", [40, 40, 40]),
        "partitions": ("PT#", [0]),
        "concurrency": ("Concurrency", wh_40),
    }
    variants.append((config, lambda: restore(40)))

    common.run_benchmark_suits_v2(URL, base_options, variants)
