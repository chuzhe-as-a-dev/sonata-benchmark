#!/usr/bin/env python3

import requests

import common

URL_PREFIX = "http://localhost:4778/tpcc"


@common.retry_once
def init(**kwargs):
    if "warehouses" not in kwargs:
        raise Exception("warehouses parameter is required")
    if "clearHistories" not in kwargs:
        kwargs["clearHistories"] = True

    print("Initializing DB... ", end="")
    response = requests.post(URL_PREFIX + "/init",
                             data={k: str(v) for k, v in kwargs.items()})
    if response.status_code != 200:
        print("Restore failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


@common.retry_once
def restore(**kwargs):
    if "warehouses" not in kwargs:
        raise Exception("warehouses parameter is required")
    if "mode" not in kwargs:
        raise Exception("mode parameter is required")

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
def reset_and_dump(**kwargs):
    if "warehouses" not in kwargs:
        raise Exception("warehouses parameter is required")
    if "mode" not in kwargs:
        raise Exception("mode parameter is required")
    
    # These are meaningful only for SCALAR; other modes ignore them
    if "skipItemLoad" not in kwargs:
        kwargs["skipItemLoad"] = False
    if "concurrency" not in kwargs:
        kwargs["concurrency"] = 32

    print("Resetting and dumping DB... ", end="")
    response = requests.post(URL_PREFIX + "/reset-and-dump", data={k: str(v) for k, v in kwargs.items()})
    if response.status_code != 200:
        print("Restore failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


def add_set(variants, mode, wh, pt, conc, pre_func=None):
    config = {
        "mode": ("Mode", [mode]),
        "warehouses": ("WH#", [wh]),
        "partitions": ("PT#", [pt]),
        "concurrency": ("Concurrency", conc),
    }
    if pre_func is not None:
        variants.append((config, pre_func))
    else:
        variants.append((config, lambda: restore(warehouses=wh, mode=mode)))


if __name__ == "__main__":
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    common.mysql_druid_warm_up("http://localhost:4778/micro/run")

    base_options = {
        "initDb": ("Init", [False]),
        "clearHistories": ("Clear", [True]),
        "warmUp": ("Warm", [30]),
        "measure": ("Measure", [120]),
        "coolDown": ("Cool", [10]),
        "newOrderPercentage": ("NO%", [45]),  # 45
        "paymentPercentage": ("PAY%", [43]),  # 43
        "orderStatusPercentage": ("OS%", [4]),  # 4
        "deliveryPercentage": ("DEL%", [4]),  # 4
        "stockLevelPercentage": ("SL%", [4]),  # 4
        "pgPercentage": ("PG%", [50]),  # 0, 100, 50
        "remoteItemChance": ("Remote Item Prob", [1]),  # 0, 100, 50
    }

    wh_2 = [2, 4, 6, 8, 10, 12, 16, 20, 24, 32, 48, 64, 80]
    wh_4 = wh_2
    wh_10 = [2, 4, 6, 8, 10, 12, 16, 20, 30, 40, 50, 60, 70, 80]
    wh_40 = [2, 4, 6, 8, 10, 12, 16, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120]
    all_modes = ["LOCAL_TXN", "EPOXY", "GLOBAL_TXN", "TICKET", "SCALAR"]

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

    common.run_benchmark_suits_v2(URL_PREFIX + "/run", base_options, variants)
