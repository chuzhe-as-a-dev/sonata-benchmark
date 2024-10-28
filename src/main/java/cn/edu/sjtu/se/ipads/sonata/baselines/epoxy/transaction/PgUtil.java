package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class PgUtil {

    public static long parseXmin(String snapshotString) {
        return Long.parseLong(snapshotString.split(":")[0]);
    }

    public static long parseXmax(String snapshotString) {
        return Long.parseLong(snapshotString.split(":")[1]);
    }

    public static List<Long> parseActiveTransactions(String snapshotString) {
        String[] splitString = snapshotString.split(":");
        if (splitString.length == 3) {
            return Arrays.stream(snapshotString.split(":")[2].split(","))
                    .map(Long::parseLong)
                    .collect(Collectors.toList());
        } else {
            return new ArrayList<>();
        }
    }
}
