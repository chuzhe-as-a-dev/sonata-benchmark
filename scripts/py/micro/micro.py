#!/usr/bin/env python3

import requests

from py import common

URL_PREFIX = "http://localhost:4778/micro"


@common.retry_once
def init(**kwargs):
    required = ["tables", "tableSize", "mode"]
    for key in required:
        if key not in kwargs:
            raise Exception(f"{key} is required")
    if "drop" not in kwargs:
        kwargs["drop"] = True

    print("Dropping tables... ", end="")
    response = requests.post(
        URL_PREFIX + "/init",
        data={k: str(v) for k, v in kwargs.items()},
    )
    if response.status_code != 200:
        print("Drop failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


@common.retry_once
def restore(**kwargs):
    required = ["tables", "tableSize", "mode"]
    for key in required:
        if key not in kwargs:
            raise Exception(f"{key} is required")

    print("Restoring DB... ", end="")
    response = requests.post(URL_PREFIX + "/restore", data={k: str(v) for k, v in kwargs.items()})
    if response.status_code != 200:
        print("Restore failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


@common.retry_once
def dump(**kwargs):
    required = ["tables", "tableSize", "mode"]
    for key in required:
        if key not in kwargs:
            raise Exception(f"{key} is required")

    print("Dumping DB... ", end="")
    response = requests.post(URL_PREFIX + "/dump", data={k: str(v) for k, v in kwargs.items()})
    if response.status_code != 200:
        print("Dump failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


if __name__ == "__main__":
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    common.mysql_druid_warm_up("http://localhost:4778/micro/run")

    base_options = {
        "initDb": ("Init", [False]),
        "mode": ("Mode", ["SCALAR"]),  # NO_TXN, TXN, EPOXY, TICKET
        "warmUp": ("Warm Up", [2]),
        "measure": ("Duration", [2]),
        "coolDown": ("Cool Down", [2]),
        "tableSize": ("Table Size", [1000]),
        "branchesPerTxn": ("Branches", [1]),
        "readsPerBranch": ("Reads", [10]),
        "writesPerBranch": ("Writes", [10]),
        "pgPercentage": ("PG %", [50]),  # 0, 100, 50
        "concurrency": ("Concurrency", [8]),  # 1, 4,, 12, 16
    }

    variants = [common.RunSet({}, None, None)]
    # variants = [common.RunSet({}, lambda: init(tables=2, tableSize=1000, mode="SCALAR"), None)]

    common.run_benchmark_sets(URL_PREFIX + "/run", base_options, variants)
