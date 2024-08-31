package cn.edu.sjtu.se.ipads.sonata.utils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TimedRunner {
    protected void runWithTiming(Runnable runnable, String name) {
        long start = System.currentTimeMillis();
        runnable.run();
        long end = System.currentTimeMillis();
        Logger logger = LoggerFactory.getLogger(getClass());
        logger.info("Finished {} in {} ms", name, end - start);
    }
}
