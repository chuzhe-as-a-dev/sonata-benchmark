package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.TpccBranchService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.CustomerFinder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Payment;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import cn.edu.sjtu.se.ipads.sonata.exception.TicketSerializationException;
import com.mysql.cj.jdbc.exceptions.MySQLTimeoutException;
import org.postgresql.util.PSQLException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.TransactionTimedOutException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.sql.BatchUpdateException;
import java.util.List;
import java.util.concurrent.Callable;

public class TpccBranchController {
    private final TpccBranchService service;

    public TpccBranchController(TpccBranchService service) {
        this.service = service;
    }

    @PostMapping("/init")
    public void init(int warehouses, boolean clearHistories) {
        service.init(warehouses, clearHistories);
    }

    @PostMapping("/new-order")
    public boolean newOrder(@RequestBody Distribution dist) {
        return invoke(() -> service.doNewOrder(dist, null));
    }

    @PostMapping("/new-order-remote")
    public List<OrderLine> newOrderRemote(@RequestBody NewOrder.RemoteWork work) {
        return invoke(() -> service.doNewOrderRemote(work, null));
    }

    @PostMapping("/new-order-ticket")
    public boolean newOrderTicket(@RequestBody TpccBranchService.WithTicket<Distribution> dist) {
        return invoke(() -> service.doNewOrder(dist.wrapped(), dist.ticket()));
    }

    @PostMapping("/new-order-remote-ticket")
    public List<OrderLine> newOrderRemoteTicket(@RequestBody TpccBranchService.WithTicket<NewOrder.RemoteWork> work) {
        return invoke(() -> service.doNewOrderRemote(work.wrapped(), work.ticket()));
    }

    @PostMapping("/payment")
    public boolean payment(@RequestBody Distribution dist) {
        return invoke(() -> service.doPayment(dist, null));
    }

    @PostMapping("/payment-remote")
    public CustomerFinder.Customer paymentRemote(@RequestBody Payment.RemoteWork work) {
        return invoke(() -> service.doPaymentRemote(work, null));
    }

    @PostMapping("/payment-ticket")
    public boolean paymentTicket(@RequestBody TpccBranchService.WithTicket<Distribution> dist) {
        return invoke(() -> service.doPayment(dist.wrapped(), dist.ticket()));
    }

    @PostMapping("/payment-remote-ticket")
    public CustomerFinder.Customer paymentRemoteTicket(
            @RequestBody TpccBranchService.WithTicket<Payment.RemoteWork> work) {
        return invoke(() -> service.doPaymentRemote(work.wrapped(), work.ticket()));
    }

    @PostMapping("/order-status")
    public boolean orderStatus(@RequestBody Distribution dist) {
        return invoke(() -> service.doOrderStatus(dist));
    }

    @PostMapping("/delivery")
    public boolean delivery(@RequestBody Distribution dist) {
        return invoke(() -> service.doDelivery(dist));
    }

    @PostMapping("/stock-level")
    public boolean stockLevel(@RequestBody Distribution dist) {
        return invoke(() -> service.doStockLevel(dist));
    }

    public static boolean invoke(Runnable runnable) {
        return Boolean.TRUE.equals(invoke(() -> {
            runnable.run();
            return true;
        }));
    }

    public static <T> T invoke(Callable<T> callable) {
        try {
            return callable.call();
        } catch (ItemNotFoundException // Error by TPC-C spec
                 | PessimisticLockingFailureException  // Intra-branch deadlock
                 | CannotCreateTransactionException  // Timeout caused by inter-branch deadlock
                 | TransactionSystemException  // PG prepare time failures
                 | GlobalTransactionAbort // Failure of nested branch
                 | TicketSerializationException // Failure due to ticket methods
                 | QueryTimeoutException  // MySQL timeout
                 | TransactionTimedOutException // MySQL timeout
                e) {
            return null;
        } catch (UncategorizedSQLException e) {
            if (e.getCause() instanceof BatchUpdateException && e.getCause()
                    .getCause() instanceof MySQLTimeoutException) {
                return null;
            }
            throw e;
        } catch (DataAccessResourceFailureException e) {
          if (e.getCause() instanceof PSQLException && ((PSQLException) e.getCause()).getSQLState().equals("57014")) {
              // PG timeout, manifested as statement canceled
              return null;
          }
          throw e;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
