#!/usr/bin/env python3

import argparse

from .. import common

MODES = ["NO_TXN", "LOCAL_TXN", "GLOBAL_TXN", "TICKET", "EPOXY", "SCALAR"]

PARAMS = [
    common.Param("warmUp", "Warm", int, default=10),
    common.Param("measure", "Measure", int, default=20),
    common.Param("interval", "Interval", float, default=10),
    common.Param("newOrderPercentage", "NO%", int, default=45),
    common.Param("paymentPercentage", "PAY%", int, default=43),
    common.Param("orderStatusPercentage", "OS%", int, default=4),
    common.Param("deliveryPercentage", "DEL%", int, default=4),
    common.Param("stockLevelPercentage", "SL%", int, default=4),
    common.Param("pgPercentage", "PG%", int, default=50),
    common.Param("remoteItemChance", "Remote Item Prob", int, default=1),
    common.Param("mode", "Mode", str, default="GLOBAL_TXN", choices=tuple(MODES)),
    common.Param("warehouses", "WH#", int, default=10, flag="--warehouse-count"),
    common.Param("partitions", "PT#", int, default=10, flag="--partition-count"),
    common.Param("terminals", "Terminals", int, help="run with this many terminals"),
    common.Param("offeredLoad", "Offered Load", int, required=False,
                 help="run open loop at this many transaction arrivals per second instead of closed loop"),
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

    mix_parameters = [
        "newOrderPercentage", "paymentPercentage", "orderStatusPercentage",
        "deliveryPercentage", "stockLevelPercentage",
    ]
    for run_options in common.expand_options(options):
        if sum(run_options[name] for name in mix_parameters) != 100:
            parser.error("TPC-C transaction percentages must add up to 100 for every sweep combination")

    common.run_experiment(
        "py.tpcc.run",
        args.base_url.rstrip("/") + "/tpcc/run",
        options,
        (lambda _: common.restart_cluster_from_snapshot(args.snapshot)) if args.snapshot else None,
        args.execute,
        args.exp_name,
        args.results_root,
    )
