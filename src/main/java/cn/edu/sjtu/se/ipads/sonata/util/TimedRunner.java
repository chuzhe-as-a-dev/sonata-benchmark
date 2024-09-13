package cn.edu.sjtu.se.ipads.sonata.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Callable;

public class TimedRunner {
    public static void runAndTime(Runnable runnable, String name, Class<?> clazz) {
        long start = System.currentTimeMillis();
        runnable.run();
        long end = System.currentTimeMillis();
        Logger logger = LoggerFactory.getLogger(clazz);
        logger.info("Finished {} in {} ms", name, end - start);
    }

    public static <T> T runAndTime(Callable<T> callable, String name, Class<?> clazz) throws Exception {
        long start = System.currentTimeMillis();
        T result = callable.call();
        long end = System.currentTimeMillis();
        Logger logger = LoggerFactory.getLogger(clazz);
        logger.info("Finished {} in {} ms", name, end - start);
        return result;
    }
}
