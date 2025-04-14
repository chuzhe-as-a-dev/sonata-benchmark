from py import common
from py.tpcc import utils
from py.tpcc.ranges import ranges


URL_PREFIX = "http://localhost:4778/tpcc"
ALL_MODES = ["TICKET", "SCALAR", "EPOXY", "GLOBAL_TXN", "LOCAL_TXN"]


def add_two_node_sets(variants):
    for m in ranges["two_node"]["modes"]:
        for wh in ranges["two_node"]["modes"][m]:
            if common.check_done(ranges["two_node"]["done"], [m, wh]):
                continue

            first_set_added = False
            for pt in ranges["two_node"]["modes"][m][wh]:
                range_params = ranges["two_node"]["modes"][m][wh][pt]
                if not first_set_added:
                    utils.add_set(variants, m, wh, pt, range_params)
                    first_set_added = True
                else:
                    # Skip database init
                    utils.add_set(variants, m, wh, pt, range_params, pre_set_func=lambda: None)


def add_scale(variants):
    for m in ranges["scale"]["modes"]:
        first_set_added = False
        for wh, pt in ranges["scale"]["modes"][m]:
            if common.check_done(ranges["scale"]["done"], [m, (wh,pt)]):
                continue

            range_params = ranges["scale"]["modes"][m][(wh,pt)]
            if not first_set_added:
                utils.add_set(variants, m, wh, pt, range_params)
                first_set_added = True
            else:
                # Skip database init
                utils.add_set(variants, m, wh, pt, range_params, pre_set_func=lambda: None)


if __name__ == "__main__":
    # A warm-up request to bypass Druid MySqlUtils concurrency bug...
    utils.mysql_druid_warm_up("localhost")

    base_options = {
        "initDb": ("Init", [False]),
        "clearHistories": ("Clear", [True]),
        "warmUp": ("Warm", [30]),
        "measure": ("Measure", [120]),
        "coolDown": ("Cool", [10]),
        "newOrderPercentage": ("NO%", [45]),  # 45
        "paymentPercentage": ("PAY%", [43]),  # 43
        "orderStatusPercentage": ("OS%", [4]),  # 4
        "deliveryPercentage": ("DEL%", [4]),  # 4
        "stockLevelPercentage": ("SL%", [4]),  # 4
        "pgPercentage": ("PG%", [50]),  # 0, 100, 50
        "remoteItemChance": ("Remote Item Prob", [1]),  # 0, 100, 50
    }

    variants = []
    add_two_node_sets(variants)
    add_scale(variants)

    common.run_benchmark_sets(URL_PREFIX + "/run", base_options, variants, dry=True)
    common.run_benchmark_sets(URL_PREFIX + "/run", base_options, variants)