package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util;

import java.text.SimpleDateFormat;

public class Constants {
    public static final String[] NAME_TOKENS = {"BAR", "OUGHT", "ABLE", "PRI", "PRES", "ESE", "ANTI", "CALLY", "ATION", "EING"};

    public static final String TERMINAL_PREFIX = "Term-";

    public static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    public static final int ITEM_COUNT = 100000; // tpc-c std = 100,000
    public static final int DIST_PER_WH = 10; // tpc-c std = 10
    public static final int CUST_PER_DIST = 3000; // tpc-c std = 3,000

    /**
     * An invalid item id used to roll back a new order transaction.
     */
    public static final int INVALID_ITEM_ID = -12345;

    public static final int FIRST_UNPROCESSED_O_ID = 2101;

    public static final float INITIAL_WH_YTD = 300000;
    public static final float INITIAL_DIST_YTD = 30000;
    public static final float INITIAL_CUST_BALANCE = -10;
    public static final float INITIAL_CUST_YTD = 10;
    public static final int INITIAL_CUST_PAY_CNT = 1;

}
