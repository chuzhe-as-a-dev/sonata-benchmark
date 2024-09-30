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


def restore(warehouses: int):
    print("Restoring DB... ", end="")
    response = requests.post("http://localhost:4778/tpcc/restore", data={"warehouses": str(warehouses)})
    if response.status_code != 200:
        print("Restore failed with status code", response.status_code)
        print(response.text)
    else:
        print("Done!")


def init(warehouses: int, clear_histories: bool = True):
    print("Initializing DB... ", end="")
    response = requests.post("http://localhost:4778/tpcc/init",
                             data={"warehouses": str(warehouses), "clearHistories": str(clear_histories)})
    if response.status_code != 200:
        print("Restore failed with status code", response.status_code)
        print(response.text)
    else:
        print("Done!")


if __name__ == '__main__':
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    mysql_druid_warm_up("http://localhost:4778/micro/run")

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
         }, lambda: init(2)),
        ({
             "warehouses": ("WH#", [4]),
             "concurrency": ("Concurrency", [4, 8]),#, 12, 16, 20, 24, 32, 48, 64, 80]),
         }, lambda: init(4)),
        ({
             "warehouses": ("WH#", [10]),
             "concurrency": ("Concurrency", [10, 20, 30, 40, 50, 60, 70, 80]),
         }, lambda: init(10)),
        ({
             "warehouses": ("WH#", [40]),
             "concurrency": ("Concurrency", [10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120]),
         }, lambda: init(40))
    ]

    run_benchmark_suits_v2(URL, base_options, variants)
