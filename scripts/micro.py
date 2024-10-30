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

    # # [只测了30s] write conflicts, ticket
    # for s, c in [
    #     (1e5, [1, 2, 4, 6, 8, 10, 12, 14, 16, 18, 20]),
    #     (1e4, [1, 2, 4, 6, 8, 10, 12, 14, 16, 18, 20]),
    #     (1e3, [1, 2, 4, 6, 8, 10, 12, 14, 16, 18, 20]),
    #     (1e2, [1, 2, 4, 6, 8, 10, 12, 14, 16, 18, 20]), # 测过1遍120s
    # ]:
    #     for m in ["TICKET"]:  # "LOCAL_TXN", "GLOBAL_TXN",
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

    # [现在的数据只测了30s] write conflicts, others
    for s, c in [
        # (1e5, [1, 20, 40, 60, 80, 100, 120, 140]),
        # (1e4, [1, 20, 40, 60, 80, 100, 120, 140]),
        # (1e3, [1, 10, 20, 30, 40, 50, 60, 70, 80]),  # local/sonata已经测了1遍120s，暂时忽略了
        (1e2, range(1, 17)),  # 都测过1遍120s
    ]:
        for m in ["GLOBAL_TXN"]:  # , "TICKET", , "GLOBAL_TXN", "LOCAL_TXN"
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

    # # [现在的数据只测了30s] single-branch, epoxy, mysql, wo
    # config = {
    #     "mode": ("Mode", ["EPOXY"]),
    #     "branchesPerTxn": ("Branches", [1]),
    #     "readsPerBranch": ("Reads", [0]),
    #     "writesPerBranch": ("Writes", [12]),
    #     "pgPercentage": ("PG %", [0]),
    #     "concurrency": ("Concurrency", [1, 20, 40, 60, 80, 100]),
    # }
    # variants.append((config, lambda: drop(1, 1000000)))

    # # [现在的数据只测了30s] single-branch, epoxy, mysql, ro/rw
    # for w in [0, 4, 8]:
    #     config = {
    #         "mode": ("Mode", ["EPOXY"]),
    #         "branchesPerTxn": ("Branches", [1]),
    #         "readsPerBranch": ("Reads", [12 - w]),
    #         "writesPerBranch": ("Writes", [w]),
    #         "pgPercentage": ("PG %", [0]),
    #         "concurrency": ("Concurrency", [1, 5, 10, 15, 20, 25, 30, 35, 40]),
    #     }
    #     variants.append((config, lambda: drop(1, 1000000)))

    # # [现在的数据只测了30s] single-branch, epoxy, pg
    # for w in [0, 4, 8, 12]:
    #     config = {
    #         "mode": ("Mode", ["EPOXY"]),
    #         "branchesPerTxn": ("Branches", [1]),
    #         "readsPerBranch": ("Reads", [12 - w]),
    #         "writesPerBranch": ("Writes", [w]),
    #         "pgPercentage": ("PG %", [100]),
    #         "concurrency": ("Concurrency", [1, 20, 40, 60, 80, 100]),
    #     }
    #     variants.append((config, lambda: drop(1, 1000000)))

    # # [现在的数据只测了30s] single-branch, all others
    # for w in [0, 4, 8, 12]:
    #     for m in ["LOCAL_TXN", "GLOBAL_TXN", "TICKET"]:
    #         config = {
    #             "mode": ("Mode", [m]),
    #             "branchesPerTxn": ("Branches", [1]),
    #             "readsPerBranch": ("Reads", [12 - w]),
    #             "writesPerBranch": ("Writes", [w]),
    #             "pgPercentage": ("PG %", [0, 100]),
    #             "concurrency": ("Concurrency", [1, 20, 40, 60, 80, 100]),
    #         }
    #         variants.append((config, lambda: drop(1, 1000000)))

    # ---------------- sonata

    # # [30s 1遍] single-branch
    # for w in [0, 4, 8, 12]:
    #     for m in ["GLOBAL_TXN"]:
    #         config = {
    #             "mode": ("Mode", [m]),
    #             "branchesPerTxn": ("Branches", [1]),
    #             "readsPerBranch": ("Reads", [12 - w]),
    #             "writesPerBranch": ("Writes", [w]),
    #             "pgPercentage": ("PG %", [0, 100]),
    #             "concurrency": ("Concurrency", [1, 20, 40, 60, 80, 100]),
    #         }
    #         variants.append((config, lambda: drop(1, 1000000)))

    # # [30s 1遍] various branches, all others
    # for b in [2, 4, 6, 8]:
    #     for m in ["GLOBAL_TXN"]:
    #         config = {
    #             "mode": ("Mode", [m]),
    #             "branchesPerTxn": ("Branches", [b]),
    #             "readsPerBranch": ("Reads", [6]),
    #             "writesPerBranch": ("Writes", [6]),
    #             "pgPercentage": ("PG %", [50]),
    #             "concurrency": ("Concurrency", [1, 20, 40, 60, 80, 100, 120, 140]),
    #         }
    #         variants.append((config, lambda: drop(b, 1000000)))

    # # [30s 1遍] write conflicts
    # for s, c in [
    #     (1e5, [1, 20, 40, 60, 80, 100, 120, 140]),
    #     (1e4, [1, 20, 40, 60, 80, 100, 120, 140]),
    #     (1e3, [1, 10, 20, 30, 40, 50, 60, 70, 80]),
    #     (1e2, [1, 2, 4, 6, 8, 10, 12, 14, 16, 18, 20]),
    # ]:
    #     for m in ["GLOBAL_TXN"]:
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

    common.run_benchmark_suits_v2(URL, base_options, variants)
