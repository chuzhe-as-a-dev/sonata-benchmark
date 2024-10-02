import functools
import requests


def retry_once(func):
    @functools.wraps(func)
    def wrapper(*args, **kwargs):
        result = func(*args, **kwargs)  # First attempt
        if result is False:  # Check if the first attempt failed
            print("First attempt failed, retrying...")
            retry_result = func(*args, **kwargs)  # Retry once
            if retry_result is False:
                exit(1)
            else:
                return retry_result
        return result  # Return the result if it succeeded on the first attempt
    return wrapper


@retry_once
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


@retry_once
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


@retry_once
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
