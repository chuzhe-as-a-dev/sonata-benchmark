#!/usr/bin/env python3

import argparse
import itertools

from .. import common
from . import utils

CATEGORY_MODES = {"jdbc": "GLOBAL_TXN", "epoxy": "EPOXY", "scalar": "SCALAR"}
# Initializing, flushing and copying a dataset of many warehouses outlasts the playbooks' usual deadline
RUN_TIMEOUT = 1800


def main():
    parser = argparse.ArgumentParser(
        description="Save a snapshot of a freshly loaded TPC-C dataset for every category and warehouse count, "
                    "skipping the snapshots that exist; deletes the cluster's current data and leaves it stopped",
    )
    parser.add_argument("--execute", action="store_true", help="prepare the snapshots; default is a dry run")
    parser.add_argument("--base-url", default="http://localhost:4778", help="Sonata server base URL")
    parser.add_argument("--categories", nargs="+", choices=tuple(CATEGORY_MODES), default=list(CATEGORY_MODES))
    parser.add_argument("--warehouse-counts", nargs="+", type=int, default=[2, 4, 10, 40])
    args = parser.parse_args()

    existing = common.snapshot_names()
    for category, warehouses in itertools.product(args.categories, args.warehouse_counts):
        snapshot = f"tpcc-{category}-{warehouses}"
        if snapshot in existing:
            print(f"{snapshot} exists")
            continue
        if not args.execute:
            print(f"DRY-RUN {snapshot}")
            continue

        print(f"Preparing {snapshot}")
        common.run_playbooks("stop.yml", run_timeout=RUN_TIMEOUT)
        common.run_playbooks("snapshot-utils.yml", tag="clear-data", run_timeout=RUN_TIMEOUT)
        common.run_playbooks("deploy.yml", run_timeout=RUN_TIMEOUT)
        utils.init(base_url=args.base_url, warehouses=warehouses, mode=CATEGORY_MODES[category])
        # Every run needs the dummy tables, and would otherwise populate them after each restore
        common.post(args.base_url.rstrip("/") + "/sonata/populate-dummy-tables").raise_for_status()
        common.run_playbooks("snapshot-utils.yml", tag="shrink-logs", run_timeout=RUN_TIMEOUT)
        common.run_playbooks("stop.yml", run_timeout=RUN_TIMEOUT)
        common.run_playbooks("snapshot-utils.yml", tag="save", snapshot=snapshot, run_timeout=RUN_TIMEOUT)


if __name__ == "__main__":
    main()
