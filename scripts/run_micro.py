#!/usr/bin/env python3

import requests
import json


def print_header():
    fields = [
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
    print(",".join(fields))


def print_row(duration_in_sec, json_result):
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

    print(",".join([part_to_csv(json_result["entries"]["success"]), part_to_csv(json_result["entries"]["failure"])]))


def to_iso8601_seconds(duration_in_sec):
    return "PT" + str(duration_in_sec) + "S"


def from_iso8601_seconds(duration_in_iso8601):
    return int(duration_in_iso8601[2:-1])


url = "http://localhost:8080/micro/benchmark"
data = {
    "mode": "TXN",
    "warmUp": to_iso8601_seconds(5),
    "duration": to_iso8601_seconds(20),
    "coolDown": to_iso8601_seconds(5),
    "concurrency": 1,
    "pgPercentage": 100,
    "tableSize": 100000,
    "branchesPerTxn": 1,
    "readsPerBranch": 1,
    "writesPerBranch": 1,
}

print_header()

for mode in ["TXN", "NO_TXN"]:
    data["mode"] = mode

    for pg_percentage in [0, 100, 50]:
        data["pgPercentage"] = pg_percentage

        # for concurrency in [1]:
        for concurrency in [1, 4, 8, 12, 16]:
            data["concurrency"] = concurrency

            # for branch_num in [1]:
            for branch_num in [1, 2, 4, 8]:
                data["branchesPerTxn"] = branch_num

                for reads, writes in [(5, 5)]:
                    data["readsPerBranch"] = reads
                    data["writesPerBranch"] = writes

                    response = requests.post(url, data=data)
                    json_result = json.loads(response.text)

                    if response.status_code == 200:
                        print(",".join(
                            [mode, str(pg_percentage), str(concurrency), str(branch_num), str(reads), str(writes)]),
                            end=",")
                        print_row(
                            from_iso8601_seconds(data["duration"]),
                            json_result,
                        )
                    elif json_result["warning"] is not None and len(json_result["warning"]) != 0:
                        print(json_result["warning"])
                    else:
                        print("Non-200 response but no warning")
                        print(response.text)
