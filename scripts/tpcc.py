import requests

import common

@common.retry_once
def restore(warehouses: int):
    print("Restoring DB... ", end="")
    response = requests.post("http://localhost:4778/tpcc/restore", data={"warehouses": str(warehouses)})
    if response.status_code != 200:
        print("Restore failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


@common.retry_once
def init(warehouses: int, clear_histories: bool = True):
    print("Initializing DB... ", end="")
    response = requests.post("http://localhost:4778/tpcc/init",
                             data={"warehouses": str(warehouses), "clearHistories": str(clear_histories)})
    if response.status_code != 200:
        print("Restore failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True


@common.retry_once
def reset_and_dump(warehouses: int):
    print("Resetting and dumping DB... ", end="")
    response = requests.post("http://localhost:4778/tpcc/reset-and-dump", data={"warehouses": str(warehouses)})
    if response.status_code != 200:
        print("Restore failed with status code", response.status_code)
        print(response.text)
        return False
    else:
        print("Done!")
        return True
