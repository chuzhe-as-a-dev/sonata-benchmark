package cn.edu.sjtu.se.ipads.sonata.baselines.ticket;

public record WithTicket<T>(long ticket, T wrapped) {
}
