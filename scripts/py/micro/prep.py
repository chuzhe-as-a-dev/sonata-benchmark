#!/usr/bin/env python3

import micro

# micro.init(tables=1, tableSize=1000000, mode="SCALAR")
# micro.init(tables=2, tableSize=1000000, mode="SCALAR")
# micro.init(tables=4, tableSize=1000000, mode="SCALAR")
# micro.init(tables=6, tableSize=1000000, mode="SCALAR")
# micro.init(tables=8, tableSize=1000000, mode="SCALAR")
# micro.dump(tables=8, tableSize=1000000, mode="SCALAR")


micro.restore(tables=8, tableSize=1000000, mode="SCALAR")
