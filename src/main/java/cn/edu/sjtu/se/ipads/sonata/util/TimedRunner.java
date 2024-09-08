package cn.edu.sjtu.se.ipads.sonata.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TimedRunner {
    public static void runWithTiming(Runnable runnable, String name, Class<?> clazz) {
        long start = System.currentTimeMillis();
        runnable.run();
        long end = System.currentTimeMillis();
        Logger logger = LoggerFactory.getLogger(clazz);
        logger.info("Finished {} in {} ms", name, end - start);
    }
}
