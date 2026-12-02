package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;

public record CustomerSelector(Kind kind, Integer id, String lastName) {
    public CustomerSelector {
        boolean valid = switch (kind) {
            case ID -> id != null && lastName == null;
            case LAST_NAME -> id == null && lastName != null;
        };
        if (!valid) {
            throw new IllegalArgumentException("Customer selector does not match its kind");
        }
    }

    public static CustomerSelector makeSelector() {
        int y = Routines.randomNumber(1, 100);
        if (y <= 60) {
            return new CustomerSelector(Kind.LAST_NAME, null, Routines.getNonUniformRandomLastNameForRun());
        }
        return new CustomerSelector(Kind.ID, Routines.getCustomerId(), null);
    }

    public enum Kind {ID, LAST_NAME}
}
