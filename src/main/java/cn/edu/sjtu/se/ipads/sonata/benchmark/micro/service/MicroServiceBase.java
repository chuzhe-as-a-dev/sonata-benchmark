package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.TicketRoutines;

import javax.sql.DataSource;
import java.util.List;

public abstract class MicroServiceBase {
    protected final TicketRoutines ticketRoutines;

    protected MicroServiceBase(DataSource dataSource) {
        this.ticketRoutines = new TicketRoutines(dataSource);
    }

    public abstract void doBranch(int tableId, List<Integer> readSet, List<Integer> writeSet);

    // Overridden with the subclass's transaction manager
    public void doBranchTxn(int tableId, List<Integer> readSet, List<Integer> writeSet, Long ts) {
        if (ts != null) {
            ticketRoutines.takeTicket(tableId, ts);
        }

        doBranch(tableId, readSet, writeSet);
    }
}
