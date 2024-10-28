package cn.edu.sjtu.se.ipads.sonata.baselines.ticket;

import org.springframework.transaction.TransactionException;

public class TicketSerializationException extends TransactionException {
    public TicketSerializationException(long myTicket, long currentTicket) {
        super("Current ticket (%d) larger than my assigned ticket (%d)".formatted(currentTicket, myTicket));
    }
}
