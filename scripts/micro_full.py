#!/usr/bin/env python3

import copy

import common
import micro

URL_PREFIX = "http://localhost:4778/micro"


def set_concurrency(config, concurrency):
    config["concurrency"] = ("Concurrency", concurrency)


def set_concurrency_centered_at(config, center, step=10, steps=3):
    begin = center - step * steps
    end = center + step * steps + 1
    if begin < 1:
        print("ERROR: center too small!")

    set_concurrency(config, range(begin, end, step))


def check_done(done, this_config: list):
    if done is True:
        return True
    if len(this_config) > 0 and this_config[0] in done:
        return check_done(done[this_config[0]], this_config[1:])
    return False


def add_single_branch(variants, done, peak_only=False):
    branch_num = 1
    table_size = 1000000
    base = {
        "branchesPerTxn": ("Branches", [branch_num]),
        "tableSize": ("Table Size", [table_size]),
    }

    # peak_centers[p][m][w] = center params
    peak_centers = {
        0: {
            "TICKET":     { 12: [4, 1],  8: [4, 1],  4: [4, 1],  0: [4, 1] },
            "EPOXY":      { 12: [40, 5], 8: [18, 1], 4: [16, 1], 0: [16, 1] },
            "LOCAL_TXN":  { 12: 160,     8: 150,     4: 100,     0: 100 },
            "GLOBAL_TXN": { 12: 130,     8: 120,     4: 60,      0: 40 }
        },
        100: {
            "TICKET":     { 12: [18, 1], 8: [19, 1], 4: [15, 1], 0: [16, 1] },
            "EPOXY":      { 12: [50, 5], 8: [30, 5], 4: [30, 5], 0: [20, 5] },
            "LOCAL_TXN":  { 12: 70,      8: 90,      4: 90,      0: 40 },
            "GLOBAL_TXN": { 12: 170,     8: 160,     4: 170,     0: 140 }
        }
    }

    for m in ["LOCAL_TXN", "GLOBAL_TXN", "TICKET", "EPOXY"]:
        for p in [0, 100]:
            for w in [0, 4, 8, 12]:
                config = copy.deepcopy(base) | {
                    "mode": ("Mode", [m]),
                    "readsPerBranch": ("Reads", [12 - w]),
                    "writesPerBranch": ("Writes", [w]),
                    "pgPercentage": ("PG %", [p]),
                }

                if peak_only:
                    center_params = peak_centers[p][m][w]
                    if isinstance(center_params, int):
                        set_concurrency_centered_at(config, center_params)
                    else:
                        set_concurrency_centered_at(config, *center_params)
                else:
                    if m == "TICKET":
                        if p == 0:
                            config["concurrency"] = ("Concurrency", list(range(1, 17)))
                        else:
                            config["concurrency"] = ("Concurrency", [1] + list(range(2, 33, 2)))
                    elif m == "EPOXY" and p == 0 and w != 12:  # mysql & reads
                        config["concurrency"] = ("Concurrency", [1] + list(range(2, 33, 2)))
                    else:
                        config["concurrency"] = ("Concurrency", [1] + list(range(10, 141, 10)))              

                if check_done(done, [m, p, w]):
                    continue

                variants.append((config, lambda: micro.drop(branch_num, table_size)))


def add_multi_branch(variants, done, peak_only=False):
    table_size = 1000000
    base = {
        "readsPerBranch": ("Reads", [6]),
        "writesPerBranch": ("Writes", [6]),
        "pgPercentage": ("PG %", [50]),
        "tableSize": ("Table Size", [table_size]),
    }

    # peak_centers[m][b] = center params
    peak_centers = {
        "TICKET":     { 2: [3, 1, 2], 4: [3, 1, 2], 6: [3, 1, 2], 8: [3, 1, 2] },
        "EPOXY":      { 2: [14, 1],   4: [12, 1],   6: [12, 1],   8: [13, 1] },
        "LOCAL_TXN":  { 2: 210,       4: 180,       6: 160,       8: 140 },
        "GLOBAL_TXN": { 2: 160,       4: 140,       6: 140,       8: 170 }
    }

    for m in ["LOCAL_TXN", "GLOBAL_TXN", "TICKET", "EPOXY"]:
        for b in [2, 4, 6, 8]:
            config = copy.deepcopy(base) | {
                "mode": ("Mode", [m]),
                "branchesPerTxn": ("Branches", [b]),
            }

            if peak_only:
                center_params = peak_centers[m][b]
                if isinstance(center_params, int):
                    set_concurrency_centered_at(config, center_params)
                else:
                    set_concurrency_centered_at(config, *center_params)
            else:
                if m == "TICKET":
                    config["concurrency"] = ("Concurrency", list(range(1, 17)) + list(range(18, 33, 2)))
                elif m == "EPOXY":
                    config["concurrency"] = ("Concurrency", [1] + list(range(2, 33, 2)))
                elif m == "LOCAL_TXN":
                    config["concurrency"] = ("Concurrency", [1] + list(range(10, 141, 10)) + list(range(160, 241, 20)))
                else:
                    config["concurrency"] = ("Concurrency", [1] + list(range(10, 141, 10)))

            if check_done(done, [m, b]):
                continue

            variants.append((config, lambda: micro.drop(b, table_size)))


def add_rw_branch(variants, done, peak_only=False):
    branch_num = 2
    base = {
        "branchesPerTxn": ("Branches", [branch_num]),
        "readsPerBranch": ("Reads", [6]),
        "writesPerBranch": ("Writes", [6]),
        "pgPercentage": ("PG %", [50]),
    }

    # peak_centers[m][s] = center params
    peak_centers = {
        "TICKET":     { 100: [4, 1], 1000: [4, 1],  10000: [4, 1],  100000: [4, 1] },
        "EPOXY":      { 100: [5, 1], 1000: [12, 1], 10000: [14, 1], 100000: [13, 1] },
        "LOCAL_TXN":  { 100: [7, 1], 1000: [55, 5], 10000: 180,     100000: 180 },
        "GLOBAL_TXN": { 100: [7, 1], 1000: [55, 5], 10000: 120,     100000: 120 }
    }

    for m in ["LOCAL_TXN", "GLOBAL_TXN", "TICKET", "EPOXY"]:
        for s in [100, 1000, 10000, 100000]:
            config = copy.deepcopy(base) | {
                "mode": ("Mode", [m]),
                "tableSize": ("Table Size", [s]),
            }

            if peak_only:
                center_params = peak_centers[m][s]
                if isinstance(center_params, int):
                    set_concurrency_centered_at(config, center_params)
                else:
                    set_concurrency_centered_at(config, *center_params)
            else:
                if s == 100 or m == "TICKET":
                    config["concurrency"] = ("Concurrency", list(range(1, 17)) + list(range(18, 33, 2)))
                elif m == "EPOXY":
                    config["concurrency"] = ("Concurrency", [1] + list(range(2, 33, 2)))
                elif m == "LOCAL_TXN":
                    config["concurrency"] = ("Concurrency", [1] + list(range(10, 141, 10)) + list(range(160, 241, 20)))
                else:
                    config["concurrency"] = ("Concurrency", [1] + list(range(10, 141, 10)))

            if s == 100 and (m == "LOCAL_TXN" or m == "GLOBAL_TXN"):
                config["measure"] = ("Duration", [240])

            if check_done(done, [m, s]):
                continue

            variants.append((config, lambda: micro.drop(branch_num, s)))


if __name__ == "__main__":
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    common.mysql_druid_warm_up("http://localhost:4778/micro/run")

    base = {
        "warmUp": ("Warm Up", [30]),
        "measure": ("Duration", [120]),
        "coolDown": ("Cool Down", [10]),
    }

    done = {
        "LOCAL_TXN": True,
        "GLOBAL_TXN": True,
        "TICKET": True,
        "EPOXY": True,
    }

    variants = []    
    add_single_branch(variants, done)
    add_single_branch(variants, done)
    add_single_branch(variants, done)
    
    add_multi_branch(variants, done)
    add_multi_branch(variants, done)
    add_multi_branch(variants, done)

    add_rw_branch(variants, done)
    add_rw_branch(variants, done)
    add_rw_branch(variants, done)

    common.run_benchmark_sets(URL_PREFIX + "/run", base, variants)
