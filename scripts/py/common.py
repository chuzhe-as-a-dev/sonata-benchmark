import copy
import dataclasses
import functools
import itertools
import json
import time
from typing import Callable

import requests

MEASUREMENT_FIELDS = [
    "Ok TPS",
    "Ok Avg (ms)",
    "Ok P50 (ms)",
    "Ok P90 (ms)",
    "Ok P99 (ms)",
    "Ok Max (ms)",
    "Fail TPS",
    "Fail Avg (ms)",
    "Fail P50 (ms)",
    "Fail P90 (ms)",
    "Fail P99 (ms)",
    "Fail Max (ms)",
]


@dataclasses.dataclass
class RunSet:
    options: dict
    before_set: Callable[[], None | bool] | None
    before_run: Callable[[], None | bool] | None


def print_header(headers):
    print(",".join(headers + MEASUREMENT_FIELDS))


def print_measurements(duration_in_sec, result):
    def part_to_csv(part):
        if part["totalOps"] != 0:
            return ",".join(
                [
                    str(part["totalOps"] / duration_in_sec),
                    str(part["latency"]["avg"] / 1000.0),
                    str(part["latency"]["p50"] / 1000.0),
                    str(part["latency"]["p90"] / 1000.0),
                    str(part["latency"]["p99"] / 1000.0),
                    str(part["latency"]["max"] / 1000.0),
                ]
            )
        else:
            return ",".join(["", "", "", "", "", ""])

    print(",".join([part_to_csv(result["entries"]["success"]), part_to_csv(result["entries"]["failure"])]))


def to_iso8601_seconds(duration_in_sec):
    return "PT" + str(duration_in_sec) + "S"


def from_iso8601_seconds(duration_in_iso8601):
    return int(duration_in_iso8601[2:-1])


def encode_form_data(raw):
    encoded = {}

    duration_fields = ["warmUp", "measure", "coolDown"]

    for key in raw.keys():
        if key in duration_fields:
            encoded[key] = to_iso8601_seconds(raw[key])
        else:
            encoded[key] = str(raw[key])

    return encoded


def mysql_druid_warm_up(url):
    request_data_template = {
        "mode": "GLOBAL_TXN",
        "warmUp": "PT0S",
        "measure": "PT1S",
        "coolDown": "PT0S",
        "concurrency": "1",
        # Must be 1 (we use this template to send an initial req to non-concurrently init Druid's MySqlUtils
        "pgPercentage": "0",
        "tableSize": "100",
        "branchesPerTxn": "1",
        "readsPerBranch": "1",
        "writesPerBranch": "1",
        "skewness": "0.5",
    }

    print("Running warm-up request... ", end="")
    response = requests.post(url, data=request_data_template)
    if response.status_code != 200:
        print("Warm-up failed with status code", response.status_code)
        print(response.text)
    else:
        print("Done!")


def run_benchmark_set(url, options, before_set, before_run, dry=False):
    if not dry and before_set is not None:
        before_set()

    names = [o[0] for o in options]
    aliases = [o[1] for o in options]
    value_seqs = [o[2] for o in options]

    print_header(aliases)

    for config in itertools.product(*value_seqs):
        args = {k: v for k, v in zip(names, config)}
        data = encode_form_data(args)

        if dry:
            continue

        # This is originally for restarting the backends when running ScalarDB
        if before_run is not None:
            before_run()

        response = requests.post(url, data=data)
        json_result = json.loads(response.text)

        if response.status_code == 200:
            print(",".join([data[key] for key in names]), end=",")
            print_measurements(
                from_iso8601_seconds(data["measure"]),
                json_result,
            )

            if json_result["totalRunTimeInSec"] > (args["warmUp"] + args["measure"] + args["coolDown"]) * 1.1:
                print(f"This run takes 10% more time than expected ({json_result['totalRunTimeInSec''']}s)")
        elif "warning" in json_result and json_result["warning"] is not None and len(json_result["warning"]) != 0:
            print(json_result["warning"])
        else:
            print("Non-200 response but no warning")
            print(response.text)


def run_benchmark_sets(url, base_options: dict, variants: list[RunSet], dry=False):
    for variant in variants:
        options_dict = copy.deepcopy(base_options) | variant.options
        options_list = [(key, value[0], value[1]) for key, value in options_dict.items()]
        run_benchmark_set(url, options_list, variant.before_set, variant.before_run, dry)


def retry_once(func):
    @functools.wraps(func)
    def wrapper(*args, **kwargs):
        result = func(*args, **kwargs)  # First attempt
        if result is False:  # Check if the first attempt failed
            print("First attempt failed, sleep for 5 sec before retrying...")
            time.sleep(5)
            retry_result = func(*args, **kwargs)  # Retry once
            if retry_result is False:
                exit(1)
            else:
                return retry_result
        return result  # Return the result if it succeeded on the first attempt

    return wrapper

def check_done(done, this_config: list):
    if done is True:
        return True
    if len(this_config) > 0 and this_config[0] in done:
        return check_done(done[this_config[0]], this_config[1:])
    return False
