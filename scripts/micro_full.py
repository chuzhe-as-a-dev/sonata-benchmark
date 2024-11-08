#!/usr/bin/env python3

import copy

import requests

import common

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


def add_single_branch(variants):
    branch_num = 1
    table_size = 1000000
    base = {
        "branchesPerTxn": ("Branches", [branch_num]),
        "tableSize": ("Table Size", [table_size]),
    }

    done = {
        "LOCAL_TXN": None,
        "GLOBAL_TXN": None,
        "TICKET": None,
        "EPOXY": None,
    }

    for m in ["LOCAL_TXN", "GLOBAL_TXN", "TICKET", "EPOXY"]:
        for p in [0, 100]:
            for w in [0, 4, 8, 12]:
                config = copy.deepcopy(base) | {
                    "mode": ("Mode", [m]),
                    "readsPerBranch": ("Reads", [12 - w]),
                    "writesPerBranch": ("Writes", [w]),
                    "pgPercentage": ("PG %", [p]),
                }

                if m == "TICKET":
                    if p == 0:
                        config["concurrency"] = ("Concurrency", list(range(1, 17)))
                    else:
                        config["concurrency"] = ("Concurrency", [1] + list(range(2, 33, 2)))
                elif m == "EPOXY" and p == 0 and w != 12:  # mysql & reads
                    config["concurrency"] = ("Concurrency", [1] + list(range(2, 33, 2)))
                else:
                    config["concurrency"] = ("Concurrency", [1] + list(range(10, 141, 10)))

                if m in done:
                    if done[m] is None:
                        continue
                    elif p in done[m]:
                        if done[m][p] is None:
                            continue
                        elif w in done[m][p]:
                            if done[m][p][w] is None:
                                continue

                variants.append((config, lambda: drop(branch_num, table_size)))


def add_multi_branch(variants):
    table_size = 1000000
    base = {
        "readsPerBranch": ("Reads", [6]),
        "writesPerBranch": ("Writes", [6]),
        "pgPercentage": ("PG %", [50]),
        "tableSize": ("Table Size", [table_size]),
    }

    done = {
        "LOCAL_TXN": None,
        "GLOBAL_TXN": None,
        "TICKET": None,
        "EPOXY": None,
    }

    for m in ["LOCAL_TXN", "GLOBAL_TXN", "TICKET", "EPOXY"]:
        for b in [2, 4, 6, 8]:
            config = copy.deepcopy(base) | {
                "mode": ("Mode", [m]),
                "branchesPerTxn": ("Branches", [b]),
            }

            if m == "TICKET":
                config["concurrency"] = ("Concurrency", list(range(1, 17)) + list(range(18, 33, 2)))
            elif m == "EPOXY":
                config["concurrency"] = ("Concurrency", [1] + list(range(2, 33, 2)))
            elif m == "LOCAL_TXN":
                config["concurrency"] = ("Concurrency", [1] + list(range(10, 141, 10)) + list(range(160, 241, 20)))
            else:
                config["concurrency"] = ("Concurrency", [1] + list(range(10, 141, 10)))

            if m in done:
                if done[m] is None:
                    continue
                elif b in done[m]:
                    if done[m][b] is None:
                        continue

            variants.append((config, lambda: drop(b, table_size)))


def add_rw_branch(variants):
    branch_num = 2
    base = {
        "branchesPerTxn": ("Branches", [branch_num]),
        "readsPerBranch": ("Reads", [6]),
        "writesPerBranch": ("Writes", [6]),
        "pgPercentage": ("PG %", [50]),
    }

    done = {
        "LOCAL_TXN": None,
        "GLOBAL_TXN": None,
        "TICKET": None,
        "EPOXY": None,
    }

    for m in ["LOCAL_TXN", "GLOBAL_TXN", "TICKET", "EPOXY"]:
        for s in [100, 1000, 10000, 100000]:
            config = copy.deepcopy(base) | {
                "mode": ("Mode", [m]),
                "tableSize": ("Table Size", [s]),
            }

            if s == 100 or m == "TICKET":
                config["concurrency"] = ("Concurrency", list(range(1, 17)) + list(range(18, 33, 2)))
            elif m == "EPOXY":
                config["concurrency"] = ("Concurrency", [1] + list(range(2, 33, 2)))
            elif m == "LOCAL_TXN":
                config["concurrency"] = ("Concurrency", [1] + list(range(10, 141, 10)) + list(range(160, 241, 20)))
            else:
                config["concurrency"] = ("Concurrency", [1] + list(range(10, 141, 10)))

            if s == 100 and (m == "LOCAL_TXN" or m == "GLOBAL_TXN"):
                config["measure"]: ("Duration", [240])

            if m in done:
                if done[m] is None:
                    continue
                elif s in done[m]:
                    if done[m][s] is None:
                        continue

            variants.append((config, lambda: drop(branch_num, s)))


if __name__ == "__main__":
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    common.mysql_druid_warm_up("http://localhost:4778/micro/run")

    base = {
        "warmUp": ("Warm Up", [30]),
        "measure": ("Duration", [120]),
        "coolDown": ("Cool Down", [10]),
    }

    variants = []
    add_single_branch(variants)
    add_multi_branch(variants)
    add_rw_branch(variants)

    common.run_benchmark_suits_v2(URL, base, variants)
