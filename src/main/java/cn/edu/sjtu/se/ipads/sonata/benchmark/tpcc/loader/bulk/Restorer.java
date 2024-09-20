package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk;

import java.io.IOException;

public interface Restorer {

    String dumpFile(int warehouses);

    void restore(int warehouses) throws IOException, InterruptedException;

}
