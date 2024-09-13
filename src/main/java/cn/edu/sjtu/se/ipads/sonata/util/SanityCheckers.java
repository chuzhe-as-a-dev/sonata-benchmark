package cn.edu.sjtu.se.ipads.sonata.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;

@Slf4j
public class SanityCheckers {
    public static void mysqlInitCheck(JdbcClient jdbcClient) {
        // Purge binary logs to avoid out-of-disk-space
        // language=MySQL
        jdbcClient.sql("purge binary logs before now()").update();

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

    public static void pgInitCheck(JdbcClient jdbcClient) {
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
