package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar;

import cn.edu.sjtu.se.ipads.sonata.Routines;
import com.scalar.db.exception.storage.ExecutionException;
import com.scalar.db.exception.transaction.TransactionException;
import com.scalar.db.schemaloader.SchemaLoaderException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.IOException;

@Service
public class MicroScalarMysqlService extends MicroScalarBaseService {

    private final JdbcClient jdbcClient;  // for bookkeeping only
    private int numTable;

    public MicroScalarMysqlService(ResourceLoader resourceLoader,
            @Qualifier("mysqlDataSource") DataSource dataSource) throws IOException {
        super(resourceLoader, "scalar-mysql.properties");

        this.jdbcClient = JdbcClient.create(dataSource);
    }

    public void init(int tables, int tableSize,
            boolean drop) throws IOException, SchemaLoaderException, TransactionException, ExecutionException {
        Routines.cleanMysqlXaTxns(jdbcClient);
        Routines.cleanMysqlBinLogs(jdbcClient);

        super.init(tables, tableSize, drop);
    }
}
