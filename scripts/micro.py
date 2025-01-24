#!/usr/bin/env python3

import requests

import common

URL_PREFIX = "http://localhost:4778/micro"


@common.retry_once
def init(**kwargs):
    required = ["tables", "tableSize", "mode"]
    for key in kwargs:
        if key not in required:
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
    for key in kwargs:
        if key not in required:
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
    for key in kwargs:
        if key not in required:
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

    # # [只测了30s] various branches, all others
    # for b in [4, 6, 8]:  # 2 (已经测过1组120s的了)
    #     for m in ["GLOBAL_TXN", "TICKET"]:  # "LOCAL_TXN", (测过1组30s了)
    #         config = {
    #             "mode": ("Mode", [m]),
    #             "branchesPerTxn": ("Branches", [b]),
    #             "readsPerBranch": ("Reads", [6]),
    #             "writesPerBranch": ("Writes", [6]),
    #             "pgPercentage": ("PG %", [50]),
    #             "concurrency": ("Concurrency", [1, 20, 40, 60, 80, 100, 120, 140]),
    #         }
    #         variants.append((config, lambda: drop(b, 1000000)))

    # # [只测了30s] various branches, epoxy
    # for b in [2, 4, 6, 8]:  #
    #     for m in ["EPOXY"]:
    #         config = {
    #             "mode": ("Mode", [m]),
    #             "branchesPerTxn": ("Branches", [b]),
    #             "readsPerBranch": ("Reads", [6]),
    #             "writesPerBranch": ("Writes", [6]),
    #             "pgPercentage": ("PG %", [50]),
    #             "concurrency": ("Concurrency", [1, 5, 10, 15, 20, 25, 30]),
    #         }
    #         variants.append((config, lambda: drop(b, 1000000)))

    # # [现在的数据只测了30s] write conflicts, epoxy
    # for s, c in [
    #     (1e5, [4, 8, 12, 16, 20, 24, 28, 32]),
    #     (1e4, [4, 8, 12, 16, 20, 24, 28, 32]),
    #     (1e3, [2, 4, 6, 8, 10, 12, 14, 16, 18]),
    #     (1e2, [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 14, 16, 18]),
    # ]:
    #     for m in ["EPOXY"]:  # "LOCAL_TXN", "GLOBAL_TXN", "TICKET"
    #         config = {
    #             "mode": ("Mode", [m]),
    #             "branchesPerTxn": ("Branches", [2]),
    #             "readsPerBranch": ("Reads", [6]),
    #             "writesPerBranch": ("Writes", [6]),
    #             "pgPercentage": ("PG %", [50]),
    #             "tableSize": ("Table Size", [int(s)]),
    #             "concurrency": ("Concurrency", c),
    #         }
    #         variants.append((config, lambda: drop(2, int(s))))

    common.run_benchmark_suits_v2(URL_PREFIX + "/run", base_options, variants)
