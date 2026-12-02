package cn.edu.sjtu.se.ipads.sonata.baselines.ticket;

import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class TicketRoutines {
    private final JdbcClient jdbcClient;
    private final DataSource dataSource;

    public TicketRoutines(DataSource dataSource) {
        this.dataSource = dataSource;
        jdbcClient = JdbcClient.create(dataSource);
    }

    // Called during setup, outside branch transactions. Each partition needs its own
    // relation so PostgreSQL sequential scans cannot create cross-partition SSI conflicts.
    public void prepare(int partitionId) {
        String table = tableName(partitionId);
        jdbcClient.sql("create table if not exists " + table
                + " (partition_id integer primary key, ticket bigint not null)").update();
    }

    public void reset(List<Integer> partitionIds) {
        partitionIds.forEach(TicketRoutines::tableName); // Validate before changing any tables.
        for (int partitionId : partitionIds) {
            prepare(partitionId);
            jdbcClient.sql("update " + tableName(partitionId) + " set ticket=0").update();
        }
    }

    public void reset() {
        List<Integer> partitionIds = new ArrayList<>();
        try (var connection = dataSource.getConnection();
                var tables = connection.getMetaData().getTables(connection.getCatalog(), connection.getSchema(),
                        "ticket_%", new String[]{"TABLE"})) {
            while (tables.next()) {
                String name = tables.getString("TABLE_NAME");
                if (name.matches("ticket_[0-9]+")) {
                    partitionIds.add(Integer.parseInt(name.substring("ticket_".length())));
                }
            }
        } catch (SQLException e) {
            throw new UncategorizedSQLException("List ticket tables", null, e);
        }
        reset(partitionIds);
    }

    private static String tableName(int partitionId) {
        if (partitionId < 0) {
            throw new IllegalArgumentException("Ticket partition ID must be nonnegative");
        }
        return "ticket_" + partitionId;
    }

    @SuppressWarnings("JpaQueryApiInspection")
    public void takeTicket(int partitionId, long assigned) {
        String table = tableName(partitionId);
        // Aborting instead of waiting for a held counter keeps subtransactions on different databases from deadlocking
        Optional<Long> current = jdbcClient
                .sql("select ticket from " + table + " where partition_id = :p for update nowait")
                .param("p", partitionId)
                .query(Long.class)
                .optional();
        if (current.isEmpty()) {
            // We might be the first to take ticket, in this case, just insert a row
            int result = jdbcClient.sql("insert into " + table + " (partition_id, ticket) VALUES (:p, :t)")
                    .param("t", assigned)
                    .param("p", partitionId)
                    .update();
            if (result != 1) {
                throw new RuntimeException("Ticket insert failed; %d row(s) affected".formatted(result));
            }
        } else {
            if (current.get() > assigned) {
                throw new TicketSerializationException(assigned, current.get());
            }

            int result = jdbcClient.sql("update " + table + " set ticket = :t where partition_id = :p")
                    .param("t", assigned)
                    .param("p", partitionId)
                    .update();
            if (result != 1) {
                throw new RuntimeException("Ticket update failed; %d row(s) affected".formatted(result));
            }
        }
    }
}
