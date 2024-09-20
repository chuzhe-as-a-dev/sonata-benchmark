package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk;

import java.io.IOException;

public interface Dumper {

    String DbName = "sonata";

    String dumpFile(int warehouses);

    void dump(int warehouses) throws IOException, InterruptedException;

}
