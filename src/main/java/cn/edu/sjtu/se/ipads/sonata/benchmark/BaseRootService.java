package cn.edu.sjtu.se.ipads.sonata.benchmark;

public class BaseRootService extends BaseService {
    public void prepareDummyTable() {
        runWithTiming(() -> {
            mysqlRestClient.post().uri("/helper/populate-dummy-table/mysql").retrieve().toBodilessEntity();
            pgRestClient.post().uri("/helper/populate-dummy-table/pg").retrieve().toBodilessEntity();
        }, "populating dummy table");
    }
}
