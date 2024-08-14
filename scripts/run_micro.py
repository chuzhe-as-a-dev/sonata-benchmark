#!/usr/bin/env python3

import requests
import json


def print_header():
    fields = [
        "PG Percentage",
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


def print_row(
        pg_percentage,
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
                str(pg_percentage),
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

for pg_percentage in [0, 100, 50]:
    data["pgPercentage"] = pg_percentage

    # for concurrency in [1, 4, 8, 12, 16]:
    for concurrency in [1]:
        data["concurrency"] = concurrency

        # for branch_num in [1]:
        for branch_num in [1, 5, 10, 20]:
            data["branchesPerTxn"] = branch_num

            for reads, writes in [(5, 5)]:
                data["readsPerBranch"] = reads
                data["writesPerBranch"] = writes

                response = requests.post(url, data=data)
                json_result = json.loads(response.text)

                if response.status_code == 200:
                    print_row(
                        pg_percentage,
                        concurrency,
                        branch_num,
                        reads,
                        writes,
                        from_iso8601_seconds(data["duration"]),
                        json_result,
                    )
                elif (
                    json_result["warning"] is not None
                    and len(json_result["warning"]) != 0
                ):
                    print(json_result["warning"])
                else:
                    print("Non-200 response but no warning")
                    print(response.text)
