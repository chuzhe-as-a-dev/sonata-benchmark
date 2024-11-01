package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto;

import java.util.List;

public record BranchRequest(int tableId, List<Integer> readSet, List<Integer> writeSet) {
}
