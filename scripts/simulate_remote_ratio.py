#!/usr/bin/env python3

import argparse
import random


def simulate_once(w, r):
    num_items = random.randint(5, 15)
    remote_warehouses = set()
    for _ in range(num_items):
        # Remote item
        if random.randint(0, 99) < r:
            # Pick a random warehouse that is different from the local one (0)
            while True and w > 1:
                warehouse = random.randint(0, w - 1)
                if warehouse != 0:
                    remote_warehouses.add(warehouse)
                    break
    return len(remote_warehouses)


def simulate(w, r, i):
    print("Simulating...")

    remote_count = 0
    remote_branch_count_distribution = []
    for _ in range(i):
        branches = simulate_once(w, r)
        remote_branch_count_distribution.append(branches)
        if branches > 0:
            remote_count += 1

    print(
        f"Average number of branches: {1 + sum(remote_branch_count_distribution) / i:.2f}"
    )
    print(f"Multi-branch new-order ratio: {remote_count / i * 100:.1f}%")
    if remote_count > 0:
        print(
            f"Average number of branches among multi-branch new-order: {1 + sum(remote_branch_count_distribution) / remote_count:.2f}"
        )


def main(args):
    w = args.w
    r = args.r
    i = args.i
    print(f"Number of warehouses: {w}")
    print(f"Remote item probability: {r}")
    print(f"Number of iterations: {i}")
    simulate(w, r, i)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Simulate remote ratio")
    parser.add_argument("-w", type=int, help="Number of warehouses")
    parser.add_argument("-r", type=int, default=1, help="Remote item probability")
    parser.add_argument("-i", type=int, default=100000, help="Number of iterations")
    args = parser.parse_args()
    main(args)
