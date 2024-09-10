package cn.edu.sjtu.se.ipads.sonata.benchmark.epoxy;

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
public class HotelMysqlService {
    private final Logger logger = LoggerFactory.getLogger(HotelMysqlService.class);

    private final JdbcClient mysqlClient;

    public HotelMysqlService(@Qualifier("mysqlSeataDataSource") DataSource mysqlDataSource) {
        this.mysqlClient = JdbcClient.create(mysqlDataSource);
    }

    public void init(int numHotels) {
        mysqlClient.sql("drop table if exists hotels").update();
        mysqlClient.sql("""
                create table hotels (
                  `id` int primary key not null,
                  `name` varchar(1000) not null,
                  `available_rooms` int not null )""").update();

        for (int hotelNum = 0; hotelNum < numHotels; hotelNum++) {
            mysqlClient.sql("insert into hotels (id, name, available_rooms) values (:id, :name, :rooms)")
                    .param("id", hotelNum)
                    .param("name", "hotel" + hotelNum)
                    .param("rooms", Integer.MAX_VALUE)
                    .update();
        }
    }

    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE)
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

    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE)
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
