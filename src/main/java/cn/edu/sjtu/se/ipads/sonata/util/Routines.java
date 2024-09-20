package cn.edu.sjtu.se.ipads.sonata.util;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.concurrent.Callable;

@Slf4j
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

    public static void cleanMysqlXaTxns(JdbcClient jdbcClient) {
        // No dangling prepared transactions
        // language=MySQL
        var prepared = jdbcClient.sql("xa recover").query().listOfRows();
        if (!prepared.isEmpty()) {
            log.warn("{} prepared and uncommitted transaction(s) in MySQL, aborting them", prepared.size());
        }
        for (var row : prepared) {
            String data = (String) row.get("data");
            long gtrid_length = (long) row.get("gtrid_length");
            String gtrid = data.substring(0, Math.toIntExact(gtrid_length));
            String bqual = data.substring(Math.toIntExact(gtrid_length));
            long formatId = (long) row.get("formatId");

            jdbcClient.sql(/* language=MySQL */ "xa rollback :gtrid, :bqual, :format_id")
                    .param("gtrid", gtrid)
                    .param("bqual", bqual)
                    .param("format_id", formatId)
                    .update();
        }
    }

    public static void cleanPgXaTxns(JdbcClient jdbcClient) {
        // language=PostgreSQL
        var preparedGids = jdbcClient.sql("select gid from pg_prepared_xacts").query(String.class).list();
        if (!preparedGids.isEmpty()) {
            log.warn("{} prepared and uncommitted transaction(s) in PostgreSQL, aborting them", preparedGids.size());
        }
        for (var gid : preparedGids) {
            // language=PostgreSQL
            jdbcClient.sql("rollback prepared '%s'".formatted(gid)).update(); // cannot run as prepared stmt
        }
    }
}
