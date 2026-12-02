#!/usr/bin/env python3

import argparse

from .. import common
from . import utils

MODES = ["NO_TXN", "LOCAL_TXN", "GLOBAL_TXN", "TICKET", "EPOXY", "SCALAR"]


def main():
    parser = argparse.ArgumentParser(
        description="Prepare a TPC-C dataset: restore its dump, or load and dump it if there is none",
    )
    parser.add_argument("--execute", action="store_true", help="perform the preparation; default is a dry run")
    parser.add_argument("--base-url", default="http://localhost:4778", help="Sonata server base URL")
    parser.add_argument("--mode", default="GLOBAL_TXN", choices=MODES)
    parser.add_argument("--warehouse-count", type=int, default=10)
    args = parser.parse_args()

    if not args.execute:
        print(f"DRY-RUN mode={args.mode}, warehouses={args.warehouse_count}")
        return

    utils.prepare_dataset(base_url=args.base_url, warehouses=args.warehouse_count, mode=args.mode)


if __name__ == "__main__":
    main()
