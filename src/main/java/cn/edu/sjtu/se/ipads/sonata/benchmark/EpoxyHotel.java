package cn.edu.sjtu.se.ipads.sonata.benchmark;

import io.seata.spring.annotation.GlobalTransactional;
import org.postgresql.util.PGobject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/epoxy-hotel")
public class EpoxyHotel {
    private static final int numHotels = 100;
    private static final int numCustomers = 100;

    private static final int threadPoolSize = 6;
    private static final int threadWarmupInMs = 5000;  // First 5 seconds of request would be warm-up requests.
    private static final Collection<Long> searchLatenciesInNs = new ConcurrentLinkedQueue<>();
    private static final Collection<Long> reserveLatenciesInNs = new ConcurrentLinkedQueue<>();

    private final Logger logger = LoggerFactory.getLogger(EpoxyHotel.class);

    private final JdbcClient mysqlClient;
    private final JdbcClient pgClient;

    enum Protocol {NO_TXN, XA_TXN, SONATA}


    public EpoxyHotel(@Qualifier("mysqlDataSource") DataSource mysqlDataSource,
                      @Qualifier("pgDataSource") DataSource pgDataSource) {
        this.mysqlClient = JdbcClient.create(mysqlDataSource);
        this.pgClient = JdbcClient.create(pgDataSource);
    }

    @PostMapping("/init")
    public void init() throws SQLException {
        mysqlClient.sql("drop table if exists hotels").update();
        mysqlClient.sql("""
                create table hotels (
                  `id` int primary key not null,
                  `name` varchar(1000) not null,
                  `available_rooms` int not null )""").update();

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

        long loadStart = System.currentTimeMillis();

        for (int hotelNum = 0; hotelNum < numHotels; hotelNum++) {
            int longitude = ThreadLocalRandom.current().nextInt(0, 90);
            int latitude = ThreadLocalRandom.current().nextInt(0, 90);

            PGobject point = new PGobject();
            point.setType("spoint");
            point.setValue(String.format("( %dd, %dd )", longitude, latitude));

            mysqlClient.sql("insert into hotels (id, name, available_rooms) values (:id, :name, :rooms)")
                    .param("id", hotelNum)
                    .param("name", "hotel" + hotelNum)
                    .param("rooms", Integer.MAX_VALUE)
                    .update();
            pgClient.sql("insert into epoxy_hotel.hotels (id, point) values (:id, :point)")
                    .param("id", hotelNum)
                    .param("point", point)
                    .update();
        }
        pgClient.sql("create index hotels_point_index on epoxy_hotel.hotels using brin (point)").update();

        logger.info("Done loading hotel database in {}ms", System.currentTimeMillis() - loadStart);
    }

    @PostMapping("/run")
    public void run(
            @RequestParam(value = "interval", defaultValue = "1000") Integer intervalInUs,
            @RequestParam(value = "duration", defaultValue = "5") Integer durationInSec,
            @RequestParam(value = "search", defaultValue = "80") int percentageSearch,
            @RequestParam(value = "reserve", defaultValue = "20") int percentageReserve,
            @RequestParam(value = "protocol", defaultValue = "NO_TXN") Protocol protocol) throws SQLException {
        assert (percentageSearch + percentageReserve == 100);

        init();

        AtomicInteger reservationIDs = new AtomicInteger(0);
        long startTimeInMs = System.currentTimeMillis();
        long endTimeInMs = startTimeInMs + (durationInSec * 1000 + threadWarmupInMs);
        try (ExecutorService threadPool = Executors.newFixedThreadPool(threadPoolSize)) {
            Runnable r = () -> {
                try {
                    ThreadLocalRandom random = ThreadLocalRandom.current();
                    long t0 = System.nanoTime();
                    int chooser = random.nextInt(100);
                    if (chooser < percentageSearch) {
                        int longitude = random.nextInt(0, 90);
                        int latitude = random.nextInt(0, 90);
                        switch (protocol) {
                            case NO_TXN -> searchHotel(longitude, latitude);
                            case XA_TXN -> throw new RuntimeException("XA_TXN not supported yet");
                            case SONATA -> searchHotelTxn(longitude, latitude);
                        }
                        searchLatenciesInNs.add(System.nanoTime() - t0);
                    } else {
                        int reservationID = reservationIDs.getAndIncrement();
                        int hotelID = random.nextInt(numHotels);
                        int customerID = random.nextInt(numCustomers);
                        switch (protocol) {
                            case NO_TXN -> makeReservation(reservationID, hotelID, customerID);
                            case XA_TXN -> throw new RuntimeException("XA_TXN not supported yet");
                            case SONATA -> makeReservationTxn(reservationID, hotelID, customerID);
                        }
                        reserveLatenciesInNs.add(System.nanoTime() - t0);
                    }
                } catch (SQLException e) {
                    throw new RuntimeException(e);
                }
            };

            // Note: ScheduledThreadPoolExecutor simplifies request pacing, but it may spawn unlimited number of
            // threads. This behavior may or may not be desired.
            while (System.currentTimeMillis() < endTimeInMs) {
                long t = System.nanoTime();
                if (System.currentTimeMillis() - startTimeInMs < threadWarmupInMs) {
                    searchLatenciesInNs.clear();
                    reserveLatenciesInNs.clear();
                }
                threadPool.submit(r);
                while (System.nanoTime() - t < intervalInUs.longValue() * 1000) {
                    // Busy-spin
                }
            }

            long elapsedTimeInMs = (System.currentTimeMillis() - startTimeInMs) - threadWarmupInMs;

            logger.info("[Epoxy Hotel] Duration: {}ms\tSubmit Interval: {}μs ========", elapsedTimeInMs, intervalInUs);
            List<Long> searchLatenciesInUs = searchLatenciesInNs.stream().map(i -> i / 1000).sorted().collect(Collectors.toList());
            List<Long> reserveLatenciesInUs = reserveLatenciesInNs.stream().map(i -> i / 1000).sorted().collect(Collectors.toList());
            statistics(searchLatenciesInUs, elapsedTimeInMs, "Search");
            statistics(reserveLatenciesInUs, elapsedTimeInMs, "Reserve");
        } finally {
            logger.info("[Epoxy Hotel] All queries finished in {}ms (including {}ms warmup)", System.currentTimeMillis() - startTimeInMs, threadWarmupInMs);
        }
    }

    @GlobalTransactional
    @PostMapping("search-txn")
    private Iterable<Integer> searchHotelTxn(int longitude, int latitude) throws SQLException {
        return searchHotel(longitude, latitude);
    }

    @GlobalTransactional
    private boolean makeReservationTxn(int reservationID, int hotelID, int customerID) {
        return makeReservation(reservationID, hotelID, customerID);
    }

    private Iterable<Integer> searchHotel(int longitude, int latitude) throws SQLException {
        PGobject point = new PGobject();
        point.setType("spoint");
        point.setValue(String.format("( %dd, %dd )", longitude, latitude));

        List<Integer> hotelIds = pgClient.sql("""
                        select id
                        from epoxy_hotel.hotels
                        where point <-> :point < pi()/2
                        order by point <-> :point
                        limit 5""")
                .param("point", point)
                .query(Integer.class)
                .list();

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

    private boolean makeReservation(int reservationID, int hotelID, int customerID) {
        int rooms = mysqlClient.sql("select available_rooms from hotels where id=:id")
                .param("id", hotelID)
                .query(Integer.class)
                .single();
        if (rooms <= 0) {
            logger.warn("Hotel {} is out of rooms!!", hotelID);
            return false;
        }

        mysqlClient.sql("update hotels set available_rooms=:rooms where id=:id")
                .param("rooms", rooms - 1)
                .param("id", hotelID)
                .update();
        pgClient.sql("insert into epoxy_hotel.reservations (id, hotel_id, customer_id) values (:id, :hotel, :customer)")
                .param("id", reservationID)
                .param("hotel", hotelID)
                .param("customer", customerID)
                .update();
        return true;
    }

    private void statistics(List<Long> latenciesInUs, long elapsedTimeInMs, String op) {
        int numOp = latenciesInUs.size();
        if (numOp > 0) {
            long average = latenciesInUs.stream().mapToLong(i -> i).sum() / numOp;
            double throughput = (double) numOp * 1000.0 / elapsedTimeInMs;
            long p50 = latenciesInUs.get(numOp / 2);
            long p99 = latenciesInUs.get((numOp * 99) / 100);
            long max = latenciesInUs.getLast();
            logger.info("[{}] Total Ops: {}, TPS: {}, Average: {}μs, p50: {}μs, p99: {}μs, max: {}μs", op, numOp, String.format("%.01f", throughput), average, p50, p99, max);
        } else {
            logger.info("[{}] No op done", op);
        }
    }
}
