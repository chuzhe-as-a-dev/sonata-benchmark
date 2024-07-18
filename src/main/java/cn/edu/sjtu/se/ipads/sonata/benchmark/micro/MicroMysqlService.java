package cn.edu.sjtu.se.ipads.sonata.benchmark.micro;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestBody;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;

@Service
public class MicroMysqlService {
    private final JdbcClient mysqlClient;

    public MicroMysqlService(@Qualifier("mysqlDataSource") DataSource mysqlDataSource) {
        this.mysqlClient = JdbcClient.create(mysqlDataSource);
    }

    public void init(int tableSize) {
        mysqlClient.sql("drop table if exists micro").update();
        mysqlClient.sql("""
                create table hotels (
                  `key`   int not null primary key,
                  `value` int not null )""").update();

        for (int rowId = 0; rowId < tableSize; rowId++) {
            mysqlClient.sql("insert into micro (key, value) values (:key, :value)")
                    .param("key", rowId)
                    .param("value", 0)
                    .update();
        }
    }

    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public List<Integer> searchHotelMysql(List<Integer> hotelIds) {
        List<Integer> availableHotels = new ArrayList<>();
        for (Integer id : hotelIds) {
            int rooms = mysqlClient.sql("select available_rooms from hotels where id=:id")
                    .param("id", id)
                    .query(Integer.class)
                    .single();
            if (rooms > 0) {
                availableHotels.add(id);
            }
        }

        return availableHotels;
    }

    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public boolean makeReservationMysql(@RequestBody int hotelId) {
        int rooms = mysqlClient.sql("select available_rooms from hotels where id=:id for update")
                .param("id", hotelId)
                .query(Integer.class)
                .single();
        if (rooms <= 0) {
            logger.warn("Hotel {} is out of rooms!!", hotelId);
            return false;
        }

        mysqlClient.sql("update hotels set available_rooms=:rooms where id=:id")
                .param("rooms", rooms - 1)
                .param("id", hotelId)
                .update();
        return true;
    }
}
