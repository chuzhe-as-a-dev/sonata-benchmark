package cn.edu.sjtu.se.ipads.sonata.baselines.ticket;

import cn.edu.sjtu.se.ipads.sonata.role.SonataRole;
import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import javax.sql.DataSource;
import java.util.List;

// Resets MySQL's ticket partitions before a run
@RestController
@RequestMapping("ticket")
@ConditionalOnSonataRole(SonataRole.MYSQL_SERVICE)
public class TicketMysqlController {
    private final TicketRoutines ticketRoutines;

    public TicketMysqlController(@Qualifier("mysqlSeataDataSource") DataSource mysqlDataSource) {
        this.ticketRoutines = new TicketRoutines(mysqlDataSource);
    }

    @PostMapping("/reset/mysql")
    public void reset(@RequestParam(required = false) List<Integer> partitionIds) {
        if (partitionIds == null) {
            ticketRoutines.reset();
            return;
        }
        if (partitionIds.stream().anyMatch(id -> id == null || id < 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ticket partition IDs must be nonnegative");
        }
        ticketRoutines.reset(partitionIds);
    }
}
