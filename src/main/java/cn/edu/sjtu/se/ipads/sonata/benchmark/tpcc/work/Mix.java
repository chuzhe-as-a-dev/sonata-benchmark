package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work;

public record Mix(int newOrder, int payment, int orderStatus, int delivery, int stockLevel) {
    public static Mix getDefault() {
        return new Mix(45, 43, 4, 4, 4);
    }

    public boolean valid() {
        return this.newOrder + this.payment + this.orderStatus + this.delivery + this.stockLevel == 100;
    }
}
