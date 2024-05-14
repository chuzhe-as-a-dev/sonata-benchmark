package cn.edu.sjtu.se.ipads.services;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.Optional;

@Service
public class PgService {

    private final JdbcClient jdbcClient;

    public PgService(@Qualifier("pgDataSource") DataSource postgresqlDataSource) {
        this.jdbcClient = JdbcClient.create(postgresqlDataSource);
    }

    public Optional<Integer> getValueFor(String key) {
        return jdbcClient.sql("Select v From test where pk=:pk").param("pk", key).query(Integer.class).optional();
    }

    @Transactional(value = "pgTxManager", isolation = Isolation.SERIALIZABLE)
    public void setValueForTwice(String key, int value) {
        jdbcClient.sql("Update test Set v=:val Where pk=:pk").param("val", value).param("pk", key).update();
        jdbcClient.sql("Update test Set v=:val Where pk=:pk").param("val", value).param("pk", key).update();
    }
}
