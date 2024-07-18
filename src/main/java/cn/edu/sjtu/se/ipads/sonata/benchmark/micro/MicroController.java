package cn.edu.sjtu.se.ipads.sonata.benchmark.micro;

import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import io.seata.spring.annotation.GlobalTransactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.sql.SQLException;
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
@RequestMapping("/micro")
public class MicroController {
    private final Logger logger = LoggerFactory.getLogger(MicroController.class);

    private final RestClient aggregateClient;
    private final RestClient mysqlClient;
    private final RestClient pgClient;
    private final MicroMysqlService microMysqlService;
    private final MicroPgService microPgService;
    private final MicroProperties microProperties;

    public enum Mode {NO_TXN, TXN}

    public MicroController(MicroMysqlService microMysqlService, MicroPgService microPgService, RestClient.Builder builder, SeataRestTemplateInterceptor seataRestTemplateInterceptor, MicroProperties microProperties) {
        // Used when being requested as db service provider
        this.microMysqlService = microMysqlService;
        this.microPgService = microPgService;

        // avoid global customization
        RestClient.Builder builderClone = builder.clone().requestInterceptor(seataRestTemplateInterceptor);

        // Used when being requested as business logic provider
        this.microProperties = microProperties;
        this.aggregateClient = builderClone.baseUrl("http://" + this.microProperties.getAggregateServiceHost() + ":8080").build();
        this.mysqlClient = builderClone.baseUrl("http://" + this.microProperties.getMysqlServiceHost() + ":8080").build();
        this.pgClient = builderClone.baseUrl("http://" + this.microProperties.getPgServiceHost() + ":8080").build();
    }

    public void init(int tableSize) throws SQLException {
        long loadStart = System.currentTimeMillis();
        microMysqlService.init(tableSize);
        microPgService.init(tableSize);
        logger.info("Done loading micro database in {}ms", System.currentTimeMillis() - loadStart);
    }

    @PostMapping("/mysql-only")
    public String runMysql(
            @RequestParam(value = "table_size", defaultValue = "100") int tableSize,
            @RequestParam(value = "warmup", defaultValue = "5") long warmupInSec,
            @RequestParam(value = "duration", defaultValue = "5") long durationInSec,
            @RequestParam(value = "thread_pool", defaultValue = "16") int threadPoolSize,
            @RequestParam(value = "read", defaultValue = "80") int percentageRead,
            @RequestParam(value = "write", defaultValue = "20") int percentageWrite,
            @RequestParam(value = "mode", defaultValue = "NO_TXN") MicroController.Mode mode) throws SQLException {
        assert (percentageRead + percentageWrite == 100);
        init(tableSize);

        AtomicInteger reservationIds = new AtomicInteger(0);
        Collection<Long> searchLatenciesInNs = new ConcurrentLinkedQueue<>();
        Collection<Long> reserveLatenciesInNs = new ConcurrentLinkedQueue<>();
        long startTimeInMs = System.currentTimeMillis();
        long endTimeInMs = startTimeInMs + (durationInSec + warmupInSec) * 1000;

        String summary = "";
        AtomicBoolean stop = new AtomicBoolean(false);

        try (ExecutorService threadPool = Executors.newFixedThreadPool(threadPoolSize)) {
            Runnable r = () -> {
                ThreadLocalRandom random = ThreadLocalRandom.current();
                while (System.currentTimeMillis() < endTimeInMs) {
                    if (System.currentTimeMillis() - startTimeInMs < warmupInSec * 1000) {
                        searchLatenciesInNs.clear();
                        reserveLatenciesInNs.clear();
                    }

                    if (stop.get()) {
                        break;
                    }

                    try {
                        long t0 = System.nanoTime();
                        int chooser = random.nextInt(100);
                        if (chooser < percentageRead) {
                            int key = random.nextInt(0, tableSize);
                            MultiValueMap<String, Integer> params = new LinkedMultiValueMap<>();
                            params.add("key", key);
                            switch (mode) {
                                case NO_TXN ->
                                        aggregateClient.post().uri("/micro/search").body(params).retrieve().toBodilessEntity();
                                case TXN ->
                                        aggregateClient.post().uri("/epoxy-hotel/search-txn").body(params).retrieve().toBodilessEntity();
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
                                case NO_TXN ->
                                        ok = Boolean.TRUE.equals(aggregateClient.post().uri("/epoxy-hotel/reserve").body(params).retrieve().body(Boolean.class));
                                case TXN ->
                                        ok = Boolean.TRUE.equals(aggregateClient.post().uri("/epoxy-hotel/reserve-txn").body(params).retrieve().body(Boolean.class));
                            }

                            if (ok) {
                                reserveLatenciesInNs.add(System.nanoTime() - t0);
                            }
                        }
                    } catch (Exception e) {
                        stop.set(true);
                    }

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

            summary += String.format("[Epoxy Hotel] Duration: %ds, Submit QPS: %d, Mode: %s ========\n", elapsedTimeInMs / 1000, qps, mode);
            List<Long> searchLatenciesInUs = searchLatenciesInNs.stream().map(i -> i / 1000).sorted().collect(Collectors.toList());
            List<Long> reserveLatenciesInUs = reserveLatenciesInNs.stream().map(i -> i / 1000).sorted().collect(Collectors.toList());
            List<Long> aggregate = Stream.concat(searchLatenciesInUs.stream(), reserveLatenciesInUs.stream()).sorted().toList();
            summary += statistics(searchLatenciesInUs, elapsedTimeInMs, "Search");
            summary += statistics(reserveLatenciesInUs, elapsedTimeInMs, "Reserve");
            summary += statistics(aggregate, elapsedTimeInMs, "Overall");
        } finally {
            summary += String.format("[Epoxy Hotel] All queries finished in %ds (including %ds warmup)\n", (System.currentTimeMillis() - startTimeInMs) / 1000, warmupInSec);
        }

        return summary;
    }

    @PostMapping("/mysql/once-txn")
    @GlobalTransactional(timeoutMills = 1000)
    public boolean mysqlRwTxn(int readNum, int writeNum) {
        return mysqlRw(readNum, writeNum);
    }

    @PostMapping("/mysql/once")
    public boolean mysqlRw(int readNum, int writeNum) {
        try {
            mysqlClient.post().uri("/micro/mysql/do-read").body(readNum).retrieve().toBodilessEntity();
        } catch (RestClientResponseException e) {
            logger.info("MySQL do-read failed (likely due to local deadlock)");
            return false;
        }

        try {
            mysqlClient.post().uri("/micro/mysql/do-write").body(writeNum).retrieve().toBodilessEntity();
        } catch (RestClientResponseException e) {
            logger.info("MySQL do-write failed (likely due to local deadlock)");
            return false;
        }

        return true;
    }
}
