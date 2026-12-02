package cn.edu.sjtu.se.ipads.sonata.baselines.seata;

import org.apache.seata.rm.datasource.util.XAUtils;
import org.apache.seata.rm.datasource.xa.DataSourceProxyXA;
import org.apache.seata.rm.datasource.xa.XAXidBuilder;

import javax.transaction.xa.XAException;
import javax.transaction.xa.XAResource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

// XA RECOVER on a Seata data source, reporting its prepared Seata branches by their XA branch XIDs
public final class XaRecover {
    // Recovered xids of other formats are not Seata branches
    private static final int SEATA_XID_FORMAT = XAXidBuilder.build("", 0).getFormatId();

    private XaRecover() {
    }

    public static Set<String> preparedBranches(DataSourceProxyXA seataDataSource) {
        try (Connection connection = seataDataSource.getTargetDataSource().getConnection()) {
            // Closing the XA connection would close the pooled physical connection
            XAResource xaResource = XAUtils.createXAConnection(connection.unwrap(Connection.class), seataDataSource)
                    .getXAResource();
            return Arrays.stream(xaResource.recover(XAResource.TMSTARTRSCAN | XAResource.TMENDRSCAN))
                    .filter(xid -> xid.getFormatId() == SEATA_XID_FORMAT)
                    .map(xid -> XAXidBuilder.build(xid.getGlobalTransactionId(), xid.getBranchQualifier()).toString())
                    .collect(Collectors.toSet());
        } catch (SQLException | XAException e) {
            throw new IllegalStateException("Failed to recover the prepared branches", e);
        }
    }
}
