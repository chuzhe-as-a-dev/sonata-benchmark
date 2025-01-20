package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar;

import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import java.io.IOException;

@Service
public class MicroScalarPgService extends MicroScalarBaseService {

    private int numTable;

    public MicroScalarPgService(ResourceLoader resourceLoader) throws IOException {
        super(resourceLoader, "scalar-pg.properties");
    }

}
