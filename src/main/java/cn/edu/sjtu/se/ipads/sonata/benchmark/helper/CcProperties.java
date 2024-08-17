package cn.edu.sjtu.se.ipads.sonata.benchmark.helper;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "sonata.cc")
public class CcProperties {
    private int dummyTableSize;
    private String mysqlDummyTable;
    private String pgDummyTable;

    public int getDummyTableSize() {
        return dummyTableSize;
    }

    public void setDummyTableSize(int dummyTableSize) {
        this.dummyTableSize = dummyTableSize;
    }

    public String getMysqlDummyTable() {
        return mysqlDummyTable;
    }

    public void setMysqlDummyTable(String mysqlDummyTable) {
        this.mysqlDummyTable = mysqlDummyTable;
    }

    public String getPgDummyTable() {
        return pgDummyTable;
    }

    public void setPgDummyTable(String pgDummyTable) {
        this.pgDummyTable = pgDummyTable;
    }
}
