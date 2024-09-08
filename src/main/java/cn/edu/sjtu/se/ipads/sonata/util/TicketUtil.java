package cn.edu.sjtu.se.ipads.sonata.util;

import cn.edu.sjtu.se.ipads.sonata.exception.TicketSerializationException;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.util.Optional;

public class TicketUtil {
    private final JdbcClient jdbcClient;

    public TicketUtil(DataSource dataSource) {
        jdbcClient = JdbcClient.create(dataSource);
    }

    public void reset() {
        // noinspection SqlWithoutWhere
        jdbcClient.sql("update ticket set ticket=0").update();
    }

    public void takeTicket(int partitionId, long assigned) {
        Optional<Long> current = jdbcClient.sql("select ticket from ticket where partition_id = :p for update")
                .param("p", partitionId)
                .query(Long.class)
                .optional();
        if (current.isEmpty()) {
            // We might be the first to take ticket, in this case, just insert a row
            int result = jdbcClient.sql("insert into ticket (partition_id, ticket) VALUES (:p, :t)")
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

            int result = jdbcClient.sql("update ticket set ticket = :t where partition_id = :p")
                    .param("t", assigned)
                    .param("p", partitionId)
                    .update();
            if (result != 1) {
                throw new RuntimeException("Ticket update failed; %d row(s) affected".formatted(result));
            }
        }
    }
}
