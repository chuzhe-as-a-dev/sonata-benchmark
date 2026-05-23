package cn.edu.sjtu.se.ipads.sonata;

import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import org.apache.seata.tm.api.DefaultFailureHandlerImpl;
import org.apache.seata.tm.api.GlobalTransaction;
import org.springframework.stereotype.Component;

import static org.apache.seata.common.Constants.BEAN_NAME_FAILURE_HANDLER;

@Component(BEAN_NAME_FAILURE_HANDLER)
public class SonataGlobalTxnFailureHandler extends DefaultFailureHandlerImpl {
    @Override
    public void onRollbacking(GlobalTransaction tx, Throwable originalException) {
        if (!(originalException instanceof GlobalTransactionRollbackException)) {
            super.onRollbacking(tx, originalException);
        }
    }
}
