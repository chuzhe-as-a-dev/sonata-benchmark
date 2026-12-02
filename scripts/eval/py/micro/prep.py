#!/usr/bin/env python3

import argparse

from .. import common
from . import utils

MODES = ["NO_TXN", "LOCAL_TXN", "GLOBAL_TXN", "TICKET", "EPOXY", "SCALAR"]


def main():
    parser = argparse.ArgumentParser(
        description="Prepare a Micro benchmark dataset: SCALAR restores its dump, or loads and dumps it if there is "
                    "none; other modes drop and reload the tables",
    )
    parser.add_argument("--execute", action="store_true", help="perform the preparation; default is a dry run")
    parser.add_argument("--base-url", default="http://localhost:4778", help="Sonata server base URL")
    parser.add_argument("--mode", default="SCALAR", choices=MODES)
    parser.add_argument("--table-count", type=int, default=1, help="at least the branches per transaction of the runs")
    parser.add_argument("--table-size", type=int, default=1000)
    args = parser.parse_args()

    if not args.execute:
        print(f"DRY-RUN mode={args.mode}, tables={args.table_count}, tableSize={args.table_size}")
        return

    dataset = dict(base_url=args.base_url, tables=args.table_count, tableSize=args.table_size, mode=args.mode)
    if args.mode == "SCALAR":
        utils.prepare_dataset(**dataset)
    else:
        utils.init(drop=True, **dataset)


if __name__ == "__main__":
    main()
