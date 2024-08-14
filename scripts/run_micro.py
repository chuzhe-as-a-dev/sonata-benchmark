#!/usr/bin/env python

import requests
import json


def print_header():
    fields = [
        "Concurrency",
        "Branches",
        "Reads",
        "Writes",
        "Success TPS",
        "Success Avg (ms)",
        "Success P50 (ms)",
        "Success P90 (ms)",
        "Success P99 (ms)",
        "Success Max (ms)",
        "Success TPS",
        "Success Avg (ms)",
        "Success P50 (ms)",
        "Success P90 (ms)",
        "Success P99 (ms)",
        "Success Max (ms)",
    ]
    print(",".join(fields))


def print_row(
        concurrency,
        branchesPerTxn,
        readsPerBranch,
        writesPerBranch,
        duration_in_sec,
        json_result,
):
    def part_to_csv(part):
        if part["totalOps"] != 0:
            return ",".join(
                [
                    str(part["totalOps"] / duration_in_sec),
                    str(part["latency"]["avg"]),
                    str(part["latency"]["p50"]),
                    str(part["latency"]["p90"]),
                    str(part["latency"]["p99"]),
                    str(part["latency"]["max"]),
                ]
            )
        else:
            return ",".join(["", "", "", "", "", ""])

    print(
        ",".join(
            [
                str(concurrency),
                str(branchesPerTxn),
                str(readsPerBranch),
                str(writesPerBranch),
                part_to_csv(json_result["entries"]["success"]),
                part_to_csv(json_result["entries"]["failure"]),
            ]
        )
    )


def to_iso8601_seconds(duration_in_sec):
    return "PT" + str(duration_in_sec) + "S"


def from_iso8601_seconds(duration_in_iso8601):
    return int(duration_in_iso8601[2:-1])


url = "http://localhost:8080/micro/benchmark"
data = {
    "mode": "TXN",
    "warmUp": to_iso8601_seconds(0),
    "duration": to_iso8601_seconds(1),
    "coolDown": to_iso8601_seconds(0),
    "concurrency": 1,
    "pgPercentage": 100,
    "tableSize": 10000,
    "branchesPerTxn": 1,
    "readsPerBranch": 1,
    "writesPerBranch": 1,
}

print_header()
# for concurrency in [1, 4, 8, 12, 16]:
for concurrency in [1]:
    # for branch_num in [1, 5, 10, 20]:
    for branch_num in [1]:
        for reads, writes in [(5, 5)]:
            data["branchesPerTxn"] = branch_num
            data["readsPerBranch"] = reads
            data["writesPerBranch"] = writes

            response = requests.post(url, data=data)
            json_result = json.loads(response.text)

            if response.status_code == 200:
                print_row(
                    concurrency,
                    branch_num,
                    reads,
                    writes,
                    from_iso8601_seconds(data["duration"]),
                    json_result,
                )
            elif json_result["warning"] is not None and len(json_result["warning"]) != 0:
                print(json_result["warning"])
            else:
                print("Non-200 response but no warning")
                print(response.text)
