#!/usr/bin/env python3

from .. import common


def _url(base_url, path):
    return base_url.rstrip("/") + "/tpcc" + path


@common.retry_once
def init(**kwargs):
    base_url = kwargs.pop("base_url", "http://localhost:4778")
    if "warehouses" not in kwargs:
        raise Exception("warehouses parameter is required")
    if "mode" not in kwargs:
        raise Exception("mode parameter is required")
    if "clearHistories" not in kwargs:
        kwargs["clearHistories"] = True

    print("Initializing DB... ", end="")
    response = common.post(_url(base_url, "/init"),
                             data={k: str(v) for k, v in kwargs.items()})
    if response.status_code != 200:
        print("Initialize failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


@common.retry_once
def restore(**kwargs):
    base_url = kwargs.pop("base_url", "http://localhost:4778")
    if "warehouses" not in kwargs:
        raise Exception("warehouses parameter is required")
    if "mode" not in kwargs:
        raise Exception("mode parameter is required")

    print("Restoring DB... ", end="")
    response = common.post(_url(base_url, "/restore"), data={k: str(v) for k, v in kwargs.items()})
    if response.status_code != 200:
        print("Restore failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


@common.retry_once
def drop(**kwargs):
    base_url = kwargs.pop("base_url", "http://localhost:4778")
    if "warehouses" not in kwargs:
        raise Exception("warehouses parameter is required")
    if "mode" not in kwargs:
        raise Exception("mode parameter is required")

    print("Dropping DB... ", end="")
    response = common.post(_url(base_url, "/drop-tables"), data={k: str(v) for k, v in kwargs.items()})
    if response.status_code != 200:
        print("Drop failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


@common.retry_once
def reset_and_dump(**kwargs):
    base_url = kwargs.pop("base_url", "http://localhost:4778")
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
    response = common.post(_url(base_url, "/reset-and-dump"), data={k: str(v) for k, v in kwargs.items()})
    if response.status_code != 200:
        print("Reset and dump failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


@common.retry_once
def prepare_dataset(**kwargs):
    base_url = kwargs.pop("base_url", "http://localhost:4778")
    if "warehouses" not in kwargs:
        raise Exception("warehouses parameter is required")
    if "mode" not in kwargs:
        raise Exception("mode parameter is required")

    if "skipItemLoad" not in kwargs:
        kwargs["skipItemLoad"] = False
    if "concurrency" not in kwargs:
        kwargs["concurrency"] = 32

    print("Preparing DB from a dump or a fresh load... ", end="")
    response = common.post(
        _url(base_url, "/reset-and-dump-if-not-restorable"),
        data={k: str(v) for k, v in kwargs.items()},
    )
    if response.status_code != 200:
        print("Prepare failed with status code", response.status_code)
        print(response.text)
        return False
    print("Done!")
    return True
