package cn.edu.sjtu.se.ipads.sonata;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.concurrent.Callable;

public class Routines {
    public static void timeIt(Runnable runnable, String name, Class<?> clazz) {
        long start = System.currentTimeMillis();
        runnable.run();
        long end = System.currentTimeMillis();
        Logger logger = LoggerFactory.getLogger(clazz);
        logger.info("Finished {} in {} ms", name, end - start);
    }

    public static <T> T timeIt(Callable<T> callable, String name, Class<?> clazz) throws Exception {
        long start = System.currentTimeMillis();
        T result = callable.call();
        long end = System.currentTimeMillis();
        Logger logger = LoggerFactory.getLogger(clazz);
        logger.info("Finished {} in {} ms", name, end - start);
        return result;
    }

    public static void cleanMysqlBinLogs(JdbcClient jdbcClient) {
        // Purge binary logs to avoid out-of-disk-space
        // language=MySQL
        jdbcClient.sql("purge binary logs before now()").update();
    }
}
