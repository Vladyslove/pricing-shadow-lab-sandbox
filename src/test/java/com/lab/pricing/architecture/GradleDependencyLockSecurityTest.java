package com.lab.pricing.architecture;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class GradleDependencyLockSecurityTest {
    private static final Path LOCK_FILE = Path.of("gradle.lockfile");
    private static final List<String> VULNERABLE_LOCK_ENTRIES =
            List.of(
                    "at.yawk.lz4:lz4-java:1.11.2=",
                    "com.google.guava:guava:33.4.0-jre=",
                    "commons-beanutils:commons-beanutils:1.10.1=",
                    "org.apache.commons:commons-lang3:3.8.1=",
                    "org.apache.commons:commons-lang3:3.16.0=",
                    "org.apache.httpcomponents.client5:httpclient5:5.1.3=",
                    "org.apache.httpcomponents.core5:httpcore5-h2:5.1.3=",
                    "org.apache.httpcomponents.core5:httpcore5:5.1.3=",
                    "org.codehaus.plexus:plexus-utils:3.3.0=",
                    "org.xerial.snappy:snappy-java:1.1.10.7=");

    @Test
    void lockFileContainsNoKnownVulnerableDependencyVersions() throws IOException {
        assertTrue(Files.exists(LOCK_FILE), "Gradle lock file must be committed");
        String lockContents = Files.readString(LOCK_FILE);

        VULNERABLE_LOCK_ENTRIES.forEach(entry -> assertFalse(lockContents.contains(entry), entry));
    }
}
