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
public class HelperMysqlService {
    private final JdbcClient jdbcClient;
    private final JdbcTemplate jdbcTemplate;
    private final String dummyTableName;
    private final int dummyTableSize;

    private final TicketRoutines ticketRoutines;

    public HelperMysqlService(@Qualifier("mysqlSeataDataSource") DataSource mysqlDataSource,
            HelperProperties properties) {
        this.jdbcClient = JdbcClient.create(mysqlDataSource);
        this.jdbcTemplate = new JdbcTemplate(mysqlDataSource);
        this.dummyTableName = properties.getSonataMysqlDummyTable();
        this.dummyTableSize = properties.getSonataDummyTableSize();
        this.ticketRoutines = new TicketRoutines(mysqlDataSource);
    }

    public void populateDummyTable() {
        int existingSize = jdbcClient.sql("select count(*) from `" + dummyTableName + "`")
                .query(Integer.class)
                .single();
        if (existingSize < dummyTableSize) {
            jdbcTemplate.batchUpdate("insert into `" + dummyTableName + "` (`key`, value) values (?, ?)",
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
