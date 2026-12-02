package cn.edu.sjtu.se.ipads.sonata.benchmark.base;

public record AttemptResult<T>(AttemptOutcome outcome, T value) {
}
