package cn.edu.sjtu.se.ipads.sonata.epoxy.dto;

public record WithBranchResult<T>(T wrapped, BranchResult branchResult) {
}
