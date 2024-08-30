package cn.edu.sjtu.se.ipads.sonata.benchmark.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.BenchmarkProperties;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import io.seata.spring.annotation.GlobalTransactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@RestController
@RequestMapping("/epoxy-hotel")
public class HotelController {
    private final Logger logger = LoggerFactory.getLogger(HotelController.class);

    private final RestClient aggregateClient;
    private final RestClient mysqlClient;
    private final RestClient pgClient;
    private final HotelMysqlService hotelMysqlService;
    private final HotelPgService hotelPgService;

    public enum Mode {NO_TXN, TXN}


    public HotelController(HotelMysqlService hotelMysqlService,
                           HotelPgService hotelPgService,
                           RestClient.Builder builder,
                           SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                           BenchmarkProperties benchmarkProperties,
                           ServerProperties serverProperties) {
        // Used when being requested as db service provider
        this.hotelMysqlService = hotelMysqlService;
        this.hotelPgService = hotelPgService;

        // avoid global customization
        RestClient.Builder builderClone = builder.clone().requestInterceptor(seataRestTemplateInterceptor);

        // Used when being requested as business logic provider
        this.aggregateClient = builderClone.baseUrl("http://" + benchmarkProperties.getAggregateServiceHost() + ":" + serverProperties.getPort())
                .build();
        this.mysqlClient = builderClone.baseUrl("http://" + benchmarkProperties.getMysqlServiceHost() + ":" + serverProperties.getPort())
                .build();
        this.pgClient = builderClone.baseUrl("http://" + benchmarkProperties.getPgServiceHost() + ":" + serverProperties.getPort())
                .build();
    }

    @PostMapping("/init")
    public void init(int numHotels) throws SQLException {
        long loadStart = System.currentTimeMillis();
        hotelMysqlService.init(numHotels);
        hotelPgService.init(numHotels);
        logger.info("Done loading hotel database in {}ms", System.currentTimeMillis() - loadStart);
    }

    @PostMapping("/run")
    public String run(@RequestParam(value = "num_hotels", defaultValue = "100") int numHotels,
                      @RequestParam(value = "num_customers", defaultValue = "100") int numCustomers,
                      @RequestParam(value = "warmup", defaultValue = "5") long warmupInSec,
                      @RequestParam(value = "duration", defaultValue = "5") long durationInSec,
                      @RequestParam(value = "qps", defaultValue = "100") int qps,
                      @RequestParam(value = "thread_pool", defaultValue = "16") int threadPoolSize,
                      @RequestParam(value = "search", defaultValue = "80") int percentageSearch,
                      @RequestParam(value = "reserve", defaultValue = "20") int percentageReserve,
                      @RequestParam(value = "mode", defaultValue = "NO_TXN") Mode mode) throws SQLException {
        assert (percentageSearch + percentageReserve == 100);

        init(numHotels);

        AtomicInteger reservationIds = new AtomicInteger(0);
        Collection<Long> searchLatenciesInNs = new ConcurrentLinkedQueue<>();
        Collection<Long> reserveLatenciesInNs = new ConcurrentLinkedQueue<>();
        long startTimeInMs = System.currentTimeMillis();
        long endTimeInMs = startTimeInMs + (durationInSec + warmupInSec) * 1000;

        String summary = "";
        AtomicBoolean stop = new AtomicBoolean(false);

        try (ExecutorService threadPool = Executors.newFixedThreadPool(threadPoolSize)) {
            Runnable r = () -> {
                try {
                    ThreadLocalRandom random = ThreadLocalRandom.current();
                    long t0 = System.nanoTime();
                    int chooser = random.nextInt(100);
                    if (chooser < percentageSearch) {
                        int longitude = random.nextInt(0, 90);
                        int latitude = random.nextInt(0, 90);

                        MultiValueMap<String, Integer> params = new LinkedMultiValueMap<>();
                        params.add("longitude", longitude);
                        params.add("latitude", latitude);

                        switch (mode) {
                            case NO_TXN -> aggregateClient.post()
                                    .uri("/epoxy-hotel/search")
                                    .body(params)
                                    .retrieve()
                                    .toBodilessEntity();
                            case TXN -> aggregateClient.post()
                                    .uri("/epoxy-hotel/search-txn")
                                    .body(params)
                                    .retrieve()
                                    .toBodilessEntity();
                        }
                        searchLatenciesInNs.add(System.nanoTime() - t0);
                    } else {
                        int reservationId = reservationIds.getAndIncrement();
                        int hotelId = random.nextInt(numHotels);
                        int customerId = random.nextInt(numCustomers);

                        MultiValueMap<String, Integer> params = new LinkedMultiValueMap<>();
                        params.add("reservationId", reservationId);
                        params.add("hotelId", hotelId);
                        params.add("customerId", customerId);

                        boolean ok = false;
                        switch (mode) {
                            case NO_TXN -> ok = Boolean.TRUE.equals(aggregateClient.post()
                                    .uri("/epoxy-hotel/reserve")
                                    .body(params)
                                    .retrieve()
                                    .body(Boolean.class));
                            case TXN -> ok = Boolean.TRUE.equals(aggregateClient.post()
                                    .uri("/epoxy-hotel/reserve-txn")
                                    .body(params)
                                    .retrieve()
                                    .body(Boolean.class));
                        }

                        if (ok) {
                            reserveLatenciesInNs.add(System.nanoTime() - t0);
                        }
                    }
                } catch (Exception e) {
                    stop.set(true);
                }
            };

            // Note: ScheduledThreadPoolExecutor simplifies request pacing, but it may spawn unlimited number of
            // threads. This behavior may or may not be desired.
            while (System.currentTimeMillis() < endTimeInMs) {
                long t = System.nanoTime();
                if (System.currentTimeMillis() - startTimeInMs < warmupInSec * 1000) {
                    searchLatenciesInNs.clear();
                    reserveLatenciesInNs.clear();
                }
                if (stop.get()) {
                    break;
                } else {
                    threadPool.submit(r);
                }

                while (System.nanoTime() - t < 1000000000 / qps) {
                    // Busy-spin
                }
            }

            long elapsedTimeInMs = (System.currentTimeMillis() - startTimeInMs) - warmupInSec * 1000;

            summary += String.format("[Epoxy Hotel] Duration: %ds, Submit QPS: %d, Mode: %s ========\n",
                    elapsedTimeInMs / 1000,
                    qps,
                    mode);
            List<Long> searchLatenciesInUs = searchLatenciesInNs.stream()
                    .map(i -> i / 1000)
                    .sorted()
                    .collect(Collectors.toList());
            List<Long> reserveLatenciesInUs = reserveLatenciesInNs.stream()
                    .map(i -> i / 1000)
                    .sorted()
                    .collect(Collectors.toList());
            List<Long> aggregate = Stream.concat(searchLatenciesInUs.stream(), reserveLatenciesInUs.stream())
                    .sorted()
                    .toList();
            summary += statistics(searchLatenciesInUs, elapsedTimeInMs, "Search");
            summary += statistics(reserveLatenciesInUs, elapsedTimeInMs, "Reserve");
            summary += statistics(aggregate, elapsedTimeInMs, "Overall");
        } finally {
            summary += String.format("[Epoxy Hotel] All queries finished in %ds (including %ds warmup)\n",
                    (System.currentTimeMillis() - startTimeInMs) / 1000,
                    warmupInSec);
        }

        return summary;
    }

    @PostMapping("search-txn")
    @GlobalTransactional(timeoutMills = 1000)
    public Iterable<Integer> searchHotelTxn(int longitude, int latitude) {
        return searchHotel(longitude, latitude);
    }

    @PostMapping("reserve-txn")
    @GlobalTransactional(timeoutMills = 1000)
    public boolean makeReservationTxn(int reservationId, int hotelId, int customerId) {
        return makeReservation(reservationId, hotelId, customerId);
    }

    @PostMapping("search")
    public Iterable<Integer> searchHotel(int longitude, int latitude) {
        MultiValueMap<String, Integer> params = new LinkedMultiValueMap<>();
        params.add("longitude", longitude);
        params.add("latitude", latitude);
        ArrayList<Integer> hotelIds = pgClient.post()
                .uri("/epoxy-hotel/search-pg")
                .body(params)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
        assert hotelIds != null;
        if (hotelIds.isEmpty()) {
            return new ArrayList<>();
        }

        return mysqlClient.post()
                .uri("/epoxy-hotel/search-mysql")
                .body(hotelIds)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
    }

    @PostMapping("reserve")
    public boolean makeReservation(int reservationId, int hotelId, int customerId) {
        try {
            boolean available = Boolean.TRUE.equals(mysqlClient.post()
                    .uri("/epoxy-hotel/reserve-mysql")
                    .body(hotelId)
                    .retrieve()
                    .body(Boolean.class));
            if (!available) {
                return false;
            }
        } catch (PessimisticLockingFailureException e) {
            logger.info("MySQL locking failed (likely due to deadlock)");
            return false;
        } catch (RestClientResponseException e) {
            logger.info("Reservation failed at MySQL (likely due to deadlock)");
            return false;
        }

        MultiValueMap<String, Integer> params = new LinkedMultiValueMap<>();
        params.add("reservationId", reservationId);
        params.add("hotelId", hotelId);
        params.add("customerId", customerId);
        pgClient.post().uri("/epoxy-hotel/reserve-pg").body(params).retrieve().toBodilessEntity();
        return true;
    }

    @PostMapping("search-pg")
    public List<Integer> searchHotelPg(int longitude, int latitude) throws SQLException {
        return hotelPgService.searchHotelPg(longitude, latitude);
    }

    @PostMapping("search-mysql")
    public List<Integer> searchHotelMysql(@RequestBody ArrayList<Integer> hotelIds) {
        return hotelMysqlService.searchHotelMysql(hotelIds);
    }

    @PostMapping("reserve-pg")
    public void makeReservationPg(int reservationId, int hotelId, int customerId) {
        hotelPgService.makeReservationPg(reservationId, hotelId, customerId);
    }

    @PostMapping("reserve-mysql")
    public boolean makeReservationMysql(@RequestBody int hotelId) {
        return hotelMysqlService.makeReservationMysql(hotelId);
    }

    private String statistics(List<Long> latenciesInUs, long elapsedTimeInMs, String op) {
        int numOp = latenciesInUs.size();
        if (numOp > 0) {
            long average = latenciesInUs.stream().mapToLong(i -> i).sum() / numOp;
            double throughput = (double) numOp * 1000.0 / elapsedTimeInMs;
            long p50 = latenciesInUs.get(numOp / 2);
            long p99 = latenciesInUs.get((numOp * 99) / 100);
            long max = latenciesInUs.getLast();
            return String.format("[%s] Total Ops: %d, QPS: %.01f, Average: %dμs, p50: %dμs, p99: %dμs, max: %dμs\n",
                    op,
                    numOp,
                    throughput,
                    average,
                    p50,
                    p99,
                    max);
        } else {
            return String.format("[%s] No op done\n", op);
        }
    }
}
