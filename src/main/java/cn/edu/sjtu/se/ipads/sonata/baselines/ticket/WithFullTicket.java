package cn.edu.sjtu.se.ipads.sonata.baselines.ticket;

public record WithFullTicket<T>(FullTicket ticket, T wrapped) {
}
