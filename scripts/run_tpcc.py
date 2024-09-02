#!/usr/bin/env python3
import itertools

import requests
import json

FIELDS = [
    "Mode",
    "PG %",
    "Concurrency",
    "Remote Item Prob",
    "Clearing Histories",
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
    "pgPercentage": "50",
    "clearingHistories": "false",
}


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


def encode_form_data(raw):
    encoded = {}

    duration_fields = ["warmUp", "duration", "coolDown"]

    for key in raw.keys():
        if key in duration_fields:
            encoded[key] = to_iso8601_seconds(raw[key])
        else:
            encoded[key] = str(raw[key])

    return encoded


if __name__ == '__main__':
    url = "http://localhost:4778/tpcc/run"

    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    print("Running warm-up request...", end="")
    requests.post(url, data=REQUEST_DATA_TEMPLATE)
    print("Done!")

    options = [
        ("mode", ["TXN"]),  # "NO_TXN"
        ("concurrency", [1]),  # 1, 4,, 12, 16
        ("pgPercentage", [0]),  # 0, 100, 50
        ("remoteItemChance", [50]),  # 0, 100, 50
        ("warmUp", [0]),
        ("duration", [1]),
        ("coolDown", [0]),
        ("clearingHistories", [False]),
        ("newOrderPercentage", [100]),
        ("paymentPercentage", [0]),
        ("orderStatusPercentage", [0]),
        ("deliveryPercentage", [0]),
        ("stockLevelPercentage", [0]),
    ]

    print_header()

    names = [o[0] for o in options]
    value_seqs = [o[1] for o in options]
    for config in itertools.product(*value_seqs):
        args = {k: v for k, v in zip(names, config)}
        data = encode_form_data(args)
        response = requests.post(url, data=data)
        json_result = json.loads(response.text)

        if response.status_code == 200:
            print(",".join(
                [data["mode"], data["pgPercentage"], data["concurrency"], data["remoteItemChance"],
                 data["clearingHistories"]]),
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
