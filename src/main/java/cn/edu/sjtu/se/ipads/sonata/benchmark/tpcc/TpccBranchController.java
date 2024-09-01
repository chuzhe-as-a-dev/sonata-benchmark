package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exceptions.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import com.mysql.cj.jdbc.exceptions.MySQLTimeoutException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.BatchUpdateException;
import java.util.List;

@RestController
@RequestMapping("/tpcc")
public class TpccBranchController {
    private final TpccMysqlService mysqlService;
    private final TpccPgService pgService;

    public TpccBranchController(TpccMysqlService mysqlService, TpccPgService pgService) {
        this.mysqlService = mysqlService;
        this.pgService = pgService;
    }

    @PostMapping("/init/mysql")
    public void mysqlInit(int warehouses, boolean clearHistories) {
        mysqlService.init(warehouses, clearHistories);
    }

    @PostMapping("/init/pg")
    public void pgInit(int warehouses, boolean clearHistories) {
        pgService.init(warehouses, clearHistories);
    }

    @PostMapping("/new-order/mysql")
    public boolean mysqlNewOrder(@RequestBody Distribution distribution) {
        try {
            mysqlService.doNewOrder(distribution);
        } catch (ItemNotFoundException // Error by TPC-C spec
                 | PessimisticLockingFailureException  // Intra-branch deadlock
                 | CannotCreateTransactionException  // Timeout caused by inter-branch deadlock
                 | GlobalTransactionAbort // Failure of nested branch
                e) {
            return false;
        } catch (UncategorizedSQLException e) {
            if (e.getCause() instanceof BatchUpdateException && e.getCause()
                    .getCause() instanceof MySQLTimeoutException) {
                return false;
            }
            throw e;
        }

        return true;
    }

    @PostMapping("/new-order/pg")
    public boolean pgNewOrder(@RequestBody Distribution distribution) {
        try {
            pgService.doNewOrder(distribution);
        } catch (ItemNotFoundException // Error by TPC-C spec
                 | PessimisticLockingFailureException  // Intra-branch deadlock
                 | CannotCreateTransactionException  // Timeout caused by inter-branch deadlock
                 | TransactionSystemException  // PG prepare time failures
                 | GlobalTransactionAbort // Failure of nested branch
                e) {
            return false;
        } catch (UncategorizedSQLException e) {
            if (e.getCause() instanceof BatchUpdateException && e.getCause()
                    .getCause() instanceof MySQLTimeoutException) {
                return false;
            }
            throw e;
        }

        return true;
    }

    @PostMapping("/new-order-remote/mysql")
    public List<OrderLine> mysqlNewOrderRemote(@RequestBody NewOrder.RemoteWork work) {
        try {
            return mysqlService.doNewOrderRemote(work);
        } catch (ItemNotFoundException // Error by TPC-C spec
                 | PessimisticLockingFailureException  // Intra-branch deadlock
                 | CannotCreateTransactionException  // Timeout caused by inter-branch deadlock
                 | QueryTimeoutException  // Timeout caused by inter-branch deadlock
                e) {
            return null;
        } catch (UncategorizedSQLException e) {
            if (e.getCause() instanceof BatchUpdateException && e.getCause()
                    .getCause() instanceof MySQLTimeoutException) {
                return null;
            }
            throw e;
        }
    }

    @PostMapping("/new-order-remote/pg")
    public List<OrderLine> pgNewOrderRemote(@RequestBody NewOrder.RemoteWork work) {
        try {
            return pgService.doNewOrderRemote(work);
        } catch (ItemNotFoundException // Error by TPC-C spec
                 | PessimisticLockingFailureException  // Intra-branch deadlock
                 | CannotCreateTransactionException  // Timeout caused by inter-branch deadlock
                 | QueryTimeoutException  // Timeout caused by inter-branch deadlock
                 | TransactionSystemException  // PG prepare time failures
                e) {
            return null;
        } catch (UncategorizedSQLException e) {
            if (e.getCause() instanceof BatchUpdateException && e.getCause()
                    .getCause() instanceof MySQLTimeoutException) {
                return null;
            }
            throw e;
        }
    }

    @PostMapping("/payment/mysql")
    public boolean mysqlPayment(@RequestBody Distribution distribution) {
        return false;
    }

    @PostMapping("/payment/pg")
    public boolean pgPayment(@RequestBody Distribution distribution) {
        return false;
    }

    @PostMapping("/order-status/mysql")
    public boolean mysqlOrderStatus(@RequestBody Distribution distribution) {
        return false;
    }

    @PostMapping("/order-status/pg")
    public boolean pgOrderStatus(@RequestBody Distribution distribution) {
        return false;
    }

    @PostMapping("/delivery/mysql")
    public boolean mysqlDelivery(@RequestBody Distribution distribution) {
        return false;
    }

    @PostMapping("/delivery/pg")
    public boolean pgDelivery(@RequestBody Distribution distribution) {
        return false;
    }

    @PostMapping("/stock-level/mysql")
    public boolean mysqlStockLevel(@RequestBody Distribution distribution) {
        return false;
    }

    @PostMapping("/stock-level/pg")
    public boolean pgStockLevel(@RequestBody Distribution distribution) {
        return false;
    }
}
