package cn.edu.sjtu.se.ipads.sonata;

import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import io.seata.tm.api.DefaultFailureHandlerImpl;
import io.seata.tm.api.GlobalTransaction;
import org.springframework.stereotype.Component;

import static io.seata.common.Constants.BEAN_NAME_FAILURE_HANDLER;

@Component(BEAN_NAME_FAILURE_HANDLER)
public class SonataGlobalTxnFailureHandler extends DefaultFailureHandlerImpl {
    @Override
    public void onRollbacking(GlobalTransaction tx, Throwable originalException) {
        if (!(originalException instanceof GlobalTransactionAbort)) {
            super.onRollbacking(tx, originalException);
        }
    }
}
