package io.github.arieslab.base;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JNoseIntegrationSupportTest {
    @TempDir Path project;

    @Test
    void includesIntegrationTestsAndSkipsSupportClasses() throws Exception {
        Path testDir = project.resolve("src/test/java");
        Files.createDirectories(testDir);
        String testMethod = "import org.junit.jupiter.api.Test; class %s { @Test void check() { } }";
        Files.writeString(testDir.resolve("ExampleTest.java"), testMethod.formatted("ExampleTest"));
        Files.writeString(testDir.resolve("ExampleIT.java"), testMethod.formatted("ExampleIT"));
        Files.writeString(testDir.resolve("BaseIT.java"),
            "class BaseIT { String text = \"\"\"\ntext\n\"\"\"; }");

        var tests = JNoseIntegrationSupport.getFilesTest(
            JNose.getInstanceJNoseCore(), project.toString(), null);
        assertEquals(2, tests.size());
        assertEquals(Set.of("ExampleTest", "ExampleIT"),
            tests.stream().map(t -> t.getName()).collect(Collectors.toSet()));
    }
}
