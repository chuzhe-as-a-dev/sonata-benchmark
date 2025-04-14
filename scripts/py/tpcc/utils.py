#!/usr/bin/env python3

import shlex
import subprocess
from time import sleep

import requests

from py import common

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
def drop(**kwargs):
    if "warehouses" not in kwargs:
        raise Exception("warehouses parameter is required")
    if "mode" not in kwargs:
        raise Exception("mode parameter is required")

    print("Dropping DB... ", end="")
    response = requests.post(URL_PREFIX + "/drop-tables", data={k: str(v) for k, v in kwargs.items()})
    if response.status_code != 200:
        print("Drop failed with status code", response.status_code)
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


@common.retry_once
def restart_backends(hosts, mode):
    for host in hosts:
        command = f"ssh {host} '~/sonata-server/start.sh -m {mode} -b'"
        process = subprocess.Popen(shlex.split(command), stdout=subprocess.PIPE, stderr=subprocess.PIPE)
        _, stderr = process.communicate()

        if process.returncode != 0:
            print(f"Failed to restart {host}. Error: {stderr.decode()}")
            return False

    sleep(10)  # wait for the backend to start
    return True


def add_set(variants, mode, wh, pt, conc_range_params, pre_set_func=None, pre_run_func=None):
    config = {
        "mode": ("Mode", [mode]),
        "warehouses": ("WH#", [wh]),
        "partitions": ("PT#", [pt]),
        "concurrency": ("Concurrency", range(*conc_range_params)),
    }

    if pre_set_func is None:
        pre_set_func = lambda: restore(warehouses=wh, mode=mode)

    variants.append(common.RunSet(config, pre_set_func, pre_run_func))


def mysql_druid_warm_up(hostname):
    request_data = {
        "setup": {
            "worker": {
                "warehouseId": 1,
                "lowerDistrictId": 0,
                "upperDistrictId": 10,
            },
            "workload": {
                "numWarehouses": 1,
                "numPartitions": 1,
                "pgPercentage": 0,
                "remoteItemChance": 0,
            },
        },
        "type": "NO",
    }

    print("Running warm-up request... ", end="")
    response = requests.post(f"http://{hostname}:4778/tpcc/unit-of-work-global-txn", json=request_data)
    if response.status_code != 200:
        print("Warm-up failed with status code", response.status_code)
        print(response.text)
    else:
        print("Done!")
