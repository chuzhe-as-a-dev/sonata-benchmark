package cn.edu.sjtu.se.ipads.sonata.benchmark.base;

import cn.edu.sjtu.se.ipads.sonata.util.Routines;

public class RootService extends OutboundService {
    public void prepareDummyTable() {
        Routines.timeIt(() -> {
            mysqlRestClient.post().uri("/helper/populate-dummy-table/mysql").retrieve().toBodilessEntity();
            pgRestClient.post().uri("/helper/populate-dummy-table/pg").retrieve().toBodilessEntity();
        }, "populating dummy table", getClass());
    }
}
