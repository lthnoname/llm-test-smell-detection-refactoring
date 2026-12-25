package io.github.arieslab.base;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ast.body.MethodDeclaration;
import io.github.arieslab.core.JNoseCore;
import io.github.arieslab.dto.TestClass;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Adds JUnit *IT source files to the files discovered by jnose-core 0.9.5. */
public final class JNoseIntegrationSupport {
    private static final Logger LOG = Logger.getLogger(JNoseIntegrationSupport.class.getName());
    private static final Set<String> TEST_ANNOTATIONS = Set.of(
        "Test", "ParameterizedTest", "RepeatedTest", "TestFactory", "TestTemplate"
    );

    private JNoseIntegrationSupport() {}

    public static List<TestClass> getFilesTest(JNoseCore core, String project, ExecutorService executor)
            throws Exception {
        List<TestClass> results = new ArrayList<>(executor == null
            ? core.getFilesTest(project) : core.getFilesTest(project, executor));
        Set<Path> seen = new HashSet<>();
        for (TestClass result : results) {
            seen.add(Path.of(result.getPathFile()).toAbsolutePath().normalize());
        }
        Path root = Path.of(project).toAbsolutePath().normalize();
        String projectName = root.getFileName().toString();
        try (var paths = Files.walk(root)) {
            for (Path path : paths.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith("IT.java"))
                    .filter(p -> p.toString().replace('\\', '/').contains("/src/test/java/"))
                    .filter(p -> !p.toString().replace('\\', '/').matches(".*/(target|build|\\.git)/.*"))
                    .sorted().toList()) {
                if (seen.contains(path.toAbsolutePath().normalize())) {
                    continue;
                }
                try {
                    // Skip support classes before parsing; they may use syntax unsupported by core 0.9.5.
                    if (!java.util.regex.Pattern.compile(
                            "@(Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate)\\b")
                            .matcher(Files.readString(path, StandardCharsets.UTF_8)).find()) {
                        continue;
                    }
                    com.github.javaparser.ast.CompilationUnit unit;
                    try (var input = Files.newInputStream(path)) {
                        unit = JavaParser.parse(input);
                    }
                    var declaresTest = new java.util.concurrent.atomic.AtomicBoolean(false);
                    unit.accept(new com.github.javaparser.ast.visitor.VoidVisitorAdapter<
                            java.util.concurrent.atomic.AtomicBoolean>() {
                        @Override
                        public void visit(MethodDeclaration method, java.util.concurrent.atomic.AtomicBoolean found) {
                            if (method.getAnnotations().stream().anyMatch(annotation ->
                                    TEST_ANNOTATIONS.contains(annotation.getName().getIdentifier()))) {
                                found.set(true);
                            }
                            super.visit(method, found);
                        }
                    }, declaresTest);
                    if (!declaresTest.get()) {
                        continue;
                    }
                    TestClass test = new TestClass();
                    test.setProjectName(projectName);
                    test.setPathFile(path.toString());
                    if (!core.isTestFile(test)) {
                        continue;
                    }
                    // Integration tests may exercise many production classes.
                    test.setProductionFile("");
                    core.getTestSmells(test);
                    results.add(test);
                    seen.add(path.toAbsolutePath().normalize());
                } catch (Exception e) {
                    LOG.log(Level.WARNING, "Could not analyze integration test: " + path, e);
                    throw e;
                }
            }
        }
        return results;
    }

    /** Export a reproducible by-class CSV without starting the web server. */
    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            throw new IllegalArgumentException("Expected: <project-directory> <new-output-csv>");
        }
        Path output = Path.of(args[1]).toAbsolutePath();
        List<TestClass> tests = getFilesTest(JNose.getInstanceJNoseCore(), args[0], null);
        if (tests.isEmpty()) {
            throw new IllegalStateException("No test classes found");
        }
        List<String> lines = new ArrayList<>();
        List<String> header = new ArrayList<>(List.of(
            "App", "TestFileName", "PathFile", "ProductionFileName", "LOC", "numberMethods"
        ));
        header.addAll(tests.getFirst().getLineSumTestSmells().keySet());
        lines.add(csvLine(header));
        for (TestClass test : tests) {
            List<String> row = new ArrayList<>(List.of(
                test.getProjectName(), test.getName(), test.getPathFile(),
                test.getProductionFile() == null ? "" : test.getProductionFile(),
                test.getNumberLine().toString(), test.getNumberMethods().toString()
            ));
            for (String key : tests.getFirst().getLineSumTestSmells().keySet()) {
                Integer value = test.getLineSumTestSmells().get(key);
                row.add(value == null ? "" : value.toString());
            }
            lines.add(csvLine(row));
        }
        Files.createDirectories(output.getParent());
        Files.write(output, lines, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
        System.out.println("Exported " + tests.size() + " test classes to " + output);
    }

    private static String csvLine(List<String> cells) {
        return String.join(";", cells.stream().map(cell ->
            "\"" + cell.replace("\"", "\"\"") + "\"").toList());
    }
}
