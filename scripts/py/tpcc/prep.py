#!/usr/bin/env python3

from py.tpcc import utils

utils.reset_and_dump(warehouses=20, mode="LOCAL_TXN")
utils.reset_and_dump(warehouses=20, mode="EPOXY")
utils.reset_and_dump(warehouses=20, mode="SCALAR", skipItemLoad=False, concurrency=16)
utils.restore(warehouses=20, mode="LOCAL_TXN")
utils.restore(warehouses=20, mode="EPOXY")
utils.restore(warehouses=20, mode="SCALAR")