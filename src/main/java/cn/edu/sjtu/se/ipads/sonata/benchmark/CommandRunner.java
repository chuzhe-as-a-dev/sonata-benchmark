package cn.edu.sjtu.se.ipads.sonata.benchmark;

import lombok.extern.slf4j.Slf4j;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.List;
import java.util.Map;

@Slf4j
public class CommandRunner {

    public static void run(String name, List<String> command, File inFile, File outFile,
            Map<String, String> env) throws IOException, InterruptedException {
        // Create a process builder to execute the command
        ProcessBuilder pb = new ProcessBuilder(command);
        if (inFile != null) {
            pb.redirectInput(inFile);
        }
        if (outFile != null) {
            pb.redirectOutput(outFile);
        }
        for (Map.Entry<String, String> entry : env.entrySet()) {
            pb.environment().put(entry.getKey(), entry.getValue());
        }

        // Start the process
        Process process = pb.start();

        // Wait for the process to complete
        int exitCode = process.waitFor();
        if (exitCode == 0) {
            log.info("{} completed successfully.", name);
        } else {
            log.error("{} failed with exit code: {}", exitCode, name);

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getErrorStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    // Print each line of the error output
                    log.error("stderr: {}", line);
                }
            }

            throw new IOException("%s failed".formatted(name));
        }
    }
}
