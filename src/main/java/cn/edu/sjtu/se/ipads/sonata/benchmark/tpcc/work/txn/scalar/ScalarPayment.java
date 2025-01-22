package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.scalar;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.TpccUtil;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table.Customer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table.District;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table.History;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table.Warehouse;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Payment;
import com.scalar.db.api.DistributedTransactionManager;
import com.scalar.db.api.Result;
import com.scalar.db.api.TwoPhaseCommitTransaction;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.TransactionException;

import java.util.Date;
import java.util.Optional;

public class ScalarPayment extends ScalarTransaction {


    public ScalarPayment(DistributedTransactionManager distributedTransactionManager,
            TwoPhaseCommitTransactionManager twoPhaseCommitTransactionManager) {
        super(distributedTransactionManager, twoPhaseCommitTransactionManager);
    }

    public Payment.Context prologue(String txnId, Payment.Context context) throws TransactionException {
        TwoPhaseCommitTransaction transaction = joinTransaction(txnId);

        int warehouseId = context.warehouseId;
        int districtId = context.districtId;
        float paymentAmount = context.paymentAmount;

        // Get and update warehouse
        Optional<Result> result = transaction.get(Warehouse.createGet(warehouseId));
        if (!result.isPresent()) {
            throw new TransactionException("Warehouse not found", transaction.getId());
        }
        final String warehouseName = result.get().getValue(Warehouse.KEY_NAME).get().getAsString().get();
        final double warehouseYtd = result.get().getValue(Warehouse.KEY_YTD).get().getAsDouble() + paymentAmount;
        Warehouse warehouse = new Warehouse(warehouseId, warehouseYtd);
        transaction.put(warehouse.createPut());

        // Get and update district
        result = transaction.get(District.createGet(warehouseId, districtId));
        if (!result.isPresent()) {
            throw new TransactionException("District not found", transaction.getId());
        }
        final String districtName = result.get().getValue(District.KEY_NAME).get().getAsString().get();
        final double districtYtd = result.get().getValue(District.KEY_YTD).get().getAsDouble() + paymentAmount;
        District district = new District(warehouseId, districtId, districtYtd);
        transaction.put(district.createPut());

        context.warehouseName = warehouseName;
        context.districtName = districtName;

        return context;
    }

    public Payment.Context handleCustomer(String txnId, Payment.Context context) throws TransactionException {
        int warehouseId = context.warehouseId;
        int districtId = context.districtId;
        float paymentAmount = context.paymentAmount;
        int customerDistrictId = context.customerDistrictId;
        int customerWarehouseId = context.customerWarehouseId;

        context.customerId = handleCustomer(txnId, customerWarehouseId, customerDistrictId, paymentAmount, warehouseId,
                districtId);

        return context;
    }

    public void epilogue(String txnId, Payment.Context context) throws TransactionException {
        TwoPhaseCommitTransaction transaction = joinTransaction(txnId);

        int warehouseId = context.warehouseId;
        int districtId = context.districtId;
        float paymentAmount = context.paymentAmount;
        String warehouseName = context.warehouseName;
        String districtName = context.districtName;
        int customerDistrictId = context.customerDistrictId;
        int customerWarehouseId = context.customerWarehouseId;
        int customerId = context.customerId;

        final History history = new History(customerId, customerDistrictId, customerWarehouseId, districtId,
                warehouseId, new Date(), paymentAmount, generateHistoryData(warehouseName, districtName));
        transaction.put(history.createPut());
    }

    private int handleCustomer(String txnId, int customerWarehouseId, int customerDistrictId, float paymentAmount,
            int paymentWarehouseId, int paymentDistrictId) throws TransactionException {
        TwoPhaseCommitTransaction transaction = joinTransaction(txnId);

        int y = TpccUtil.randomInt(1, 100);
        int customerId;
        if (y <= 60) {
            // by last name
            String customerLastName = TpccUtil.getNonUniformRandomLastNameForRun();
            if (useTableIndex) {
                customerId = TpccUtil.getCustomerIdByTableIndex(transaction, customerWarehouseId, customerDistrictId,
                        customerLastName);
            } else {
                customerId = TpccUtil.getCustomerIdBySecondaryIndex(transaction, customerWarehouseId,
                        customerDistrictId, customerLastName);
            }
        } else {
            // by customer id
            customerId = TpccUtil.getCustomerId();
        }
        Optional<Result> result = transaction.get(
                Customer.createGet(customerWarehouseId, customerDistrictId, customerId));
        if (!result.isPresent()) {
            throw new TransactionException("Customer not found", transaction.getId());
        }
        final double balance = result.get().getValue(Customer.KEY_BALANCE).get().getAsDouble() + paymentAmount;
        final double ytdPayment = result.get().getValue(Customer.KEY_YTD_PAYMENT).get().getAsDouble() + paymentAmount;
        final int count = result.get().getValue(Customer.KEY_PAYMENT_CNT).get().getAsInt() + 1;
        final String credit = result.get().getValue(Customer.KEY_CREDIT).get().getAsString().get();
        String data = result.get().getValue(Customer.KEY_DATA).get().getAsString().get();
        if (credit.equals("BC")) {
            data = generateCustomerData(paymentWarehouseId, paymentDistrictId, customerId, customerWarehouseId,
                    customerDistrictId, paymentAmount, data);
        }
        Customer customer = new Customer(customerWarehouseId, customerDistrictId, customerId, balance, ytdPayment,
                count, data);
        transaction.put(customer.createPut());

        return customerId;
    }

    private String generateCustomerData(int warehouseId, int districtId, int customerId, int customerWarehouseId,
            int customerDistrictId, double amount, String oldData) {
        String data = customerId + " " + customerDistrictId + " " + customerWarehouseId + " " + districtId + " " +
                      warehouseId + " " + String.format("%7.2f", amount) + " | " + oldData;
        if (data.length() > 500) {
            data = data.substring(0, 500);
        }
        return data;
    }

    private String generateHistoryData(String warehouseName, String districtName) {
        if (warehouseName.length() > 10) {
            warehouseName = warehouseName.substring(0, 10);
        }
        if (districtName.length() > 10) {
            districtName = districtName.substring(0, 10);
        }
        return warehouseName + "    " + districtName;
    }
}
