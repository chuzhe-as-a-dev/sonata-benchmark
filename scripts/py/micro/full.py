#!/usr/bin/env python3

import copy

from py import common
from py.micro import micro
from py.micro.ranges import ranges

URL_PREFIX = "http://localhost:4778/micro"
ALL_MODES = ["TICKET", "SCALAR", "EPOXY", "GLOBAL_TXN", "LOCAL_TXN"]

def set_concurrency(config, concurrency):
    config["concurrency"] = ("Concurrency", concurrency)


def set_concurrency_centered_at(config, center, step=10, steps=2):
    begin = center - step * steps
    end = center + step * steps + 1
    if begin < 1:
        begin = 1
    if begin >= end:
        print("Error: begin >= end")
        exit(1)

    set_concurrency(config, range(begin, end, step))


def add_single_branch(variants, pre_set_init=True):
    branch_num = 1
    table_size = 1000000
    base = {
        "branchesPerTxn": ("Branches", [branch_num]),
        "tableSize": ("Table Size", [table_size]),
        "skewness": ("Skew", [0.5]),
    }

    for m in ranges["ratios"]["modes"]:
        for p in ranges["ratios"]["modes"][m]:
            for w in ranges["ratios"]["modes"][m][p]:
                if common.check_done(ranges["ratios"]["done"], [m, p, w]):
                    continue

                config = copy.deepcopy(base) | {
                    "mode": ("Mode", [m]),
                    "readsPerBranch": ("Reads", [12 - w]),
                    "writesPerBranch": ("Writes", [w]),
                    "pgPercentage": ("PG %", [p]),
                }

                range_params = ranges["ratios"]["modes"][m][p][w]
                config["concurrency"] = ("Concurrency", list(range(*range_params)))

                before_set = None
                if pre_set_init:
                    before_set = lambda branch_num=branch_num, table_size=table_size, m=m: micro.init(tables=branch_num, tableSize=table_size, mode=m)
                variants.append(common.RunSet(config, before_set, None))


def add_multi_branch(variants, pre_set_init=False):
    table_size = 1000000
    base = {
        "readsPerBranch": ("Reads", [6]),
        "writesPerBranch": ("Writes", [6]),
        "pgPercentage": ("PG %", [50]),
        "tableSize": ("Table Size", [table_size]),
        "skewness": ("Skew", [0.5]),
    }

    for m in ALL_MODES:
        for b in [2, 4, 6, 8]:
            if common.check_done(ranges["branches"]["done"], [m, b]):
                continue

            config = copy.deepcopy(base) | {
                "mode": ("Mode", [m]),
                "branchesPerTxn": ("Branches", [b]),
            }

            range_params = ranges["branches"]["modes"][m][b]
            config["concurrency"] = ("Concurrency", [1] + list(range(*range_params)))

            before_set = None
            if pre_set_init:
                before_set = lambda b=b, table_size=table_size, m=m : micro.init(tables=b, tableSize=table_size, mode=m)
            
            variants.append(common.RunSet(config, before_set, None))


def add_sizes(variants, pre_set_init=False):
    branch_num = 2
    base = {
        "branchesPerTxn": ("Branches", [branch_num]),
        "readsPerBranch": ("Reads", [6]),
        "writesPerBranch": ("Writes", [6]),
        "pgPercentage": ("PG %", [50]),
        "skewness": ("Skew", [0.5]),
    }

    for m in ALL_MODES:
        for s in [100, 1000, 10000, 100000]:
            if common.check_done(ranges["sizes"]["done"], [m, s]):
                continue

            config = copy.deepcopy(base) | {
                "mode": ("Mode", [m]),
                "tableSize": ("Table Size", [s]),
            }

            range_params = ranges["sizes"]["modes"][m][s]
            config["concurrency"] = ("Concurrency", [1] + list(range(*range_params)))

            if (s == 100 and m != "SCALAR") and (m == "LOCAL_TXN" or m == "GLOBAL_TXN"):
                config["measure"] = ("Duration", [240])

            before_set = None
            if pre_set_init:
                before_set = lambda branch_num=branch_num, s=s, m=m: micro.init(tables=branch_num, tableSize=s, mode=m)

            variants.append(common.RunSet(config, before_set, None))


def add_skewness(variants, pre_set_init=False):
    branch_num = 2
    table_size = 10000
    base = {
        "branchesPerTxn": ("Branches", [branch_num]),
        "readsPerBranch": ("Reads", [0]),
        "writesPerBranch": ("Writes", [12]),
        "pgPercentage": ("PG %", [50]),
        "tableSize": ("Table Size", [table_size]),
    }

    for m in ranges["skewness"]["modes"]:
        for s in ranges["skewness"]["modes"][m]:
            if common.check_done(ranges["skewness"]["done"], [m, s]):
                continue

            config = copy.deepcopy(base) | {
                "mode": ("Mode", [m]),
                "skewness": ("Skew", [s]),
            }

            range_params = ranges["skewness"]["modes"][m][s]
            config["concurrency"] = ("Concurrency", [1] + list(range(*range_params)))

            before_set = None
            if pre_set_init:
                before_set = lambda branch_num=branch_num, s=table_size, m=m: micro.init(tables=branch_num, tableSize=s, mode=m)

            variants.append(common.RunSet(config, before_set, None))

def add_compare(variants, pre_set_init=False):
    branch_num = 1
    mode = "GLOBAL_TXN"
    base = {
        "branchesPerTxn": ("Branches", [branch_num]),
        "skewness": ("Skew", [0.5]),
        "mode": ("Mode", [mode]),
    }

    for p in ranges["compare"]["pg%"]:
        for s in ranges["compare"]["pg%"][p]:
            for r,w in ranges["compare"]["pg%"][p][s]:
                if common.check_done(ranges["compare"]["done"], [p, s, (r, w)]):
                    continue

                config = copy.deepcopy(base) | {
                    "pgPercentage": ("PG %", [p]),
                    "tableSize": ("Table Size", [s]),
                    "readsPerBranch": ("Reads", [r]),
                    "writesPerBranch": ("Writes", [w]),
                }

                range_params = ranges["compare"]["pg%"][p][s][(r,w)]
                conc = list(range(*range_params))
                if 1 not in conc: 
                    conc = [1] + conc
                config["concurrency"] = ("Concurrency", conc)

                before_set = None
                if pre_set_init:
                    before_set = lambda table_size=s: micro.init(tables=branch_num, tableSize=table_size, mode=mode)

                variants.append(common.RunSet(config, before_set, None))


if __name__ == "__main__":
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    common.mysql_druid_warm_up("http://localhost:4778/micro/run")

    base = {
        "initDb": ("Init", [False]),
        "warmUp":   ("Warm Up",   [30]),
        "measure":  ("Duration",  [120]),
        "coolDown": ("Cool Down", [10]),
    }

    variants = []
    add_single_branch(variants, pre_set_init=False)
    add_multi_branch(variants, pre_set_init=False)
    add_sizes(variants, pre_set_init=False)
    add_skewness(variants, pre_set_init=False)
    add_compare(variants, pre_set_init=True)

    # Always run a dry run first
    common.run_benchmark_sets(URL_PREFIX + "/run", base, variants, dry=True)
    common.run_benchmark_sets(URL_PREFIX + "/run", base, variants)
