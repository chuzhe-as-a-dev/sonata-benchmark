package cn.edu.sjtu.se.ipads.sonata.benchmark.base;

import static cn.edu.sjtu.se.ipads.sonata.util.TimedRunner.runWithTiming;

public class RootService extends OutboundService {
    public void prepareDummyTable() {
        runWithTiming(() -> {
            mysqlRestClient.post().uri("/helper/populate-dummy-table/mysql").retrieve().toBodilessEntity();
            pgRestClient.post().uri("/helper/populate-dummy-table/pg").retrieve().toBodilessEntity();
        }, "populating dummy table", getClass());
    }
}
