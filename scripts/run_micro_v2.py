#!/usr/bin/env python3

import common
import requests


URL = "http://localhost:4778/micro/run"


@common.retry_once
def drop(tables: int, tableSize: int):
    print("Dropping tables... ", end="")
    response = requests.post(
        "http://localhost:4778/micro/init",
        data={"tables": str(tables), "tableSize": str(tableSize), "drop": "true"},
    )
    if response.status_code != 200:
        print("Drop failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


if __name__ == "__main__":
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    common.mysql_druid_warm_up("http://localhost:4778/micro/run")

    base_options = {
        "mode": ("Mode", ["NO_TXN"]),  # NO_TXN, TXN, EPOXY, TICKET
        "warmUp": ("Warm Up", [20]),
        "measure": ("Duration", [30]),
        "coolDown": ("Cool Down", [10]),
        "tableSize": ("Table Size", [1000000]),
        "branchesPerTxn": ("Branches", [1]),
        "readsPerBranch": ("Reads", [10]),
        "writesPerBranch": ("Writes", [10]),
        "pgPercentage": ("PG %", [50]),  # 0, 100, 50
        "concurrency": ("Concurrency", [8]),  # 1, 4,, 12, 16
    }

    variants = []

    for b in [2, 4, 6, 8]:
        for m in ["EPOXY"]:  # EPOXY
            config = {
                "mode": ("Mode", [m]),
                "branchesPerTxn": ("Branches", [b]),
                "readsPerBranch": ("Reads", [6]),
                "writesPerBranch": ("Writes", [6]),
                "pgPercentage": ("PG %", [50]),
                "concurrency": ("Concurrency", [1, 5, 10, 15, 20, 25, 30]),
            }
            variants.append((config, lambda: drop(b, 1000000)))

    for s, c in [
        (1e5, [4, 8, 12, 16, 20, 24, 28, 32]),
        (1e4, [4, 8, 12, 16, 20, 24, 28, 32]),
        (1e3, [2, 4, 6, 8, 10, 12, 14, 16, 18]),
        (1e2, [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 14, 16, 18]),
    ]:
        for m in ["EPOXY"]:  # EPOXY
            config = {
                "mode": ("Mode", [m]),
                "branchesPerTxn": ("Branches", [2]),
                "readsPerBranch": ("Reads", [6]),
                "writesPerBranch": ("Writes", [6]),
                "pgPercentage": ("PG %", [50]),
                "tableSize": ("Table Size", [int(s)]),
                "concurrency": ("Concurrency", c),
            }
            variants.append((config, lambda: drop(2, int(s))))

    common.run_benchmark_suits_v2(URL, base_options, variants)
