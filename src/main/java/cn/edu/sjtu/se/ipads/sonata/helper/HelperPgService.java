package cn.edu.sjtu.se.ipads.sonata.helper;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.TicketRoutines;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.PreparedStatement;
import java.sql.SQLException;

@Service
public class HelperPgService {
    private final JdbcClient jdbcClient;
    private final JdbcTemplate jdbcTemplate;
    private final String dummyTableName;
    private final int dummyTableSize;

    private final TicketRoutines ticketRoutines;

    public HelperPgService(@Qualifier("pgSeataDataSource") DataSource pgDataSource, SonataProperties properties) {
        this.jdbcClient = JdbcClient.create(pgDataSource);
        this.jdbcTemplate = new JdbcTemplate(pgDataSource);
        this.dummyTableName = properties.getSonataPgDummyTable();
        this.dummyTableSize = properties.getSonataDummyTableSize();
        this.ticketRoutines = new TicketRoutines(pgDataSource);
    }

    public void populateDummyTable() {
        int existingSize = jdbcClient.sql("select count(*) from \"" + dummyTableName + "\"")
                .query(Integer.class)
                .single();
        if (existingSize < dummyTableSize) {
            jdbcTemplate.batchUpdate("insert into \"" + dummyTableName + "\" (key, value) values (?, ?)",
                    new BatchPreparedStatementSetter() {
                        @Override
                        public void setValues(@NonNull PreparedStatement ps, int i) throws SQLException {
                            ps.setInt(1, existingSize + i);
                            ps.setInt(2, 0);
                        }

                        @Override
                        public int getBatchSize() {
                            return dummyTableSize - existingSize;
                        }
                    });
        }
    }

    public void resetTickets() {
        ticketRoutines.reset();
    }

}
