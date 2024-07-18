package cn.edu.sjtu.se.ipads.sonata.benchmark.micro;

import org.postgresql.util.PGobject;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class MicroPgService {
    private final JdbcClient pgClient;

    public MicroPgService(@Qualifier("pgDataSource") DataSource pgDataSource) {
        this.pgClient = JdbcClient.create(pgDataSource);
    }

    public void init(int tableSize) throws SQLException {
        pgClient.sql("drop table if exists public.micro").update();
        pgClient.sql("""
                create table public.micro (
                  key   integer not null primary key,
                  value integer not null )""").update();

        for (int rowId = 0; rowId < tableSize; rowId++) {
            pgClient.sql("insert into public.micro (key, value) values (:key, :value)")
                    .param("key", rowId)
                    .param("value", 0)
                    .update();
        }
    }

    @Transactional(value = "pgTxManager", isolation = Isolation.SERIALIZABLE)
    public List<Integer> searchHotelPg(int longitude, int latitude) throws SQLException {
        PGobject point = new PGobject();
        point.setType("spoint");
        point.setValue(String.format("( %dd, %dd )", longitude, latitude));

        return pgClient.sql("""
                        select id
                        from epoxy_hotel.hotels
                        where point <-> :point < pi()/2
                        order by point <-> :point
                        limit 5""")
                .param("point", point)
                .query(Integer.class)
                .list();
    }

    @Transactional(value = "pgTxManager", isolation = Isolation.SERIALIZABLE)
    public void makeReservationPg(int reservationId, int hotelId, int customerId) {
        pgClient.sql("insert into epoxy_hotel.reservations (id, hotel_id, customer_id) values (:id, :hotel, :customer)")
                .param("id", reservationId)
                .param("hotel", hotelId)
                .param("customer", customerId)
                .update();
    }
}
