package cn.edu.sjtu.se.ipads.sonata.ticket;

public record WithTicket<T>(long ticket, T wrapped) {
}
