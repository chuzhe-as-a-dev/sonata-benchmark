package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public interface Dumper {

    String dumpFile(int warehouses);

    default boolean isRestorable(int warehouses) {
        try {
            Path path = Path.of(dumpFile(warehouses));
            return Files.isRegularFile(path) && Files.size(path) > 0;
        } catch (IOException e) {
            return false;
        }
    }

    void dump(int warehouses) throws IOException, InterruptedException;

}
