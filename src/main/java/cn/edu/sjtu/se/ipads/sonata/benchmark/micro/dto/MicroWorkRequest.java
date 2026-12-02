package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto;

import cn.edu.sjtu.se.ipads.sonata.role.SonataRole;

import java.util.List;

public record MicroWorkRequest(List<TargetedBranch> branches) {
    public record TargetedBranch(boolean pg, BranchRequest branch) {
        public SonataRole targetService() {
            return pg ? SonataRole.PG_SERVICE : SonataRole.MYSQL_SERVICE;
        }
    }
}
