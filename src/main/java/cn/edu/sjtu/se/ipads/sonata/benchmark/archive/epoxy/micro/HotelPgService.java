package cn.edu.sjtu.se.ipads.sonata.benchmark.archive.epoxy.micro;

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
public class HotelPgService {
    private final JdbcClient pgClient;

    public HotelPgService(@Qualifier("pgSeataDataSource") DataSource pgDataSource) {
        this.pgClient = JdbcClient.create(pgDataSource);
    }

    public void init(int numHotels) throws SQLException {
        pgClient.sql("create schema if not exists epoxy_hotel").update();
        pgClient.sql("drop table if exists epoxy_hotel.hotels").update();
        pgClient.sql("""
                create table epoxy_hotel.hotels (
                  id integer primary key not null,
                  point spoint not null )""").update();

        pgClient.sql("drop table if exists epoxy_hotel.reservations").update();
        pgClient.sql("""
                create table epoxy_hotel.reservations (
                  id integer primary key not null,
                  hotel_id integer not null,
                  customer_id integer not null )""").update();

        for (int hotelNum = 0; hotelNum < numHotels; hotelNum++) {
            int longitude = ThreadLocalRandom.current().nextInt(0, 90);
            int latitude = ThreadLocalRandom.current().nextInt(0, 90);

            PGobject point = new PGobject();
            point.setType("spoint");
            point.setValue(String.format("( %dd, %dd )", longitude, latitude));

            pgClient.sql("insert into epoxy_hotel.hotels (id, point) values (:id, :point)")
                    .param("id", hotelNum)
                    .param("point", point)
                    .update();
        }
        pgClient.sql("create index hotels_point_index on epoxy_hotel.hotels using brin (point)").update();
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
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

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void makeReservationPg(int reservationId, int hotelId, int customerId) {
        pgClient.sql("insert into epoxy_hotel.reservations (id, hotel_id, customer_id) values (:id, :hotel, :customer)")
                .param("id", reservationId)
                .param("hotel", hotelId)
                .param("customer", customerId)
                .update();
    }
}
