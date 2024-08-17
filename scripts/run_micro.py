#!/usr/bin/env python3
import itertools

import requests
import json

FIELDS = [
    "Mode",
    "PG %",
    "Concurrency",
    "Branches",
    "Reads",
    "Writes",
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
REQUEST_DATA_TEMPLATE = {
    "mode": "TXN",
    "warmUp": "PT0S",
    "duration": "PT1S",
    "coolDown": "PT0S",
    "concurrency": "1",
    # Must be 1 (we use this template to send an initial req to non-concurrently init Druid's MySqlUtils
    "pgPercentage": "0",
    "tableSize": "100000",
    "branchesPerTxn": "1",
    "readsPerBranch": "1",
    "writesPerBranch": "1",
}
URL = "http://localhost:4778/micro/benchmark"


def print_header():
    print(",".join(FIELDS))


def print_row(duration_in_sec, result):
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


def build_req_data(mode=None, pg_percentage=None, concurrency=None, branches=None, reads_writes=None, warm_up=None,
                   measure=None, cool_down=None):
    request = REQUEST_DATA_TEMPLATE.copy()
    if mode is not None:
        request["mode"] = mode
    if pg_percentage is not None:
        request["pgPercentage"] = str(pg_percentage)
    if concurrency is not None:
        request["concurrency"] = str(concurrency)
    if branches is not None:
        request["branchesPerTxn"] = str(branches)
    if reads_writes is not None:
        request["readsPerBranch"] = str(reads_writes[0])
        request["writesPerBranch"] = str(reads_writes[1])
    if warm_up is not None:
        request["warmUp"] = to_iso8601_seconds(warm_up)
    if measure is not None:
        request["duration"] = to_iso8601_seconds(measure)
    if cool_down is not None:
        request["coolDown"] = to_iso8601_seconds(cool_down)

    return request


if __name__ == '__main__':
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    print("Running warm-up request...", end="")
    requests.post(URL, data=REQUEST_DATA_TEMPLATE)
    print("Done!")

    options = [
        ("mode", ["NO_TXN"]),  # "NO_TXN"
        ("pg_percentage", [100]),  # 0, 100, 50
        ("concurrency", [8]),  # 1, 4,, 12, 16
        ("branches", [1]),
        ("reads_writes", [(5, 5)]),
        ("warm_up", [0]),
        ("measure", [1]),
        ("cool_down", [0]),
    ]

    print_header()

    names = [o[0] for o in options]
    value_seqs = [o[1] for o in options]
    for config in itertools.product(*value_seqs):
        args = {k: v for k, v in zip(names, config)}
        data = build_req_data(**args)
        response = requests.post(URL, data=data)
        json_result = json.loads(response.text)

        if response.status_code == 200:
            print(",".join(
                [data["mode"], data["pgPercentage"], data["concurrency"], data["branchesPerTxn"],
                 data["readsPerBranch"], data["writesPerBranch"]]),
                end=",")
            print_row(
                from_iso8601_seconds(data["duration"]),
                json_result,
            )
        elif "warning" in json_result and json_result["warning"] is not None and len(json_result["warning"]) != 0:
            print(json_result["warning"])
        else:
            print("Non-200 response but no warning")
            print(response.text)
