package cn.edu.sjtu.se.ipads.sonata.baselines.sonata;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

@Service
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
public class SonataMysqlService {
    private final JdbcClient jdbcClient;
    private final JdbcTemplate jdbcTemplate;
    private final String dummyTableName;
    private final int dummyTableSize;


    public SonataMysqlService(@Qualifier("mysqlSeataDataSource") DataSource mysqlDataSource,
            SonataDummyTableProperties properties) {
        this.jdbcClient = JdbcClient.create(mysqlDataSource);
        this.jdbcTemplate = new JdbcTemplate(mysqlDataSource);
        this.dummyTableName = properties.dummyTable();
        this.dummyTableSize = properties.dummyTableSize();
    }

    public void populateDummyTable() {
        List<Integer> cntMinMax = jdbcClient.sql("select count(*), min(`key`), max(`key`) from `" + dummyTableName + "`")
                .query((rs, rowNum) -> List.of(rs.getInt(1), rs.getInt(2), rs.getInt(3)))
                .single();
        int existingSize = cntMinMax.getFirst();
        int min = cntMinMax.get(1);
        int max = cntMinMax.get(2);

        boolean noGap = max - min <= existingSize;
        boolean startFromZero = min == 0;
        if (!noGap || !startFromZero) {
            jdbcClient.sql("delete from `" + dummyTableName + "`").update();
            existingSize = 0;
        }

        if (existingSize < dummyTableSize) {
            int offset = existingSize;
            jdbcTemplate.batchUpdate("insert into `" + dummyTableName + "` (`key`, value) values (?, ?)",
                    new BatchPreparedStatementSetter() {
                        @Override
                        public void setValues(@NonNull PreparedStatement ps, int i) throws SQLException {
                            ps.setInt(1, offset + i);
                            ps.setInt(2, 0);
                        }

                        @Override
                        public int getBatchSize() {
                            return dummyTableSize - offset;
                        }
                    });
        }
    }


}
