package cn.edu.sjtu.se.ipads.sonata.benchmark.base;

import cn.edu.sjtu.se.ipads.sonata.Peers;
import cn.edu.sjtu.se.ipads.sonata.Routines;
import cn.edu.sjtu.se.ipads.sonata.role.SonataRole;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.MultiValueMap;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

// Base of the services that drive control operations, such as loading a dataset, which no timeout bounds
@Slf4j
public class ControlService {
    private Peers peers;

    @Autowired
    public final void setPeers(Peers peers) {
        this.peers = peers;
    }

    protected void post(SonataRole service, String url, MultiValueMap<String, String> params) {
        peers.withoutTimeout(service).post().uri(url).body(params).retrieve().toBodilessEntity();
    }

    protected void parallelPost(MultiValueMap<String, String> params, List<Map.Entry<SonataRole, String>> targets,
            String taskName) throws Exception {
        Routines.timeIt(() -> {
            AtomicBoolean error = new AtomicBoolean(false);

            List<Thread> threads = new ArrayList<>();
            for (Map.Entry<SonataRole, String> target : targets) {
                var thread = Thread.ofVirtual().unstarted(() -> post(target.getKey(), target.getValue(), params));
                thread.setUncaughtExceptionHandler((t, e) -> {
                    log.error(e.getMessage(), e);
                    error.set(true);
                });

                threads.add(thread);
            }

            threads.forEach(Thread::start);
            for (Thread thread : threads) {
                thread.join();
            }

            if (error.get()) {
                throw new RuntimeException("parallelPost failed");
            }
            return null;
        }, taskName, getClass());
    }
}
