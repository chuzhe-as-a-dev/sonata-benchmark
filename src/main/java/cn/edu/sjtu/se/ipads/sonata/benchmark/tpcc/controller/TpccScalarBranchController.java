package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.WithOkIndicator;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.WithTxnId;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbCommitFailureException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.scalar.TpccScalarBranchService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.scalar.TpccScalarMysqlService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.scalar.TpccScalarPgService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import com.scalar.db.exception.transaction.CrudException;
import com.scalar.db.exception.transaction.TransactionException;
import com.scalar.db.exception.transaction.TransactionNotFoundException;
import com.scalar.db.schemaloader.SchemaLoaderException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@SuppressWarnings("unused")
public class TpccScalarBranchController {

    protected final TpccScalarBranchService service;

    public TpccScalarBranchController(TpccScalarBranchService service) {
        this.service = service;
    }

    @PostMapping("/init")
    public void init(int warehouses, boolean skipItemLoad, int concurrency) throws Exception {
        service.init(warehouses, skipItemLoad, concurrency);
    }

    @PostMapping("/restore")
    public void restore(int warehouses) throws Exception {
        service.clearTables();
        service.restore(warehouses);
    }

    @PostMapping("/reset-and-dump")
    public void resetAndDump(int warehouses, boolean skipItemLoad, int concurrency) throws Exception {
        service.resetAndDump(warehouses, skipItemLoad, concurrency);
    }

    @PostMapping("/dump")
    public void dump(int warehouses) throws Exception {
        service.dump(warehouses);
    }

    @PostMapping("/drop-tables")
    public void dropTable() throws SchemaLoaderException {
        service.clearTables();
    }

    @PostMapping("/new-order-prologue")
    public WithOkIndicator<NewOrder.PrologueResult> newOrderPrologue(
            @RequestBody WithTxnId<NewOrder.Context> req) throws TransactionException {
        return service.newOrderPrologue(req);
    }

    @PostMapping("/new-order-remote")
    public WithOkIndicator<List<OrderLine>> newOrderRemote(
            @RequestBody WithTxnId<NewOrder.PartitionWork> req) throws TransactionException {
        return service.newOrderRemote(req);
    }

    @PostMapping("/new-order-epilogue")
    public WithOkIndicator<Void> newOrderEpilogue(
            @RequestBody WithTxnId<NewOrder.NewOrderEndRequest> req) throws TransactionNotFoundException, CrudException {
        return service.newOrderEpilogue(req);
    }

    @RestController
    @RequestMapping("/tpcc/scalar/mysql")
    public static class Mysql extends TpccScalarBranchController {

        public Mysql(TpccScalarMysqlService service) {
            super(service);
        }

    }

    @RestController
    @RequestMapping("/tpcc/scalar/pg")
    public static class Pg extends TpccScalarBranchController {

        public Pg(TpccScalarPgService service) {
            super(service);
        }

        @PostMapping("/unit-of-work")
        public boolean epoxyWorkUnit(
                @RequestBody TpccRootController.WorkRequest request) throws TransactionException, ScalarDbCommitFailureException {
            try {
                ((TpccScalarPgService) service).doWork(request.setup(), request.type());
                return true;
            } catch (GlobalTransactionRollbackException e) {
                return false;
            }
        }

    }

}
