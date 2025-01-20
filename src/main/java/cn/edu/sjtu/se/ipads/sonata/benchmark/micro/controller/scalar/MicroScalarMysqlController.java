package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller.scalar;

import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar.MicroScalarMysqlService;
import com.scalar.db.exception.storage.ExecutionException;
import com.scalar.db.exception.transaction.TransactionException;
import com.scalar.db.schemaloader.SchemaLoaderException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

@RestController
@RequestMapping("/micro/scalar/mysql")
public class MicroScalarMysqlController {

    private final MicroScalarMysqlService service;

    public MicroScalarMysqlController(MicroScalarMysqlService service) {
        this.service = service;
    }

    @PostMapping("/init")
    public void init(int tables, int tableSize,
            boolean drop) throws TransactionException, IOException, SchemaLoaderException, ExecutionException {
        service.init(tables, tableSize, drop);
    }

}
