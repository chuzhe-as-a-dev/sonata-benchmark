#!/usr/bin/env python3

from .. import common


@common.retry_once
def init(**kwargs):
    base_url = kwargs.pop("base_url", "http://localhost:4778")
    required = ["tables", "tableSize", "mode"]
    for key in required:
        if key not in kwargs:
            raise Exception(f"{key} is required")
    if "drop" not in kwargs:
        kwargs["drop"] = True

    print("Initializing tables... ", end="")
    response = common.post(
        base_url.rstrip("/") + "/micro/init",
        data={k: str(v) for k, v in kwargs.items()},
    )
    if response.status_code != 200:
        print("Initialization failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


@common.retry_once
def prepare_dataset(**kwargs):
    base_url = kwargs.pop("base_url", "http://localhost:4778")
    required = ["tables", "tableSize", "mode"]
    for key in required:
        if key not in kwargs:
            raise Exception(f"{key} is required")

    print("Preparing DB from a dump or a fresh load... ", end="")
    response = common.post(
        base_url.rstrip("/") + "/micro/reset-and-dump-if-not-restorable",
        data={k: str(v) for k, v in kwargs.items()},
    )
    if response.status_code != 200:
        print("Prepare failed with status code", response.status_code)
        print(response.text)
        return False
    print("Done!")
    return True
