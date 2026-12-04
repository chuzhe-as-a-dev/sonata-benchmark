#!/usr/bin/env python3

import argparse

from .. import common

MODES = ["NO_TXN", "LOCAL_TXN", "GLOBAL_TXN", "TICKET", "EPOXY", "SCALAR"]

PARAMS = [
    common.Param("mode", "Mode", str, default="SCALAR", choices=tuple(MODES)),
    common.Param("warmUp", "Warm Up", int, default=2),
    common.Param("measure", "Duration", int, default=2),
    common.Param("interval", "Interval", float, default=10),
    common.Param("tableSize", "Table Size", int, default=1000),
    common.Param("branchesPerTxn", "Branches", int, default=1),
    common.Param("readsPerBranch", "Reads", int, default=5),
    common.Param("writesPerBranch", "Writes", int, default=5),
    common.Param("pgPercentage", "PG %", int, default=50),
    common.Param("skewness", "Skew", float, default=0.5),
    common.Param("concurrency", "Concurrency", int, required=False,
                 help="run closed loop with this many workers"),
    common.Param("offeredLoad", "Offered Load", int, required=False,
                 help="run open loop at this many workflow arrivals per second"),
]

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--execute", action="store_true", help="send requests; default is a dry run")
    parser.add_argument("--base-url", default="http://localhost:4778", help="Sonata server base URL")
    parser.add_argument("--snapshot", help="before every run, restart the cluster from this snapshot")
    common.add_params(parser, PARAMS)
    common.add_result_arguments(parser)
    args = parser.parse_args()

    options = common.resolve_params(parser, PARAMS, args)
    if ("concurrency" in options) == ("offeredLoad" in options):
        parser.error("exactly one of concurrency and offeredLoad must be set, by its flag or by --sweep")

    common.run_experiment(
        "py.micro.run",
        args.base_url.rstrip("/") + "/micro/run",
        options,
        (lambda _: common.restart_cluster_from_snapshot(args.snapshot)) if args.snapshot else None,
        args.execute,
        args.exp_name,
        args.results_root,
    )
