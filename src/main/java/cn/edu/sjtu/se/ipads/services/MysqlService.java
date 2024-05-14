package cn.edu.sjtu.se.ipads.services;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.Optional;

@Service
public class MysqlService {

    private final JdbcClient jdbcClient;

    public MysqlService(@Qualifier("mysqlDataSource") DataSource mysqlDataSource) {
        this.jdbcClient = JdbcClient.create(mysqlDataSource);
    }

    public Optional<Integer> getValueFor(String key) {
        return jdbcClient.sql("Select val From test where pk=:pk").param("pk", key).query(Integer.class).optional();
    }

    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public void setValueForTwice(String key, int value) {
        jdbcClient.sql("Update test Set val=:val Where pk=:pk").param("val", value).param("pk", key).update();
        jdbcClient.sql("Update test Set val=:val Where pk=:pk").param("val", value).param("pk", key).update();
    }
}
