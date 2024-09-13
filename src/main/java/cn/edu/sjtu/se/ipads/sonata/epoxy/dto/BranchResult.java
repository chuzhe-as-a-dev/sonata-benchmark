package cn.edu.sjtu.se.ipads.sonata.epoxy.dto;

import java.util.List;
import java.util.Map;

public record BranchResult(boolean success, Map<String, List<String>> writtenKeys) {
}
